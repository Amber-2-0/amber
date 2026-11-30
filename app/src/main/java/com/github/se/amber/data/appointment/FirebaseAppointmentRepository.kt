// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import android.util.Log
import com.github.se.amber.data.Synced
import com.github.se.amber.data.isValidDocumentId
import com.github.se.amber.data.observeDocuments
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.MAX_CANCELLED_STARTS
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.computeLastEndAt
import com.github.se.amber.model.appointment.validationError
import com.github.se.amber.model.calendar.dayWindow
import com.github.se.amber.model.circle.CareCircle
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Firebase-backed implementation of [AppointmentRepository].
 *
 * Each write is handed to Firestore and not awaited. Firestore saves it on the phone, shows it in
 * the live lists, and sends it once online. A listener on the write's task reports a refusal in
 * [writeFailures].
 *
 * [observeAppointments] and [getAppointments] filter a range on [Appointment.lastEndAt] and one on
 * [Appointment.startAt]. They need the composite index on both fields, in
 * firebase/firestore/firestore.indexes.json. Without it, the server refuses the query.
 *
 * This repository must stay the only code that writes appointments. It always sets
 * [Appointment.lastEndAt], to `Long.MAX_VALUE` for a series without an end. A document without it
 * reads back as 0, so [observeAppointments] would never return it.
 *
 * @param firestore the database the appointments are written to.
 * @param auth gives the signed-in user, who is saved as the creator or the last editor.
 * @param now gives the current time in epoch milliseconds, for the created and updated times. Only
 *   tests change it.
 * @param zone gives the phone's time zone. The days of [observeAppointments] are counted in it, and
 *   a new series gets it as its [Recurrence.zoneId]. It is read on each call, so a change of the
 *   phone's zone is followed. Only tests change it.
 */
