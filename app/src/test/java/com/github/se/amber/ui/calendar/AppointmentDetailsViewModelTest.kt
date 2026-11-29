// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import com.github.se.amber.ui.utils.UiText
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests [AppointmentDetailsViewModel]: the state it starts from. How an appointment is turned into
 * a state comes with the logic of [AppointmentDetailsViewModel.showAppointment].
 */
class AppointmentDetailsViewModelTest {

  private val start = LocalDateTime.of(2026, 11, 30, 10, 0)

  private val filledState =
      AppointmentDetailsUIState(
          title = "Dentist",
          start = start,
          end = start.plusMinutes(45),
          location = UiText.Dynamic("Rue du Lac 3"),
      )

  @Test
  fun startsFromAnEmptyStateByDefault() {
    assertEquals(AppointmentDetailsUIState(), AppointmentDetailsViewModel().uiState.value)
  }

  @Test
  fun startsFromTheGivenInitialState() {
    assertEquals(
        filledState,
        AppointmentDetailsViewModel(initialState = filledState).uiState.value,
    )
  }

  // Only the signature of showAppointment is in this PR: it doesn't change the state yet.
  @Test
  fun showingTheDefaultAppointmentKeepsTheState() {
    val viewModel = AppointmentDetailsViewModel(initialState = filledState)
    viewModel.showAppointment()
    assertEquals(filledState, viewModel.uiState.value)
  }
}
