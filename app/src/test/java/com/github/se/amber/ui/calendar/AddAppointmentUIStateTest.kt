// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import com.github.se.amber.model.appointment.DEFAULT_REMINDER_MINUTES
import com.github.se.amber.model.appointment.MAX_REMINDERS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests the part of the add appointment state that holds logic: [AppointmentRemindersUIState]. */
class AddAppointmentUIStateTest {

  // ---------- Reminders ----------

  @Test
  fun aNewAppointmentStartsWithTheDefaultReminderAndNoPopup() {
    val reminders = AppointmentRemindersUIState()
    assertEquals(DEFAULT_REMINDER_MINUTES, reminders.minutesBefore)
    assertNull(reminders.draftMinutes)
  }

  @Test
  fun oneMoreReminderCanBeAddedUntilTheMax() {
    assertTrue(AppointmentRemindersUIState(minutesBefore = List(MAX_REMINDERS - 1) { it }).canAdd)
    assertFalse(AppointmentRemindersUIState(minutesBefore = List(MAX_REMINDERS) { it }).canAdd)
  }

  @Test
  fun theDraftIsAlreadyAddedOnlyWhenItIsInTheList() {
    assertTrue(AppointmentRemindersUIState(listOf(60, 15), draftMinutes = 15).isDraftAlreadyAdded)
    assertFalse(AppointmentRemindersUIState(listOf(60), draftMinutes = 15).isDraftAlreadyAdded)
    assertFalse(AppointmentRemindersUIState(listOf(60), draftMinutes = null).isDraftAlreadyAdded)
  }
}
