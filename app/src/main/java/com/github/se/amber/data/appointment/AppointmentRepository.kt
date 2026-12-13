// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.helpers.Synced
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.circle.CareCircle
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow

/**
 * Creates, edits, deletes and reads the appointments of a care circle, stored at
 * careCircles/{circleId}/appointments/{id}.
 *
 * One document holds a whole series. The repository reads in two ways:
 * - occurrences, to show or plan them: [observeOccurrences] for screens, and [getOccurrences] for
 *   one fresh answer. Each occurrence is a copy of its appointment with its own start;
 * - one stored appointment, to change it: [getAppointment].
 *
 * Writes don't wait for the server. Each write is saved on the phone first, and the call then
 * returns. The phone sends it once it is online, even after the app is restarted. So a successful
 * [Result] means "saved on this phone", not "the server has it".
 *
 * The server can still refuse a write later: when the security rules deny it, or when someone else
 * deleted the appointment meanwhile. The phone then undoes the change, and the repository reports
 * it in [writeFailures].
 *
 * Every failed [Result] contains an [AppointmentError]. Cancellation is rethrown.
 */
interface AppointmentRepository {

  // Reads

  /**
   * The phone's time zone, read on each call. The reads count the days of their window in it, so a
   * caller finds today in it too. A caller that took today from another zone could get a window one
   * day off. Each series still counts its occurrences in its own zone.
   *
   * @return the zone the days of a window are counted in.
   */
  fun zone(): ZoneId

  /**
   * Watches the occurrences of the circle [circleId] that happen, at least in part, during the
   * [days] days that start with [firstDay]. Emits the list right away, then again on every change,
   * until the collector stops. This is the read for screens.
   *
   * The window runs from midnight at the start of [firstDay] to midnight at the end of its last
   * day, in [zone]. For example, Monday 17 November with 7 [days] covers Monday 17 to Sunday 23
   * November. An occurrence that started before the window and isn't over is listed too. Every
   * status is listed: use `statusAt` to tell them apart.
   *
   * Each item is an occurrence from `occurrencesIn`, sorted by start, then by id. The occurrences
   * of one series share their id, so a list key must be `occurrenceKey()`. To edit, read the
   * appointment with [getAppointment]. Never save an occurrence. To cancel one, pass it to
   * [cancelOccurrence].
   *
   * [Synced.isSynced] is false while the appointment has a write the server hasn't confirmed. A
   * write made on this phone shows up right away, even offline. Going offline doesn't end the flow.
   * It ends with [AppointmentError.InvalidCircleId] for an invalid id, or with
   * [AppointmentError.PermissionDenied] when the user can't read the circle, for example after
   * leaving it.
   *
   * @param circleId the id of the care circle.
   * @param firstDay the first day of the window. It is included.
   * @param days how many days the window holds. It must be at least 1.
   * @return the live list, which ends with an [AppointmentError].
   * @throws IllegalArgumentException if [days] is 0 or less. That is a bug in the caller.
   */
  fun observeOccurrences(
      circleId: String,
      firstDay: LocalDate,
      days: Int,
  ): Flow<List<Synced<Appointment>>>

  /**
   * Reads once the occurrences of [observeOccurrences], for code that needs one fresh answer, like
   * the reminder check that runs after the app was closed for hours.
   *
   * The first list of [observeOccurrences] can't serve: it often comes from the cache, even online.
   * So online, this read asks the server, for at most [SERVER_WAIT]. If the server doesn't answer
   * in time, or can't be reached, it reads the phone's cache instead, and says so with
   * [OccurrencesRead.isFromCache]. When the phone is offline, it reads the cache at once, without
   * asking the server.
   *
   * @param circleId the id of the care circle.
   * @param firstDay the first day of the window. It is included.
   * @param days how many days the window holds. It must be at least 1.
   * @return the occurrences and where they came from, or a failure with
   *   [AppointmentError.InvalidCircleId] or [AppointmentError.PermissionDenied].
   * @throws IllegalArgumentException if [days] is 0 or less. That is a bug in the caller.
   */
  suspend fun getOccurrences(
      circleId: String,
      firstDay: LocalDate,
      days: Int,
  ): Result<OccurrencesRead>

  /**
   * Reads once the appointment [appointmentId] as it is stored: for a series, the whole series with
   * its first start. This is the read before an edit, since [updateAppointment] needs the stored
   * appointment, not an occurrence. Offline, it reads the phone's cache.
   *
   * @param circleId the id of the care circle.
   * @param appointmentId the id of the appointment.
   * @return the appointment, null if it doesn't exist, or a failure with
   *   [AppointmentError.InvalidCircleId], [AppointmentError.InvalidAppointmentId],
   *   [AppointmentError.PermissionDenied], or [AppointmentError.Unreadable] when this version of
   *   the app can't read it.
   */
  suspend fun getAppointment(circleId: String, appointmentId: String): Result<Appointment?>

  // Writes

