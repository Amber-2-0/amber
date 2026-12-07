// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.calendar.endDateTime
import com.github.se.amber.model.calendar.startDateTime
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
 * @property isLoading true until the first list or error arrives. The popup then shows nothing, so
 *   that a day still loading isn't read as a day without appointments.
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
 * Only its state and its functions are written for now, so that the popup can use them: the loading
 * itself is implemented in the PR of the ViewModel.
 *
 * @param initialState the state shown before [loadAppointments] is called, for example in the
 *   previews. Defaults to a state that is loading.
 */
class DayAppointmentsViewModel(
    initialState: DayAppointmentsUIState = DayAppointmentsUIState(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<DayAppointmentsUIState> = _uiState.asStateFlow()

  /**
   * Watches the appointments of [date], and keeps [DayAppointmentsUIState.appointments] up to date
   * when one of them changes. It replaces the previous watch and forgets its list and error, so
   * calling it again also retries after a failure.
   *
   * @param date the day whose appointments are listed.
   * @param isPatient whether the user viewing the appointments is a patient.
   */
  fun loadAppointments(date: LocalDate = LocalDate.now(), isPatient: Boolean = true) {
    // Implemented in the PR of the ViewModel.
  }

  /**
   * Stops watching the appointments, when the popup is closed. The list and the error are
   * forgotten, so that the popup of another day doesn't show them while its own appointments load.
   */
  fun stopLoading() {
    // Implemented in the PR of the ViewModel.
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
