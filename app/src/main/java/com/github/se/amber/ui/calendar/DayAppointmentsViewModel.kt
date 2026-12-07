// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.ViewModel
import com.github.se.amber.model.appointment.Appointment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * UI state of [DayAppointmentsPopup].
 *
 * @property appointments the appointments of the clicked day. Empty for now: they are not loaded
 *   yet.
 */
data class DayAppointmentsUIState(
    val appointments: List<Appointment> = emptyList(),
)

/**
 * ViewModel of [DayAppointmentsPopup].
 *
 * It only holds an empty state for now: it will load the appointments of the clicked day.
 */
class DayAppointmentsViewModel : ViewModel() {

  private val _uiState = MutableStateFlow(DayAppointmentsUIState())
  val uiState: StateFlow<DayAppointmentsUIState> = _uiState.asStateFlow()
}