  /**
   * Generates a new appointment id on the phone, without writing anything. It works offline. Pass
   * it as [Appointment.id] to [addAppointment].
   *
   * @return a new random id, not used by any appointment yet.
   */
  fun newId(): String

  /**
   * Saves a new appointment in [circle] and returns it as saved. Use the returned appointment, not
   * the caller's copy.
   *
   * It takes the whole circle because [Appointment.patientId] comes from it, and can't change
   * later. [appointment] must have an id from [newId], and its `validationError()` must be null.
   * The repository trims the title and the notes, and sets the patient, the creator and update
   * fields, and [Appointment.lastEndAt]. It ignores the caller's values for them.
   *
   * The attendees must be members of the circle. Only the security rules check it, and a refusal is
   * reported in [writeFailures] as [AppointmentError.PermissionDenied].
   *
   * Fails right away, without writing anything, with:
   * - [AppointmentError.InvalidCircleId] or [AppointmentError.InvalidAppointmentId] for an id that
   *   is blank, has spaces around it, or holds a slash;
   * - [AppointmentError.NoPatient] when the patient hasn't joined [circle] yet;
   * - [AppointmentError.InvalidAppointment] when `validationError()` isn't null;
   * - [AppointmentError.NotAuthenticated] when nobody is signed in.
   *
   * @param circle the care circle, as last loaded, so its patientId is up to date.
   * @param appointment the new appointment, with an id from [newId].
   * @return the appointment as saved on the phone, or a failure with an [AppointmentError].
   */
  suspend fun addAppointment(circle: CareCircle, appointment: Appointment): Result<Appointment>

  /**
   * Saves the changes to an existing appointment and returns it as saved.
   *
   * It writes the editable fields: the title, the notes, [Appointment.startAt],
   * [Appointment.durationMinutes], [Appointment.recurrence], [Appointment.location],
   * [Appointment.attendeeIds] and [Appointment.reminderMinutesBefore]. Like [addAppointment], it
   * trims the text and sets the update fields and [Appointment.lastEndAt]. The creator fields and
   * the patient are never written, and the returned appointment keeps the caller's values for them.
   *
   * Pass the stored appointment, with the changes applied. An occurrence from `occurrencesIn` would
   * move the whole series to its day. The cancelled starts of [Appointment.recurrence] are never
   * written, so an edit keeps a cancellation made meanwhile on another phone. The returned
   * appointment keeps the caller's cancelled starts.
   *
   * Read the stored appointment with [getAppointment].
   *
   * An edit never brings back a deleted appointment. The server refuses it, and it is reported in
   * [writeFailures] as [AppointmentError.NotFound].
   *
   * Fails right away for the same reasons as [addAppointment], except [AppointmentError.NoPatient].
   *
   * @param circleId the id of the care circle the appointment belongs to.
   * @param appointment the appointment with its new values. Its id says which one to change.
   * @return the appointment as saved on the phone, or a failure with an [AppointmentError].
   */
  suspend fun updateAppointment(circleId: String, appointment: Appointment): Result<Appointment>

  /**
   * Cancels one occurrence of a series, and keeps the others. It adds the occurrence's start to the
   * series' cancelled starts, and sets the update fields.
   *
   * Pass an occurrence from `occurrencesIn`, so its start is a real one. An appointment that
   * doesn't repeat can't be cancelled this way. Delete it instead.
   *
   * A refusal is reported in [writeFailures] as an [AppointmentWrite.UPDATE]. Fails right away for
   * the same reasons as [deleteAppointment], and with [AppointmentError.InvalidAppointment] when
   * the series already holds `MAX_CANCELLED_STARTS` cancelled starts.
   *
   * @param circleId the id of the care circle the appointment belongs to.
   * @param occurrence the occurrence to cancel.
   * @return success once the cancellation is saved on the phone, or a failure with an
   *   [AppointmentError].
   * @throws IllegalArgumentException if [occurrence] has no recurrence. That is a bug in the
   *   caller.
   */
  suspend fun cancelOccurrence(circleId: String, occurrence: Appointment): Result<Unit>

  /**
   * Deletes the appointment [appointmentId] of the circle [circleId], every occurrence of a series
   * included. Deleting an appointment that doesn't exist succeeds.
   *
   * Fails right away, without deleting anything, with [AppointmentError.InvalidCircleId] or
   * [AppointmentError.InvalidAppointmentId] for an invalid id, as in [addAppointment], and with
   * [AppointmentError.NotAuthenticated] when nobody is signed in.
   *
   * @param circleId the id of the care circle the appointment belongs to.
   * @param appointmentId the id of the appointment to delete.
   * @return success once the deletion is saved on the phone, or a failure with an
   *   [AppointmentError].
   */
  suspend fun deleteAppointment(circleId: String, appointmentId: String): Result<Unit>

  // Sync

  /**
   * The writes the server refused after the call that made them had returned. The phone has already
   * undone the change. The screen collects this flow to tell the user their change wasn't saved.
   *
   * It doesn't replay past failures: a failure nobody collects is lost, though the data on the
   * phone is still correct. It only reports while the app runs. A write made offline and refused
   * after a restart reports nothing.
   */
  val writeFailures: Flow<AppointmentWriteFailure>

