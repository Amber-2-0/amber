// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import com.github.se.amber.model.appointment.Appointment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests [DayAppointmentsViewModel]: the state it starts with. Also tests [dayAppointmentItem].
 *
 * The loading is implemented, and tested, in the PR of the ViewModel.
 */
class DayAppointmentsViewModelTest {

  @Test
  fun startsWithoutAppointments() {
    assertTrue(DayAppointmentsViewModel().uiState.value.appointments.isEmpty())
  }

  @Test
  fun startsWithTheGivenState() {
    val state = DayAppointmentsUIState(isLoading = false)
    assertEquals(state, DayAppointmentsViewModel(state).uiState.value)
  }

  // The loading isn't implemented yet: calling it, with its default parameters, changes nothing.
  @Test
  fun loadingWithTheDefaultParametersKeepsTheState() {
    val state = DayAppointmentsUIState(isLoading = false)
    val viewModel = DayAppointmentsViewModel(state)
    viewModel.loadAppointments()
    assertEquals(state, viewModel.uiState.value)
  }

  @Test
  fun itemWithoutParametersHoldsAnEmptyAppointment() {
    assertEquals(Appointment(), dayAppointmentItem().appointment)
  }
}
