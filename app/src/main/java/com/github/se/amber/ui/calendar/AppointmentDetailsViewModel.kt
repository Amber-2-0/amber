// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.ViewModel
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.isRepeating
import com.github.se.amber.model.appointment.zoneOrNull
import com.github.se.amber.model.calendar.endDateTime
import com.github.se.amber.model.calendar.startDateTime
import com.github.se.amber.model.calendar.toLocalDate
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.utils.UiText
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI state of the popup showing the information of one appointment.
 *
 * @property title the title of the appointment, shown as typed.
 * @property start when the appointment starts, in the phone's time zone. Null when the start isn't
 *   known: the popup then says there is no date and no time.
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
 * @property reminderMinutesBefore when the reminders come, in minutes before the start, the
 *   earliest first. It is empty when there is none.
 */
data class AppointmentDetailsUIState(
    val title: String = "",
    val start: LocalDateTime? = null,
    val end: LocalDateTime? = null,
    val repeatRhythm: UiText? = null,
    val repeatUntil: LocalDate? = null,
    val location: UiText? = null,
    val notes: UiText? = null,
    val reminderMinutesBefore: List<Int> = emptyList(),
)

/**
 * ViewModel of [AppointmentDetailsPopup]: it holds what the popup shows.
 *
 * It doesn't load anything: the appointment comes from the list it was picked in, which is already
 * kept up to date. [showAppointment] turns it into the state.
 *
 * @param initialState the state the popup shows before an appointment is given, for example in the
 *   previews and the tests. Defaults to an empty state.
 */
class AppointmentDetailsViewModel(
    initialState: AppointmentDetailsUIState = AppointmentDetailsUIState()
) : ViewModel() {

  private val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<AppointmentDetailsUIState> = _uiState.asStateFlow()

  /**
   * Makes the popup show [appointment], replacing what it showed before.
   *
   * @param appointment the appointment to show.
   * @param zone the time zone the date and the times are shown in. Defaults to the phone's.
   */
  fun showAppointment(
      appointment: Appointment,
      zone: ZoneId = ZoneId.systemDefault(),
  ) {
    _uiState.value = appointmentDetailsState(appointment, zone)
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
      // The earliest reminder is the one set the furthest before the start.
      reminderMinutesBefore = appointment.reminderMinutesBefore.distinct().sortedDescending(),
  )
}