class FirebaseAppointmentRepository(
    private val firestore: FirebaseFirestore = Firebase.firestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : AppointmentRepository {

  // No replay: a failure nobody collects is dropped. The buffer keeps a slow collector from
  // losing a burst of failures, up to FAILURE_BUFFER of them.
  private val failures =
      MutableSharedFlow<AppointmentWriteFailure>(
          extraBufferCapacity = FAILURE_BUFFER,
          onBufferOverflow = BufferOverflow.DROP_OLDEST,
      )

  /** The refusals reported by the write listeners. See [AppointmentRepository.writeFailures]. */
  override val writeFailures: Flow<AppointmentWriteFailure> = failures.asSharedFlow()

  /**
   * Generates the id with Firestore's `document()`, which works offline.
   *
   * The id comes from the `careCircles` collection, but it is not a circle id. Firestore makes the
   * same kind of random id for any collection, and the appointments collection depends on the
   * circle, which isn't known here.
   *
   * @return a new random id.
   */
  override fun newId(): String = firestore.collection(CARE_CIRCLES_COLLECTION).document().id

  /**
   * Writes the whole appointment with `set()` and doesn't wait for the server. The patient comes
   * from [circle], never from the caller's appointment.
   *
   * @param circle the care circle the appointment belongs to.
   * @param appointment the new appointment, with an id from [newId].
   * @return the appointment as written, or a failure with an [AppointmentError].
   */
  override suspend fun addAppointment(
      circle: CareCircle,
      appointment: Appointment,
  ): Result<Appointment> {
    val trimmed = appointment.withTrimmedText()
    val uid =
        checkWrite(circle.id, trimmed.id, trimmed, circle.patientId).getOrElse {
          return Result.failure(it)
        }
    val time = now()
    val saved =
        trimmed
            .copy(
                patientId = circle.patientId,
                createdBy = uid,
                createdAt = time,
                updatedBy = uid,
                updatedAt = time,
            )
            .withSeriesZone()
            .withLastEndAt()

    return startWrite(saved.id, AppointmentWrite.ADD) { document(circle.id, saved.id).set(saved) }
        .map { saved }
  }

  /**
   * Writes the editable fields and the update fields with `update()`, and doesn't wait for the
   * server.
   *
   * @param circleId the id of the care circle the appointment belongs to.
   * @param appointment the appointment with its new values.
   * @return the appointment as written, with the caller's creator fields, or a failure with an
   *   [AppointmentError].
   */
  override suspend fun updateAppointment(
      circleId: String,
      appointment: Appointment,
  ): Result<Appointment> {
    val trimmed = appointment.withTrimmedText()
    val uid =
        checkWrite(circleId, trimmed.id, trimmed).getOrElse {
          return Result.failure(it)
        }
    val saved = trimmed.copy(updatedBy = uid, updatedAt = now()).withSeriesZone().withLastEndAt()

    // update() and not set(): it fails on the server when the document is gone, so an edit never
    // brings back a deleted appointment. It also leaves the creator fields and the patient alone.
    return startWrite(saved.id, AppointmentWrite.UPDATE) {
          document(circleId, saved.id).update(saved.updatedFields())
        }
        .map { saved }
  }

  /**
   * Adds the start with `arrayUnion`, so two phones cancelling at the same time both count, and a
   * start already there isn't added twice.
   */
  override suspend fun cancelOccurrence(circleId: String, occurrence: Appointment): Result<Unit> {
    val recurrence =
        requireNotNull(occurrence.recurrence) { "Only an occurrence of a series can be cancelled" }
    val uid =
        checkWrite(circleId, occurrence.id).getOrElse {
          return Result.failure(it)
        }
    val start = occurrence.startAt
    if (
        start !in recurrence.cancelledStarts &&
            recurrence.cancelledStarts.size >= MAX_CANCELLED_STARTS
    ) {
      return Result.failure(
          AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_RECURRENCE)
      )
    }
    val fields =
        mapOf(
            CANCELLED_STARTS_PATH to FieldValue.arrayUnion(start),
            UPDATED_BY_FIELD to uid,
            UPDATED_AT_FIELD to now(),
        )

    return startWrite(occurrence.id, AppointmentWrite.UPDATE) {
      document(circleId, occurrence.id).update(fields)
    }
  }

  /**
   * Deletes the document with `delete()` and doesn't wait for the server.
   *
   * @param circleId the id of the care circle the appointment belongs to.
   * @param appointmentId the id of the appointment to delete.
   * @return success once the deletion is handed to Firestore, or a failure with an
   *   [AppointmentError].
   */
  override suspend fun deleteAppointment(circleId: String, appointmentId: String): Result<Unit> {
    checkWrite(circleId, appointmentId).getOrElse {
      return Result.failure(it)
    }

    return startWrite(appointmentId, AppointmentWrite.DELETE) {
      document(circleId, appointmentId).delete()
    }
  }

  /**
   * Queries `lastEndAt > start of the window` and `startAt < end of the window`, so the server
   * sends only the appointments of the window. Filtering a range on two fields needs the composite
   * index on `lastEndAt` and `startAt`.
   *
   * Firestore doesn't order such a query by start. The list is sorted by start, then by id, so the
   * order never changes between two emissions.
   *
   * @param circleId the id of the care circle.
   * @param firstDay the first day of the window.
   * @param days how many days the window holds. It must be at least 1.
   * @return the live list, which ends with an [AppointmentError].
   */
  override fun observeAppointments(
      circleId: String,
      firstDay: LocalDate,
      days: Int,
  ): Flow<List<Synced<Appointment>>> {
    val window = dayWindow(firstDay, days, zone())
    if (!isValidDocumentId(circleId)) return flow { throw AppointmentError.InvalidCircleId() }

    return appointments(circleId)
        .whereGreaterThan(LAST_END_AT_FIELD, window.startMillis)
        .whereLessThan(START_AT_FIELD, window.endMillis)
        .observeDocuments(map = { it.toAppointment() }, onError = { it.toAppointmentError() })
        .map { list -> list.sortedWith(compareBy({ it.value.startAt }, { it.value.id })) }
  }

  /**
   * Runs the query of [observeAppointments] once with `get(Source.SERVER)`, which asks only the
   * server. It waits at most [AppointmentRepository.SERVER_WAIT_SECONDS] seconds. Then, or when the
   * server can't be reached, it runs the same query on the cache with `get(Source.CACHE)`, and says
   * so with [AppointmentsRead.isFromCache].
   *
   * Any other failure of the server, such as a refused read, is returned and not hidden by the
   * cache: the cache could list appointments the user may no longer read.
   *
   * @param circleId the id of the care circle.
   * @param firstDay the first day of the window.
   * @param days how many days the window holds. It must be at least 1.
   * @return the appointments sorted by start, then by id, and where they came from, or a failure
   *   with an [AppointmentError].
   */
  override suspend fun getAppointments(
      circleId: String,
      firstDay: LocalDate,
      days: Int,
  ): Result<AppointmentsRead> {
    val window = dayWindow(firstDay, days, zone())
    if (!isValidDocumentId(circleId)) return Result.failure(AppointmentError.InvalidCircleId())

    val query =
        appointments(circleId)
            .whereGreaterThan(LAST_END_AT_FIELD, window.startMillis)
            .whereLessThan(START_AT_FIELD, window.endMillis)
    return try {
      val server = fromServer(query)
      val snapshot = server ?: query.get(Source.CACHE).await()
      val appointments =
          snapshot.documents
              .mapNotNull { it.toAppointment() }
              .sortedWith(compareBy({ it.startAt }, { it.id }))
      Result.success(AppointmentsRead(appointments, isFromCache = server == null))
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Result.failure(exception.toAppointmentError())
    }
  }

  /**
   * Runs [query] on the server only. A plain `get()` would answer from the cache when offline,
   * without saying so.
   *
   * @return its result, or null if the server didn't answer in time or can't be reached.
   * @throws Exception any other failure of the server.
   */
  private suspend fun fromServer(query: Query): QuerySnapshot? =
      try {
        withTimeoutOrNull(AppointmentRepository.SERVER_WAIT_SECONDS.seconds) {
          query.get(Source.SERVER).await()
        }
      } catch (exception: FirebaseFirestoreException) {
        if (exception.code != FirebaseFirestoreException.Code.UNAVAILABLE) throw exception
        null
      }

  /**
   * Waits up to [UNSYNCED_WAIT] for Firestore's `waitForPendingWrites()`. Firestore can't say how
   * many writes are waiting, so a write still waiting after that time counts as not sent.
   *
   * The wait fails if the signed-in user changes meanwhile. It then counts as not sent too, since
   * nothing confirms the writes were received.
   *
   * @return true if the writes didn't all reach the server within [UNSYNCED_WAIT].
   */
  override suspend fun hasUnsyncedWrites(): Boolean =
      try {
        // await() gives null for a Task<Void>, so true marks that the wait finished in time
        val sent =
            withTimeoutOrNull(UNSYNCED_WAIT) {
              firestore.waitForPendingWrites().await()
              true
            }
        sent == null
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Couldn't wait for the pending writes", exception)
        true
      }

  /**
   * Checks a write before anything is written, and returns the uid of the signed-in user. The
   * checks run in this order: the circle id, the patient if given, the appointment id, then
   * [appointment] if given, then the user.
   *
   * @param circleId the circle id to check.
   * @param appointmentId the appointment id to check.
   * @param appointment the appointment to validate, or null for a delete or a cancellation.
   * @param patientId the circle's patient, only for a create. It must not be empty.
   * @return the uid of the signed-in user, or a failure with the first [AppointmentError] found.
   */
  private fun checkWrite(
      circleId: String,
      appointmentId: String,
      appointment: Appointment? = null,
      patientId: String? = null,
  ): Result<String> {
    val error =
        when {
          !isValidDocumentId(circleId) -> AppointmentError.InvalidCircleId()
          patientId?.isEmpty() == true -> AppointmentError.NoPatient()
          !isValidDocumentId(appointmentId) -> AppointmentError.InvalidAppointmentId()
          else -> appointment?.validationError()?.let { AppointmentError.InvalidAppointment(it) }
        }
    if (error != null) return Result.failure(error)

    val uid = auth.currentUser?.uid ?: return Result.failure(AppointmentError.NotAuthenticated())
    return Result.success(uid)
  }

  /**
   * Starts a write without waiting for it. A refusal from the server is reported later in
   * [writeFailures]. Only an exception thrown while starting the write fails the result.
   *
   * @param appointmentId the appointment the write is for, reported with a refusal.
   * @param write the kind of write, reported with a refusal.
   * @param start starts the write and returns its task.
   * @return success once the write is started, or a failure with an [AppointmentError].
   */
  private fun startWrite(
      appointmentId: String,
      write: AppointmentWrite,
      start: () -> Task<Void>,
  ): Result<Unit> =
      try {
        start().addOnFailureListener(DIRECT_EXECUTOR) { error ->
          failures.tryEmit(
              AppointmentWriteFailure(appointmentId, write, error.toAppointmentError())
          )
        }
        Result.success(Unit)
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Result.failure(exception.toAppointmentError())
      }

  /**
   * @param circleId the id of the care circle.
   * @return the appointments of the circle, at careCircles/{circleId}/appointments.
   */
  private fun appointments(circleId: String): CollectionReference =
      firestore
          .collection(CARE_CIRCLES_COLLECTION)
          .document(circleId)
          .collection(APPOINTMENTS_COLLECTION)

  /**
   * @param circleId the id of the care circle.
   * @param appointmentId the id of the appointment.
   * @return the document of the appointment, at careCircles/{circleId}/appointments/{id}.
   */
  private fun document(circleId: String, appointmentId: String): DocumentReference =
      appointments(circleId).document(appointmentId)

  /**
   * Reads one appointment document. A document this version of the app can't read is logged and
   * skipped, so one bad document doesn't break the whole list.
   *
   * @return the appointment, or null if the document can't be read.
   */
  private fun DocumentSnapshot.toAppointment(): Appointment? =
      try {
        toObject(Appointment::class.java)
      } catch (exception: RuntimeException) {
        Log.w(TAG, "Couldn't read appointment ${reference.path}", exception)
        null
      }

  /** @return a copy with the spaces around the title and the notes removed. */
  private fun Appointment.withTrimmedText(): Appointment =
      copy(title = title.trim(), notes = notes.trim())

  /**
   * A series counts its occurrences in its own zone, so every phone finds the same ones. An edit
   * keeps the zone of the series it is given. Only a series without one gets the phone's zone, as
   * when an appointment becomes a series.
   *
   * @return a copy whose recurrence has a zone, or this appointment when it doesn't repeat.
   */
  private fun Appointment.withSeriesZone(): Appointment {
    val recurrence = recurrence ?: return this
    return if (recurrence.zoneId != null) this
    else copy(recurrence = recurrence.copy(zoneId = zone().id))
  }

  /** @return a copy with [Appointment.lastEndAt] set to the end of its last occurrence. */
  private fun Appointment.withLastEndAt(): Appointment = copy(lastEndAt = computeLastEndAt())

  /**
   * The fields an edit writes: the editable ones, then the ones the repository sets. A null value
   * is written too, so an edit can clear the duration, the location or the recurrence.
   *
   * @return the field paths, mapped to this appointment's values.
   */
  private fun Appointment.updatedFields(): Map<String, Any?> =
      mapOf(
          TITLE_FIELD to title,
          NOTES_FIELD to notes,
          START_AT_FIELD to startAt,
          DURATION_MINUTES_FIELD to durationMinutes,
          LOCATION_FIELD to location,
          ATTENDEE_IDS_FIELD to attendeeIds,
          REMINDER_MINUTES_BEFORE_FIELD to reminderMinutesBefore,
          LAST_END_AT_FIELD to lastEndAt,
          UPDATED_BY_FIELD to updatedBy,
          UPDATED_AT_FIELD to updatedAt,
      ) + recurrenceFields(recurrence)

  /**
   * Maps a Firestore failure to the error the callers expect.
   *
   * @return the matching [AppointmentError], or [AppointmentError.Unknown] with this exception.
   */
  private fun Exception.toAppointmentError(): AppointmentError =
      when (this) {
        is FirebaseFirestoreException ->
            when (code) {
              FirebaseFirestoreException.Code.NOT_FOUND -> AppointmentError.NotFound()
              FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                  AppointmentError.PermissionDenied()
              FirebaseFirestoreException.Code.UNAUTHENTICATED -> AppointmentError.NotAuthenticated()
              else -> AppointmentError.Unknown(this)
            }
        else -> AppointmentError.Unknown(this)
      }

  /**
   * The field names and paths are internal, so the rules tests send the writes the repository
   * really makes.
   */
  internal companion object {
    private const val TAG = "FirebaseAppointmentRepository"
    private const val CARE_CIRCLES_COLLECTION = "careCircles"
    private const val APPOINTMENTS_COLLECTION = "appointments"
    private const val FAILURE_BUFFER = 16

    /** The first start, which the calendar's query and an edit use. */
    @JvmField val START_AT_FIELD = Appointment::startAt.name

    /** The end of the last occurrence, which the calendar's query and an edit use. */
    @JvmField val LAST_END_AT_FIELD = Appointment::lastEndAt.name

    /** The last editor, which an edit and [cancelOccurrence] set. */
    @JvmField val UPDATED_BY_FIELD = Appointment::updatedBy.name

    /** The time of the last change, which an edit and [cancelOccurrence] set. */
    @JvmField val UPDATED_AT_FIELD = Appointment::updatedAt.name

    /** The field of the recurrence, whose fields an edit writes one by one. */
    @JvmField val RECURRENCE_FIELD = Appointment::recurrence.name

    /** The path of the cancelled starts, which [cancelOccurrence] adds to. */
    @JvmField val CANCELLED_STARTS_PATH = "$RECURRENCE_FIELD.${Recurrence::cancelledStarts.name}"

    // The other fields an edit writes, and the field of each recurrence value. The rules tests
    // don't need them, so they stay private.
    private val TITLE_FIELD = Appointment::title.name
    private val NOTES_FIELD = Appointment::notes.name
    private val DURATION_MINUTES_FIELD = Appointment::durationMinutes.name
    private val LOCATION_FIELD = Appointment::location.name
    private val ATTENDEE_IDS_FIELD = Appointment::attendeeIds.name
    private val REMINDER_MINUTES_BEFORE_FIELD = Appointment::reminderMinutesBefore.name
    private val UNIT_PATH = "$RECURRENCE_FIELD.${Recurrence::unit.name}"
    private val EVERY_PATH = "$RECURRENCE_FIELD.${Recurrence::every.name}"
    private val UNTIL_AT_PATH = "$RECURRENCE_FIELD.${Recurrence::untilAt.name}"
    private val ZONE_ID_PATH = "$RECURRENCE_FIELD.${Recurrence::zoneId.name}"

    // How long hasUnsyncedWrites waits for the server. Long enough for a write to be sent online,
    // short enough not to keep the user waiting at sign-out.
    private val UNSYNCED_WAIT = 2.seconds

    // Runs the failure listener on the thread that completes the task, not on the main thread.
    // tryEmit is safe from any thread, and tests then need no Android looper.
    private val DIRECT_EXECUTOR = Executor(Runnable::run)

    /**
     * The paths an edit writes for [recurrence]. Each field of a series is its own path, and the
     * cancelled starts are left out, so an edit keeps a cancellation made meanwhile on another
     * phone. When an appointment becomes a series, Firestore creates the map and the cancelled
     * starts read back empty.
     *
     * @return null for the whole recurrence of a one-off appointment, or a path for each field of a
     *   series except the cancelled starts.
     */
    fun recurrenceFields(recurrence: Recurrence?): Map<String, Any?> =
        if (recurrence == null) {
          mapOf(RECURRENCE_FIELD to null)
        } else {
          mapOf(
              UNIT_PATH to recurrence.unit.name,
              EVERY_PATH to recurrence.every,
              UNTIL_AT_PATH to recurrence.untilAt,
              ZONE_ID_PATH to recurrence.zoneId,
          )
        }
  }
}
