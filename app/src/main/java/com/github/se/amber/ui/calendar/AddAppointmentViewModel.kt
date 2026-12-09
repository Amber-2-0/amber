// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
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
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.calendar.DEFAULT_DURATION_MINUTES
import com.github.se.amber.model.calendar.MAX_DURATION_MINUTES
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.theme.MINUTES_PER_HOUR
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state of the add appointment screen.
 *
 * @property title the title of the appointment typed by the caregiver.
 * @property note the note of the appointment typed by the caregiver.
 * @property startTime the start time of the appointment on the chosen day.
 * @property durationMinutes how long the appointment lasts, in minutes.
 * @property isAdding whether the appointment is being saved, so it is not added twice.
 * @property errorMsgRes the error to display as a message, as a string resource, if any.
 */
data class AddAppointmentUIState(
    val title: String = "",
    val note: String = "",
    val startTime: LocalTime = LocalTime.now().truncatedTo(ChronoUnit.MINUTES),
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
    val isAdding: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
) {
  /** The whole hours of [durationMinutes], shown in the duration picker. */
  val durationHourPart: Int
    get() = durationMinutes / MINUTES_PER_HOUR

  /**
   * The minutes of [durationMinutes] left after [durationHourPart], shown in the duration picker.
   */
  val durationMinutePart: Int
    get() = durationMinutes % MINUTES_PER_HOUR

  /** Whether the event has a title and is not being added already, so the button can be pressed. */
  val canAdd: Boolean
    get() = title.isNotBlank() && !isAdding
}

/** One-shot events sent by [AddAppointmentViewModel] to the add appointment screen. */
sealed interface AddAppointmentEvent {
  /** The appointment was saved, so the screen can tell its caller through `onAddEvent`. */
  data object Added : AddAppointmentEvent
}

/**
 * Holds the add appointment screen state.
 *
 * The screen asks for a title, a note, a start time and a duration. Until it asks for the rest, the
 * other fields of the [Appointment] take the defaults below: an empty [GeoLocation] and no
 * attendee. The day comes from the calendar tap passed to [addAppointment]. Leaving the screen
 * stays in the composable: this class does not navigate.
 *
 * @param appointmentRepo The repository used to save the appointment.
 * @param authRepo The repository used to access the currently authenticated user.
 * @param profileRepo The repository used to load the authenticated user's profile.
 * @param activeCircleRepo The repository used to find the care circle the user is working in.
 * @param careCircleRepo The repository used to load that care circle, which the appointment needs.
 */
