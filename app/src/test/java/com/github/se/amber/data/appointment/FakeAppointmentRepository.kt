// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.Synced
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.MAX_CANCELLED_STARTS
import com.github.se.amber.model.calendar.dayWindow
import com.github.se.amber.model.calendar.overlaps
import com.github.se.amber.model.circle.CareCircle
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * An [AppointmentRepository] that keeps the appointments in memory, for ViewModel tests.
 *
 * It saves what it is given as is: it doesn't check, trim or fill in any field, with one exception.
 * [addAppointment] handles the patient like the real repository. It refuses a circle without a
 * patient with [AppointmentError.NoPatient], and copies the circle's patientId into the
 * appointment. A ViewModel has no other way to get either, so its tests need the fake to do it. Set
 * [failWith] to make every write fail with that error, without saving anything. Call
 * [emitWriteFailure] to act as if the server refused a write.
 *
 * [observeAppointments] uses `endAt()` where the real repository uses [Appointment.lastEndAt],
 * since the fake doesn't fill it in. Every appointment it lists is synced. Its days are counted in
 * [zone], UTC unless a test passes another one.
 *
 * Like the real repository, an update or a cancellation of an appointment that isn't saved succeeds
 * but changes nothing, and is reported in [writeFailures] as [AppointmentError.NotFound]. An update
 * keeps the saved cancelled starts. A cancellation of an appointment saved without a recurrence is
 * reported as [AppointmentError.PermissionDenied], since the rules refuse it.
 */
class FakeAppointmentRepository(private val zone: ZoneId = ZoneOffset.UTC) : AppointmentRepository {

  /** When not null, every write fails with this error and changes nothing. */
  var failWith: AppointmentError? = null

  /** When not null, [getAppointments] fails with this error. */
  var readFailWith: AppointmentError? = null

  /** What [getAppointments] gives as [AppointmentsRead.isFromCache]. */
  var readFromCache = false

  /** What [hasUnsyncedWrites] returns. Every write of the fake is synced at once unless set. */
  var unsyncedWrites = false

  // By circle id, then by appointment id, in the order they were first added.
  private val circles = MutableStateFlow<Map<String, Map<String, Appointment>>>(emptyMap())
  private val failures =
      MutableSharedFlow<AppointmentWriteFailure>(extraBufferCapacity = FAILURE_BUFFER)
  private var lastId = 0

  /** The failures sent with [emitWriteFailure], and the writes the real server would refuse. */
  override val writeFailures: Flow<AppointmentWriteFailure> = failures.asSharedFlow()

  /** The appointments saved in [circleId], in the order they were first added. */
  fun appointmentsOf(circleId: String): List<Appointment> =
      circles.value[circleId]?.values?.toList().orEmpty()

  /** Sends [failure] to the collectors of [writeFailures]. */
  suspend fun emitWriteFailure(failure: AppointmentWriteFailure) = failures.emit(failure)

  /**
   * Watches the appointments of [circleId] that overlap the [days] days from [firstDay] in [zone],
   * sorted by start. Like the real repository, it emits only when this list changes, not when
   * another circle does.
   *
   * The ids aren't checked, as in the writes. An invalid circle id gives an empty list, not
   * [AppointmentError.InvalidCircleId]. The flow never ends with
   * [AppointmentError.PermissionDenied] either.
   *
   * @return the live list, every appointment synced.
   */
  override fun observeAppointments(
      circleId: String,
      firstDay: LocalDate,
      days: Int,
  ): Flow<List<Synced<Appointment>>> {
    val window = dayWindow(firstDay, days, zone)
    return circles
        .map { all ->
          all[circleId]
              .orEmpty()
              .values
              .filter { it.overlaps(window) }
              .sortedWith(compareBy({ it.startAt }, { it.id }))
              .map { Synced(it, isSynced = true) }
        }
        .distinctUntilChanged()
  }

  /**
   * The appointments [observeAppointments] would list first, read once. The fake has no server and
   * no cache, so it always gives what it holds, unless [readFailWith] is set. It says they come
   * from the cache when [readFromCache] is set.
   *
   * @return the appointments sorted by start, or a failure with [readFailWith].
   */
  override suspend fun getAppointments(
      circleId: String,
      firstDay: LocalDate,
      days: Int,
  ): Result<AppointmentsRead> {
    readFailWith?.let {
      return Result.failure(it)
    }
    val appointments = observeAppointments(circleId, firstDay, days).first().map { it.value }
    return Result.success(AppointmentsRead(appointments, readFromCache))
  }

