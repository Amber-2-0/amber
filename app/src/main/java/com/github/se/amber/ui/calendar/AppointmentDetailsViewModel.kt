// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentError
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.AppointmentRepositoryProvider
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.circle.findActiveCircleId
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.profile.ProfileReadError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.isRepeating
import com.github.se.amber.model.appointment.zoneOrNull
import com.github.se.amber.model.calendar.endDateTime
import com.github.se.amber.model.calendar.startDateTime
import com.github.se.amber.model.calendar.toLocalDate
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.displayNameOf
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.networkErrorMessage
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * UI state of the popup showing the information of one appointment.
 *
 * @property title the title of the appointment, shown as typed.
 * @property start when the appointment starts, in the phone's time zone. Null when the start isn't
 *   known: the popup then says there is no date and no time. For an occurrence of a series, it is
 *   the start of that occurrence.
 * @property end when the appointment ends, in the phone's time zone. An unknown duration counts as
 *   60 minutes, as in `CalendarEvent.endAt()`, so that the popup and the calendar status agree.
 *   Null only when [start] is null too; if it were null alone, the popup would show the start time
 *   alone.
 * @property repeatRhythm how often the appointment repeats ("every 2 weeks"), or null when it
 *   happens once.
 * @property repeatUntil the last day an occurrence may start on, in the time zone of the series, or
 *   in the zone of the popup when the series has none it can read. Null when the series has no end,
 *   or when the appointment happens once.
 * @property location the name of the place, or null when there is none.
 * @property notes the note of the appointment, or null when there is none.
 * @property hasAttendees whether the appointment lists anyone in [Appointment.attendeeIds], so the
 *   popup can tell "none" from "names still loading".
 * @property attendeeNames the names of the members who come along, in the order of
 *   [Appointment.attendeeIds]. Empty when there is none, or until the names have been loaded.
 * @property reminderMinutesBefore when the reminders come, in minutes before the start, the
 *   earliest first. It is empty when there is none.
 * @property isDeleting whether a cancellation or a deletion is being saved, so it isn't sent twice.
 * @property errorMsgRes the error of the last cancellation or deletion, as a string resource, if
 *   any. It is only shown inside the delete popup.
 */
data class AppointmentDetailsUIState(
    val title: String = "",
    val start: LocalDateTime? = null,
    val end: LocalDateTime? = null,
    val repeatRhythm: UiText? = null,
    val repeatUntil: LocalDate? = null,
    val location: UiText? = null,
    val notes: UiText? = null,
    val hasAttendees: Boolean = false,
    val attendeeNames: List<UiText> = emptyList(),
    val reminderMinutesBefore: List<Int> = emptyList(),
    val isDeleting: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
)

/** One-shot events sent by [AppointmentDetailsViewModel] to the popup. */
sealed interface AppointmentDetailsEvent {
  /**
   * The occurrence was cancelled or the appointment deleted, so the popup can close. The calendar
   * follows on its own, since it watches the appointments.
   */
  data object Deleted : AppointmentDetailsEvent
}

/**
 * ViewModel of [AppointmentDetailsPopup]: it holds what the popup shows, and cancels or deletes the
 * appointment.
 *
 * The appointment comes from the list it was picked in, which is already kept up to date.
 * [showAppointment] turns it into the state, then loads attendee names from the active circle.
 *
 * The care circle of the appointment is the one the user works in when it is shown. A cancellation
 * or deletion then goes to that circle, even if the user switches circles before confirming. Only a
 * circle that was found is kept: when reading it failed or found none, the next write reads it
 * again, so that trying again can work.
 *
 * The repositories are given as functions, so they are only built once an appointment is shown. The
 * previews, which only give an [initialState], never build them.
 *
 * @param initialState the state the popup shows before an appointment is given, for example in the
 *   previews and the tests. Defaults to an empty state.
 * @param appointmentRepo gives the repository used to cancel and delete the appointment.
 * @param authRepo gives the repository used to access the currently authenticated user.
 * @param profileRepo gives the repository used to load the authenticated user's profile.
 * @param activeCircleRepo gives the repository used to find the care circle the user works in.
 * @param careCircleRepo gives the repository used to load that care circle, to resolve attendee
 *   names.
 * @param connectivityMonitor gives the monitor that tells an offline phone from a server that
 *   doesn't answer, when the care circle can't be read.
 */