  /**
   * Tells whether this phone still has changes the server hasn't received. Call it before signing
   * out: the next user's account would otherwise send them, and the server would refuse them
   * without a word.
   *
   * It covers every pending Firestore write of the app, not only appointments. It waits up to
   * [UNSYNCED_WAIT] for the server to receive them. If the wait fails, for example because the user
   * changed, it returns true, since nothing confirms the writes were received.
   *
   * @return false only if the server received every write within [UNSYNCED_WAIT].
   */
  suspend fun hasUnsyncedWrites(): Boolean

  companion object {
    /**
     * How long [getOccurrences] waits for the server before it reads the phone's cache. The
     * reminder alarm gives its check about 9 seconds, so the check still has time to show the
     * reminders and set the alarm again.
     */
    val SERVER_WAIT: Duration = 5.seconds

    /**
     * How long [hasUnsyncedWrites] waits for the server. Long enough for a write to be sent online,
     * short enough not to keep the user waiting at sign-out.
     */
    val UNSYNCED_WAIT: Duration = 2.seconds
  }
}

/**
 * What [AppointmentRepository.getOccurrences] read.
 *
 * @property occurrences the occurrences, sorted by start, then by id.
 * @property isFromCache true when the server didn't answer, so they come from what this phone had
 *   already loaded. They can then be old, or missing.
 */
data class OccurrencesRead(val occurrences: List<Appointment>, val isFromCache: Boolean)

/** The kinds of writes [AppointmentRepository] makes. */
enum class AppointmentWrite {
  /** Made by [AppointmentRepository.addAppointment]. */
  ADD,

  /**
   * Made by [AppointmentRepository.updateAppointment] and [AppointmentRepository.cancelOccurrence].
   */
  UPDATE,

  /** Made by [AppointmentRepository.deleteAppointment]. */
  DELETE,
}

/**
 * A write the server refused after the call had returned. Reported in
 * [AppointmentRepository.writeFailures].
 *
 * @property appointmentId the id of the appointment the write was for.
 * @property write the kind of write that was refused.
 * @property error why the server refused it. Usually [AppointmentError.PermissionDenied] or
 *   [AppointmentError.NotFound].
 */
data class AppointmentWriteFailure(
    val appointmentId: String,
    val write: AppointmentWrite,
    val error: AppointmentError,
)

/**
 * Typed failures returned by [AppointmentRepository].
 *
 * Messages are developer-facing diagnostics. The UI must map each subtype to a string resource
 * instead of displaying [message].
 *
 * The subtypes are classes, not objects. An exception records the stack trace of the place it is
 * created. A single shared object would carry the trace of its first use everywhere. Each failure
 * is therefore a new instance. Check its type with `is`.
 *
 * Two errors are equal when they have the same subtype and equal fields, so tests and
 * [AppointmentWriteFailure] can compare them. For [Unknown], the field is the original exception
 * itself.
 */
sealed class AppointmentError(message: String, cause: Throwable? = null) :
    Exception(message, cause) {

  /** Equal to any error of the same subtype. The data class subtypes replace it. */
  override fun equals(other: Any?): Boolean = other != null && other::class == this::class

  override fun hashCode(): Int = this::class.hashCode()

  /** The care circle id is invalid. See [AppointmentRepository.addAppointment]. */
  class InvalidCircleId : AppointmentError("A valid care circle ID is required")

  /** The appointment id is invalid. See [AppointmentRepository.addAppointment]. */
  class InvalidAppointmentId : AppointmentError("A valid appointment ID is required")

  /**
   * The circle has no patient yet, so an appointment can't be created. The patient joins when their
   * phone redeems an invitation. See [AppointmentRepository.addAppointment].
   */
  class NoPatient : AppointmentError("The care circle has no patient yet")

  /** The appointment can't be saved. [reason] says why, so the form can point at the field. */
  data class InvalidAppointment(val reason: AppointmentValidationError) :
      AppointmentError("The appointment is invalid: $reason")

  /** The appointment doesn't exist. Someone else may have deleted it. */
  class NotFound : AppointmentError("The appointment does not exist")

  /** Nobody is signed in. */
  class NotAuthenticated : AppointmentError("No user is signed in")

  /** The security rules refused the write. For example, the user isn't a member of this circle. */
  class PermissionDenied : AppointmentError("You do not have permission to change this appointment")

  /**
   * The appointment exists, but this version of the app can't read it, for example a unit a newer
   * version added. A screen can ask to update the app. See [AppointmentRepository.getAppointment].
   *
   * @param cause the reading error.
   */
  class Unreadable(cause: Throwable? = null) :
      AppointmentError("This version of the app can't read the appointment", cause)

  /** Any other failure. [source] is the original exception, kept as the cause. */
  data class Unknown(val source: Throwable) :
      AppointmentError("The appointment operation failed", source)
}