  /** @return "appointment-1", then "appointment-2", and so on. */
  override fun newId(): String = "appointment-${++lastId}"

  /**
   * Saves [appointment] with the patientId of [circle], unless [failWith] is set. Nothing else is
   * filled in.
   *
   * @return the saved appointment, or a failure with [failWith]. Without [failWith], a circle
   *   without a patient fails with [AppointmentError.NoPatient].
   */
  override suspend fun addAppointment(
      circle: CareCircle,
      appointment: Appointment,
  ): Result<Appointment> {
    failWith?.let {
      return Result.failure(it)
    }
    if (circle.patientId.isEmpty()) return Result.failure(AppointmentError.NoPatient())
    val saved = appointment.copy(patientId = circle.patientId)
    save(circle.id, saved)
    return Result.success(saved)
  }

  /**
   * Replaces the saved appointment with [appointment], unless [failWith] is set. The saved
   * cancelled starts are kept. If it isn't saved, nothing changes and [AppointmentError.NotFound]
   * is reported in [writeFailures].
   *
   * @return [appointment], or a failure with [failWith].
   */
  override suspend fun updateAppointment(
      circleId: String,
      appointment: Appointment,
  ): Result<Appointment> {
    failWith?.let {
      return Result.failure(it)
    }
    val saved = circles.value[circleId]?.get(appointment.id)
    if (saved == null) {
      refuseUpdate(appointment.id, AppointmentError.NotFound())
    } else {
      val cancelled = saved.recurrence?.cancelledStarts.orEmpty()
      save(
          circleId,
          appointment.copy(recurrence = appointment.recurrence?.copy(cancelledStarts = cancelled)),
      )
    }
    return Result.success(appointment)
  }

  /**
   * Adds the start of [occurrence] to the cancelled starts of the saved series, once, unless
   * [failWith] is set. A missing appointment, or one saved without a recurrence, changes nothing
   * and is reported in [writeFailures].
   *
   * @return success, or a failure with [failWith]. Without [failWith], a series that already holds
   *   [MAX_CANCELLED_STARTS] cancelled starts fails with [AppointmentError.InvalidAppointment].
   * @throws IllegalArgumentException if [occurrence] has no recurrence, as in the real repository.
   */
  override suspend fun cancelOccurrence(circleId: String, occurrence: Appointment): Result<Unit> {
    val known = requireNotNull(occurrence.recurrence).cancelledStarts
    failWith?.let {
      return Result.failure(it)
    }
    val start = occurrence.startAt
    if (start !in known && known.size >= MAX_CANCELLED_STARTS) {
      return Result.failure(
          AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_RECURRENCE)
      )
    }
    val saved = circles.value[circleId]?.get(occurrence.id)
    val recurrence = saved?.recurrence
    when {
      saved == null -> refuseUpdate(occurrence.id, AppointmentError.NotFound())
      recurrence == null -> refuseUpdate(occurrence.id, AppointmentError.PermissionDenied())
      else -> {
        val cancelled = (recurrence.cancelledStarts + start).distinct()
        save(circleId, saved.copy(recurrence = recurrence.copy(cancelledStarts = cancelled)))
      }
    }
    return Result.success(Unit)
  }

  /**
   * Removes the appointment [appointmentId] from [circleId], unless [failWith] is set.
   *
   * @return success, even if there was no such appointment, or a failure with [failWith].
   */
  override suspend fun deleteAppointment(circleId: String, appointmentId: String): Result<Unit> {
    failWith?.let {
      return Result.failure(it)
    }
    circles.update { all -> all + (circleId to all[circleId].orEmpty().minus(appointmentId)) }
    return Result.success(Unit)
  }

  /** @return [unsyncedWrites]. */
  override suspend fun hasUnsyncedWrites(): Boolean = unsyncedWrites

  /** Reports an update of [appointmentId] that the real server would refuse with [error]. */
  private fun refuseUpdate(appointmentId: String, error: AppointmentError) {
    failures.tryEmit(AppointmentWriteFailure(appointmentId, AppointmentWrite.UPDATE, error))
  }

  /** Adds or replaces [appointment] in [circleId], keeping its place if it was already there. */
  private fun save(circleId: String, appointment: Appointment) {
    circles.update { all ->
      all + (circleId to all[circleId].orEmpty() + (appointment.id to appointment))
    }
  }

  private companion object {
    /** How many failures wait for a slow collector, as in the real repository. */
    const val FAILURE_BUFFER = 16
  }
}
