// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.ViewModel
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.ui.utils.UiText
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI state of the popup showing the information of one appointment.
 *
 * @property title the title of the appointment, shown as typed.
 * @property start when the appointment starts, in the phone's time zone. Null until an appointment
 *   is shown.
 * @property end when the appointment ends, in the phone's time zone. Null until an appointment is
 *   shown.
 * @property location the name of the place, or null when there is none.
 * @property notes the note of the appointment, or null when there is none.
 * @property reminders one text per reminder, the earliest first. It is empty when there is none.
 */
data class AppointmentDetailsUIState(
    val title: String = "",
    val start: LocalDateTime? = null,
    val end: LocalDateTime? = null,
    val location: UiText? = null,
    val notes: UiText? = null,
    val reminders: List<UiText> = emptyList(),
)

/**
 * ViewModel of [AppointmentDetailsPopup]: it turns an appointment into what the popup shows.
 *
 * It doesn't load anything: the appointment comes from the list it was picked in, which is already
 * kept up to date.
 *
 * @param zone the time zone the date and the times are shown in. Defaults to the phone's.
 * @param initialState the state shown before an appointment is given, for example by the previews
 *   and the tests of the popup. Defaults to an empty state.
 */
class AppointmentDetailsViewModel(
    // Used by the logic of the next PR.
    @Suppress("unused") private val zone: ZoneId = ZoneId.systemDefault(),
    initialState: AppointmentDetailsUIState = AppointmentDetailsUIState(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<AppointmentDetailsUIState> = _uiState.asStateFlow()

  /**
   * Shows the information of [appointment]. It replaces the appointment shown before, if any.
   *
   * Only the signature for now: the logic comes in the next PR.
   *
   * @param appointment the appointment to show.
   */
  @Suppress("UNUSED_PARAMETER") fun showAppointment(appointment: Appointment = Appointment()) {}
}
