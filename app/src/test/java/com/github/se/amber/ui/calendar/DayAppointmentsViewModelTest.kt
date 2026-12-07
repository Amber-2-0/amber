// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests [DayAppointmentsViewModel]: the state it starts with. */
class DayAppointmentsViewModelTest {

  @Test
  fun startsWithoutAppointments() {
    assertTrue(DayAppointmentsViewModel().uiState.value.appointments.isEmpty())
  }
}