open class AddAppointmentViewModel(
    private val appointmentRepo: AppointmentRepository =
        AppointmentRepositoryProvider.default.repository,
    private val authRepo: AuthRepository = AuthRepositoryProvider.repository,
    private val profileRepo: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val activeCircleRepo: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    private val careCircleRepo: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
) : ViewModel() {
  private val _uiState = MutableStateFlow(AddAppointmentUIState())

  /** The state shown by the add appointment screen. */
  val uiState: StateFlow<AddAppointmentUIState> = _uiState.asStateFlow()

  private val _events = Channel<AddAppointmentEvent>(Channel.BUFFERED)

  /** The one-shot events of the screen, such as [AddAppointmentEvent.Added]. */
  val events: Flow<AddAppointmentEvent> = _events.receiveAsFlow()

  /** Stores [title] as the title of the appointment. */
  fun setTitle(title: String) {
    _uiState.update { it.copy(title = title) }
  }

  /** Stores [note] as the note of the appointment. */
  fun setNote(note: String) {
    _uiState.update { it.copy(note = note) }
  }

  /** Stores [hour]:[minute] as the start time of the appointment. */
  fun setStartTime(hour: Int, minute: Int) {
    _uiState.update { it.copy(startTime = LocalTime.of(hour, minute)) }
  }

  /**
   * Stores [hours] h [minutes] as the duration of the appointment.
   *
   * Does nothing when the total is outside `1..[MAX_DURATION_MINUTES]` minutes.
   */
  fun setDuration(hours: Int, minutes: Int) {
    val durationMinutes = hours * MINUTES_PER_HOUR + minutes
    if (durationMinutes !in 1..MAX_DURATION_MINUTES) return
    _uiState.update { it.copy(durationMinutes = durationMinutes) }
  }

  /** Clears the current error message from the UI state. */
  fun clearErrorMsg() {
    _uiState.update { it.copy(errorMsgRes = null) }
  }

  /**
   * Adds the typed event to the appointments of the active care circle, starting on [date] at
   * [AddAppointmentUIState.startTime] for [AddAppointmentUIState.durationMinutes].
   *
   * Does nothing while an earlier add is still running or while the title is empty: the screen
   * already disables its button then ([AddAppointmentUIState.canAdd]). Any problem is shown through
   * [AddAppointmentUIState.errorMsgRes]. On success, [AddAppointmentEvent.Added] is sent.
   *
   * @param date the day of the appointment, the day clicked on the calendar. Today by default.
   */
  fun addAppointment(date: LocalDate = LocalDate.now()) {
    val state = _uiState.value
    if (!state.canAdd) return

    val appointment =
        Appointment(
            id = appointmentRepo.newId(),
            title = state.title,
            notes = state.note,
            // TODO: will need to add a field allowing the user to select
            //  1. a location
            //  2. chips for all the attendees
            startAt =
                date
                    .atTime(state.startTime)
                    .atZone(ZoneId.systemDefault())
                    .toInstant()
                    .toEpochMilli(),
            durationMinutes = state.durationMinutes,
            location = GeoLocation(),
            attendeeIds = emptyList(),
        )

    _uiState.update { it.copy(isAdding = true) }
    viewModelScope.launch {
      try {
        val circleId =
            activeCircleId().getOrElse { error ->
              Log.e(TAG, "Reading the profile failed", error)
              fail(R.string.addAppointmentErrorAdd)
              return@launch
            }
        if (circleId == null) {
          fail(R.string.addAppointmentErrorNoCircle)
          return@launch
        }
        val circle =
            careCircleRepo.getCircle(circleId).getOrElse { error ->
              Log.e(TAG, "Loading the care circle failed", error)
              fail(R.string.addAppointmentErrorAdd)
              return@launch
            }
        appointmentRepo
            .addAppointment(circle, appointment)
            .onSuccess {
              _events.send(AddAppointmentEvent.Added)
              _uiState.update { it.copy(isAdding = false) }
            }
            .onFailure { error ->
              Log.e(TAG, "Adding the appointment failed", error)
              fail(errorMsgResOf(error))
            }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Adding the appointment failed", e)
        fail(R.string.addAppointmentErrorAdd)
      }
    }
  }

  /**
   * The id of the care circle the signed-in user is working in, or null when there is none.
   *
   * Fails when the profile can't be read: that is a failure, not a missing circle.
   */
  private suspend fun activeCircleId(): Result<String?> {
    val uid = authRepo.currentUser?.uid ?: return Result.success(null)
    val profile =
        profileRepo.getProfile(uid).getOrElse {
          return Result.failure(it)
        } ?: return Result.success(null)
    return Result.success(activeCircleRepo.activeCircleId(uid, profile.circleIds).first())
  }

  /**
   * The message to show for a failed add, one for each [AppointmentError] the repository can give.
   * Any other failure gets the generic message.
   */
  @StringRes
  private fun errorMsgResOf(error: Throwable): Int =
      when (error) {
        is AppointmentError.InvalidCircleId -> R.string.addAppointmentErrorInvalidCircle
        is AppointmentError.InvalidAppointmentId -> R.string.addAppointmentErrorInvalidId
        is AppointmentError.InvalidAppointment ->
            when (error.reason) {
              AppointmentValidationError.BLANK_TITLE -> R.string.addAppointmentErrorTitleEmpty
              AppointmentValidationError.MISSING_START -> R.string.addAppointmentErrorMissingStart
              AppointmentValidationError.INVALID_DURATION ->
                  R.string.addAppointmentErrorInvalidDuration
              AppointmentValidationError.INVALID_REMINDERS ->
                  R.string.addAppointmentErrorInvalidReminders
              AppointmentValidationError.INVALID_RECURRENCE ->
                  R.string.addAppointmentErrorInvalidRecurrence
            }
        is AppointmentError.NoPatient -> R.string.addAppointmentErrorNoPatient
        is AppointmentError.NotFound -> R.string.addAppointmentErrorNotFound
        is AppointmentError.NotAuthenticated -> R.string.addAppointmentErrorNotSignedIn
        is AppointmentError.PermissionDenied -> R.string.addAppointmentErrorPermissionDenied
        is AppointmentError.Unknown -> R.string.addAppointmentErrorAdd
        else -> R.string.addAppointmentErrorAdd
      }

  /** Stops the add and shows [errorMsgRes] as a message. */
  private fun fail(@StringRes errorMsgRes: Int) {
    _uiState.update { it.copy(isAdding = false, errorMsgRes = errorMsgRes) }
  }

  private companion object {
    const val TAG = "AddAppointmentViewModel"
  }
}
