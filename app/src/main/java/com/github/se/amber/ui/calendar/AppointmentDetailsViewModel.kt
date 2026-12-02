// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.ViewModel
import com.github.se.amber.ui.utils.UiText
import java.time.LocalDateTime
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
 * For now it only holds [initialState]: nothing turns an appointment into a state yet. It doesn't
 * load anything either: the appointment will come from the list it was picked in, which is already
 * kept up to date.
 *
 * @param initialState the state the popup shows, for example in the previews and the tests.
 *   Defaults to an empty state.
 */
class AppointmentDetailsViewModel(
    initialState: AppointmentDetailsUIState = AppointmentDetailsUIState()
) : ViewModel() {

  private val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<AppointmentDetailsUIState> = _uiState.asStateFlow()
}