class AppointmentDetailsViewModel(
    initialState: AppointmentDetailsUIState = AppointmentDetailsUIState(),
    private val appointmentRepo: () -> AppointmentRepository = {
      AppointmentRepositoryProvider.default.repository
    },
    private val authRepo: () -> AuthRepository = { AuthRepositoryProvider.default.repository },
    private val profileRepo: () -> ProfileRepository = {
      ProfileRepositoryProvider.default.repository
    },
    private val activeCircleRepo: () -> ActiveCircleRepository = {
      ActiveCircleRepositoryProvider.default.repository
    },
    private val careCircleRepo: () -> CareCircleRepository = {
      CareCircleRepositoryProvider.default.repository
    },
    private val connectivityMonitor: () -> ConnectivityMonitor = {
      ConnectivityMonitorProvider.default.monitor
    },
) : ViewModel() {

  private val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<AppointmentDetailsUIState> = _uiState.asStateFlow()

  private val _events = Channel<AppointmentDetailsEvent>(Channel.BUFFERED)

  /** The one-shot events of the popup, such as [AppointmentDetailsEvent.Deleted]. */
  val events: Flow<AppointmentDetailsEvent> = _events.receiveAsFlow()

  /** The appointment shown, as given to [showAppointment]: an occurrence for a series. */
  private var shown: Appointment? = null

  /**
   * The care circle of [shown], read when it was shown. Null before an appointment is shown, and
   * after a lookup that failed or found no circle, so that the next write reads it again.
   */
  private var shownCircleId: Deferred<Result<String?>>? = null

  /** The cancellation or deletion running for [shown], if any. */
  private var writeJob: Job? = null

  /** The attendee-name lookup running for [shown], if any. */
  private var attendeeNamesJob: Job? = null

  /**
   * Makes the popup show [appointment], replacing what it showed before.
   *
   * A cancellation or deletion still running for the previous appointment stops being followed: its
   * result doesn't show on [appointment]. The write may still reach the repository. Attendee names
   * are loaded afterwards and fill [AppointmentDetailsUIState.attendeeNames].
   *
   * @param appointment the appointment to show. For a series, it is the occurrence that was picked,
   *   so that this very occurrence can be cancelled.
   * @param zone the time zone the date and the times are shown in. Defaults to the phone's.
   */
  fun showAppointment(
      appointment: Appointment,
      zone: ZoneId = ZoneId.systemDefault(),
  ) {
    shown = appointment
    writeJob?.cancel()
    attendeeNamesJob?.cancel()
    _uiState.value = appointmentDetailsState(appointment, zone)
    shownCircleId?.cancel()
    shownCircleId = newCircleLookup()
    loadAttendeeNames(appointment)
  }

  /**
   * Resolves [Appointment.attendeeIds] into display names for the popup. Does nothing when there is
   * none. A failure fills [AppointmentDetailsUIState.attendeeNames] with [R.string.unknownMember]
   * labels so the popup never shows a blank attendees line or raw uids.
   */
  private fun loadAttendeeNames(appointment: Appointment) {
    val ids = appointment.attendeeIds
    if (ids.isEmpty()) return
    val circleLookup = shownCircleId ?: newCircleLookup().also { shownCircleId = it }
    attendeeNamesJob = viewModelScope.launch {
      try {
        val names = resolveAttendeeNames(ids, circleLookup)
        ensureActive()
        if (shown !== appointment) return@launch
        _uiState.update { it.copy(attendeeNames = names) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Loading attendee names failed", e)
        if (shown !== appointment) return@launch
        _uiState.update { it.copy(attendeeNames = unknownAttendeeLabels(ids.size)) }
      }
    }
  }

  /**
   * Names for [ids], using the active circle's nicknames when available and each member's profile.
   * An unreadable member is labelled with [R.string.unknownMember].
   */
  private suspend fun resolveAttendeeNames(
      ids: List<String>,
      circleLookup: Deferred<Result<String?>>,
  ): List<UiText> {
    val viewerUid = authRepo().currentUser?.uid
    val circle =
        circleLookup.await().getOrNull()?.let { circleId ->
          careCircleRepo().getCircle(circleId).getOrNull()
        }
    val members = loadMemberPeople(profileRepo(), ids)
    var unknownCount = 0
    return ids.map { id ->
      attendeeDisplayName(id, viewerUid, circle, members)?.let { UiText.Dynamic(it) }
          ?: UiText.Resource(R.string.unknownMember, listOf(++unknownCount))
    }
  }

  /**
   * Cancels the occurrence shown, and keeps the rest of the series on the calendar. Does nothing
   * for an appointment that happens once, or while an earlier cancellation or deletion is running.
   *
   * Any problem is shown through [AppointmentDetailsUIState.errorMsgRes]. On success,
   * [AppointmentDetailsEvent.Deleted] is sent.
   */
  fun cancelOccurrence() {
    val occurrence = shown?.takeIf { it.isRepeating() } ?: return
    write(R.string.appointmentDetailsErrorCancel) { circleId ->
      appointmentRepo().cancelOccurrence(circleId, occurrence)
    }
  }

  /**
   * Deletes the appointment shown, with every occurrence of a series. Does nothing while an earlier
   * cancellation or deletion is running.
   *
   * Any problem is shown through [AppointmentDetailsUIState.errorMsgRes]. On success,
   * [AppointmentDetailsEvent.Deleted] is sent.
   */
  fun deleteAppointment() {
    val appointment = shown ?: return
    write(R.string.appointmentDetailsErrorDelete) { circleId ->
      appointmentRepo().deleteAppointment(circleId, appointment.id)
    }
  }

  /** Clears the current error message from the UI state. */
  fun clearErrorMsg() {
    _uiState.update { it.copy(errorMsgRes = null) }
  }

  /**
   * Runs [action] on the care circle of the appointment shown, and reports how it went.
   *
   * @param failureMsgRes the message shown when it fails.
   * @param action the write to make, given the id of the circle.
   */
  private fun write(@StringRes failureMsgRes: Int, action: suspend (String) -> Result<Unit>) {
    if (shown == null || _uiState.value.isDeleting) return
    val circleLookup = shownCircleId ?: newCircleLookup().also { shownCircleId = it }
    _uiState.update { it.copy(isDeleting = true, errorMsgRes = null) }
    writeJob = viewModelScope.launch {
      try {
        val circleId =
            circleLookup.await().getOrElse { error ->
              Log.e(TAG, "Reading the profile failed", error)
              forgetCircle(circleLookup)
              fail(profileErrorMsgResOf(error, failureMsgRes))
              return@launch
            }
        if (circleId == null) {
          forgetCircle(circleLookup)
          fail(R.string.appointmentErrorNoCircle)
          return@launch
        }
        val result = action(circleId)
        // The repository may answer after showAppointment stopped this write. Its result then
        // belongs to the previous appointment, and must not close or mark the one now shown.
        ensureActive()
        result
            .onSuccess {
              _uiState.update { it.copy(isDeleting = false) }
              _events.send(AppointmentDetailsEvent.Deleted)
            }
            .onFailure { error ->
              Log.e(TAG, "Writing the appointment failed", error)
              fail(errorMsgResOf(error, failureMsgRes))
            }
      } catch (e: CancellationException) {
        // Still active: showAppointment didn't stop this write, a step of it was cancelled on its
        // own. The popup must not stay stuck on deleting.
        if (isActive) {
          if (circleLookup.isCancelled) forgetCircle(circleLookup)
          _uiState.update { it.copy(isDeleting = false) }
        }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Writing the appointment failed", e)
        fail(failureMsgRes)
      }
    }
  }

  /** Starts reading the care circle the user works in. */
  private fun newCircleLookup(): Deferred<Result<String?>> = viewModelScope.async {
    activeCircleId()
  }

  /**
   * Forgets [lookup] when it is still the one of [shown], so that the next write reads the circle
   * again.
   */
  private fun forgetCircle(lookup: Deferred<Result<String?>>) {
    if (shownCircleId === lookup) shownCircleId = null
  }

  /**
   * The care circle the user works in, or null when there is none. Fails when the profile can't be
   * read.
   */
  private suspend fun activeCircleId(): Result<String?> =
      try {
        findActiveCircleId(authRepo(), profileRepo(), activeCircleRepo())
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }

  /**
   * The message to show for a failed cancellation or deletion. Only the failures the user can act
   * on get their own message. The others, such as an invalid id, get [failureMsgRes].
   *
   * @param error the failure returned by the repository.
   * @param failureMsgRes the generic message of the write.
   */
  @StringRes
  private fun errorMsgResOf(error: Throwable, @StringRes failureMsgRes: Int): Int =
      when (error) {
        // Only a cancellation fails this way: the series holds MAX_CANCELLED_STARTS cancelled
        // starts, so trying again can't work.
        is AppointmentError.InvalidAppointment if
            error.reason == AppointmentValidationError.INVALID_RECURRENCE
         -> R.string.appointmentDetailsErrorTooManyCancelled
        is AppointmentError.NotAuthenticated -> R.string.appointmentErrorNotSignedIn
        is AppointmentError.PermissionDenied -> R.string.appointmentErrorPermissionDenied
        else -> failureMsgRes
      }

  /**
   * The message to show when the profile, and so the care circle, can't be read. A network failure
   * says whether the phone is offline; any other failure gets [failureMsgRes].
   *
   * @param error the failure of reading the profile.
   * @param failureMsgRes the generic message of the write.
   */
  @StringRes
  private fun profileErrorMsgResOf(error: Throwable, @StringRes failureMsgRes: Int): Int =
      if (error is ProfileReadError.Network) connectivityMonitor().networkErrorMessage()
      else failureMsgRes

  /** Stops the cancellation or deletion and shows [errorMsgRes]. */
  private fun fail(@StringRes errorMsgRes: Int) {
    _uiState.update { it.copy(isDeleting = false, errorMsgRes = errorMsgRes) }
  }

  private companion object {
    const val TAG = "AppointmentDetailsVM"
  }
}

/**
 * What the popup shows for [appointment].
 *
 * A start that isn't set (zero or less, as `validationError` counts it) gives no date and no time.
 * A blank note or location is left out, so that the popup says there is none.
 *
 * @param appointment the appointment to show.
 * @param zone the time zone the date and the times are shown in.
 * @return the state of the popup.
 */
internal fun appointmentDetailsState(
    appointment: Appointment,
    zone: ZoneId = ZoneId.systemDefault(),
): AppointmentDetailsUIState {
  val hasStart = appointment.startAt > 0L
  val recurrence = appointment.recurrence?.takeIf { appointment.isRepeating() }
  return AppointmentDetailsUIState(
      title = appointment.title,
      start = if (hasStart) appointment.startDateTime(zone) else null,
      end = if (hasStart) appointment.endDateTime(zone) else null,
      repeatRhythm = recurrence?.let { recurrenceRhythm(it.unit, it.every) },
      // The last day is the one of the series' own zone, where it was chosen. A series without a
      // zone it can read uses the popup's zone, where its occurrences are shown, so its last
      // occurrence never falls after the shown day. The occurrence engine counts it in UTC instead,
      // but that only moves the clock times, not the end, which is a fixed instant.
      repeatUntil = recurrence?.untilAt?.let { it.toLocalDate(recurrence.zoneOrNull() ?: zone) },
      location = appointment.location?.placeName?.takeIf { it.isNotBlank() }?.let(UiText::Dynamic),
      notes = appointment.notes.takeIf { it.isNotBlank() }?.let(UiText::Dynamic),
      hasAttendees = appointment.attendeeIds.isNotEmpty(),
      // Names are filled asynchronously by [AppointmentDetailsViewModel.loadAttendeeNames].
      attendeeNames = emptyList(),
      // The earliest reminder is the one set the furthest before the start.
      reminderMinutesBefore = appointment.reminderMinutesBefore.distinct().sortedDescending(),
  )
}

/**
 * Display name for attendee [id]: the circle's nickname rules when [circle] is known, otherwise the
 * profile [Person] in [members].
 */
private fun attendeeDisplayName(
    id: String,
    viewerUid: String?,
    circle: CareCircle?,
    members: Map<String, Person>,
): String? {
  if (circle != null) return circle.displayNameOf(id, viewerUid, members)
  val person = members[id] ?: return null
  return person.nickname?.takeIf { it.isNotBlank() } ?: person.firstName.takeIf { it.isNotBlank() }
}

/** [count] distinct [R.string.unknownMember] labels, numbered from 1. */
private fun unknownAttendeeLabels(count: Int): List<UiText> {
  var unknownCount = 0
  return List(count) { UiText.Resource(R.string.unknownMember, listOf(++unknownCount)) }
}
