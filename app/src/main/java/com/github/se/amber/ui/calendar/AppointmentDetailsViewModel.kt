// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.ViewModel
import com.github.se.amber.R
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.model.calendar.endDateTime
import com.github.se.amber.model.calendar.startDateTime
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
 * @property start when the appointment starts, in the phone's time zone. Null when the start isn't
 *   known: the popup then says there is no date and no time.
 * @property end when the appointment ends, in the phone's time zone. An unknown duration counts as
 *   60 minutes, as in `CalendarEvent.endAt()`, so that the popup and the calendar status agree.
 *   Null only when [start] is null too; if it were null alone, the popup would show the start time
 *   alone.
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
  return AppointmentDetailsUIState(
      title = appointment.title,
      start = if (hasStart) appointment.startDateTime(zone) else null,
      end = if (hasStart) appointment.endDateTime(zone) else null,
      location = appointment.location?.placeName?.takeIf { it.isNotBlank() }?.let(UiText::Dynamic),
      notes = appointment.notes.takeIf { it.isNotBlank() }?.let(UiText::Dynamic),
      // The earliest reminder is the one set the furthest before the start.
      reminders =
          appointment.reminderMinutesBefore.distinct().sortedDescending().map(::reminderText),
  )
}

/**
 * The text of a reminder, in the largest unit that holds it exactly: days, then hours, then minutes
 * ("1 day before", "2 hours before", "90 minutes before").
 *
 * @param minutesBefore how long before the start the reminder comes, in minutes.
 * @return the text to show.
 */
internal fun reminderText(minutesBefore: Int = 0): UiText =
    when {
      minutesBefore > 0 && minutesBefore % MINUTES_PER_DAY == 0 ->
          UiText.Plural(R.plurals.appointmentDetailsReminderDays, minutesBefore / MINUTES_PER_DAY)
      minutesBefore > 0 && minutesBefore % MINUTES_PER_HOUR == 0 ->
          UiText.Plural(R.plurals.appointmentDetailsReminderHours, minutesBefore / MINUTES_PER_HOUR)
      else -> UiText.Plural(R.plurals.appointmentDetailsReminderMinutes, minutesBefore)
    }
