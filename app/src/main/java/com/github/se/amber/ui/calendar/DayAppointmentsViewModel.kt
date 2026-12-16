// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentWindow
import com.github.se.amber.data.appointment.UserAppointmentsObserver
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.calendar.endDateTime
import com.github.se.amber.model.calendar.startDateTime
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * One appointment of the list of [DayAppointmentsPopup].
 *
 * @property appointment the appointment, given back when it is clicked.
 * @property start when it starts, in the time zone of the ViewModel.
 * @property end when it ends, in the time zone of the ViewModel. An unknown duration counts as 60
 *   minutes, as in `CalendarEvent.endAt()`.
 */
data class DayAppointmentItem(
    val appointment: Appointment = Appointment(),
    val start: LocalDateTime = LocalDateTime.now(),
    val end: LocalDateTime = start,
)

/**
 * UI state of [DayAppointmentsPopup].
 *
 * @property appointments the appointments happening, at least in part, on the day of the popup,
 *   sorted by start.
 * @property isLoading true until the first list or error arrives. The popup then shows a spinner,
 *   so that a day still loading isn't read as a day without appointments.
 * @property errorMsgRes the loading error to display, as a string resource, if any.
 */
data class DayAppointmentsUIState(
    val appointments: List<DayAppointmentItem> = emptyList(),
    val isLoading: Boolean = true,
    @param:StringRes val errorMsgRes: Int? = null,
)

/**
 * ViewModel of [DayAppointmentsPopup]: it watches the appointments of one day.
 *
 * The day comes from the caller of [loadAppointments]. Its appointments are fetched by the
 * repository, which counts the day in the phone's time zone.
 *
 * @param appointmentsObserver watches the appointments of the signed-in user.
 * @param clock gives today, the default day of [loadAppointments], and the time zone the displayed
 *   start and end of the appointments are counted in. Its zone doesn't change which day the
 *   repository loads. Defaults to the phone's.
 * @param initialState the state shown before [loadAppointments] is called, for example in the
 *   previews. Defaults to a state that is loading.
 */
class DayAppointmentsViewModel(
    private val appointmentsObserver: UserAppointmentsObserver = UserAppointmentsObserver(),
    private val clock: Clock = Clock.systemDefaultZone(),
    initialState: DayAppointmentsUIState = DayAppointmentsUIState(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<DayAppointmentsUIState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /**
   * Watches the appointments of [date], and keeps [DayAppointmentsUIState.appointments] up to date
   * when one of them changes. It replaces the previous watch and forgets its list and error, so
   * calling it again also retries after a failure.
   *
   * @param date the day whose appointments are listed. Defaults to today, in the zone of the clock.
   * @param isPatient whether the user viewing the appointments is a patient.
   */
  fun loadAppointments(date: LocalDate = LocalDate.now(clock), isPatient: Boolean = true) {
    stopLoading()
    loadJob = viewModelScope.launch {
      appointmentsObserver
          .observeUserAppointments(isPatient, flowOf(AppointmentWindow(date)))
          .collect { result -> result.onSuccess(::showAppointments).onFailure(::showLoadError) }
    }
  }

  /**
   * Stops watching the appointments, when the popup is closed. The list and the error are
   * forgotten, so that the popup of another day doesn't show them while its own appointments load.
   */
  fun stopLoading() {
    loadJob?.cancel()
    loadJob = null
    _uiState.value = DayAppointmentsUIState()
  }

  /**
   * Lists the [appointments]. A previous loading error is removed.
   *
   * [appointments] intentionally has no default value: an empty list would hide the real list.
   */
  private fun showAppointments(appointments: List<Appointment>) {
    _uiState.value =
        DayAppointmentsUIState(
            appointments = appointments.map { dayAppointmentItem(it, clock.zone) },
            isLoading = false,
        )
  }

  /**
   * Shows the loading error. The appointments listed before may be outdated, so they are removed,
   * as on the calendar.
   *
   * [error] intentionally has no default value: a made-up one would hide the real cause of the
   * failure in the logs.
   */
  private fun showLoadError(error: Throwable) {
    Log.e(TAG, "Loading the appointments of the day failed", error)
    _uiState.update {
      it.copy(
          appointments = emptyList(),
          isLoading = false,
          errorMsgRes = R.string.calendarErrorLoadAppointments,
      )
    }
  }

  private companion object {
    const val TAG = "DayAppointmentsViewModel"
  }
}

/**
 * The item of the list for [appointment], with its start and end in [zone].
 *
 * @param appointment the appointment to list.
 * @param zone the time zone the times are counted in. Defaults to the phone's.
 * @return the item to show.
 */
internal fun dayAppointmentItem(
    appointment: Appointment = Appointment(),
    zone: ZoneId = ZoneId.systemDefault(),
): DayAppointmentItem =
    DayAppointmentItem(
        appointment = appointment,
        start = appointment.startDateTime(zone),
        end = appointment.endDateTime(zone),
    )
