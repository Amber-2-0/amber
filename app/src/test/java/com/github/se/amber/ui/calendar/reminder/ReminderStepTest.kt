// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import com.github.se.amber.R
import com.github.se.amber.model.appointment.MAX_REMINDER_MINUTES
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.ui.calendar.reminder.ReminderStep.DAYS
import com.github.se.amber.ui.calendar.reminder.ReminderStep.HOURS
import com.github.se.amber.ui.calendar.reminder.ReminderStep.MINUTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests [ReminderStep]: the share of a reminder each column shows, when its buttons work, and how a
 * click changes the reminder without leaving 0 to 7 days.
 */
class ReminderStepTest {

  // 1 day, 2 hours and 30 minutes.
  private val mixed = MINUTES_PER_DAY + 2 * MINUTES_PER_HOUR + 30

  // ---------- valueIn ----------

  @Test
  fun eachColumnShowsItsShareOfTheReminder() {
    assertEquals(1, DAYS.valueIn(mixed))
    assertEquals(2, HOURS.valueIn(mixed))
    assertEquals(30, MINUTES.valueIn(mixed))
  }

  @Test
  fun sevenDaysShowsOnlyInTheDays() {
    assertEquals(7, DAYS.valueIn(MAX_REMINDER_MINUTES))
    assertEquals(0, HOURS.valueIn(MAX_REMINDER_MINUTES))
    assertEquals(0, MINUTES.valueIn(MAX_REMINDER_MINUTES))
  }

  @Test
  fun aClickChangesTheReminderByOneStep() {
    assertEquals(mixed + MINUTES_PER_DAY, DAYS.increase(mixed))
    assertEquals(mixed + MINUTES_PER_HOUR, HOURS.increase(mixed))
    assertEquals(mixed + REMINDER_MINUTE_STEP, MINUTES.increase(mixed))
    assertEquals(mixed - MINUTES_PER_DAY, DAYS.decrease(mixed))
    assertEquals(mixed - MINUTES_PER_HOUR, HOURS.decrease(mixed))
    assertEquals(mixed - REMINDER_MINUTE_STEP, MINUTES.decrease(mixed))
  }

  // ---------- Limits of a column ----------

  @Test
  fun theHoursStopAt23() {
    val at23Hours = 23 * MINUTES_PER_HOUR
    assertFalse(HOURS.canIncrease(at23Hours))
    assertTrue(HOURS.canIncrease(22 * MINUTES_PER_HOUR))
  }

  @Test
  fun theMinutesStopAt45() {
    assertFalse(MINUTES.canIncrease(45))
    assertTrue(MINUTES.canIncrease(30))
  }

  @Test
  fun aColumnAt0CannotGoDown() {
    assertFalse(DAYS.canDecrease(2 * MINUTES_PER_HOUR))
    assertFalse(HOURS.canDecrease(MINUTES_PER_DAY))
    assertFalse(MINUTES.canDecrease(MINUTES_PER_HOUR))
    assertTrue(DAYS.canDecrease(mixed))
    assertTrue(HOURS.canDecrease(mixed))
    assertTrue(MINUTES.canDecrease(mixed))
  }

  @Test
  fun minutesBelowOneStepGoDownTo0WithoutTouchingTheHours() {
    // 1 hour and 10 minutes: one step down removes the 10 minutes only.
    assertEquals(MINUTES_PER_HOUR, MINUTES.decrease(MINUTES_PER_HOUR + 10))
  }

  // ---------- The 7 days cap ----------

  @Test
  fun nothingCanGoUpAtSevenDays() {
    ReminderStep.entries.forEach { assertFalse(it.canIncrease(MAX_REMINDER_MINUTES)) }
  }

  @Test
  fun theLastDayLandsOnExactlySevenDays() {
    val sixDaysThreeHours = 6 * MINUTES_PER_DAY + 3 * MINUTES_PER_HOUR
    assertTrue(DAYS.canIncrease(sixDaysThreeHours))
    assertEquals(MAX_REMINDER_MINUTES, DAYS.increase(sixDaysThreeHours))
  }

  @Test
  fun theDaysHaveNoLimitOfTheirOwnBelowSevenDays() {
    assertTrue(DAYS.canIncrease(6 * MINUTES_PER_DAY))
    assertEquals(6, DAYS.valueIn(6 * MINUTES_PER_DAY))
  }

  // ---------- Resources ----------

  @Test
  fun eachColumnHasItsOwnStepAndTexts() {
    assertEquals(listOf(1, 1, REMINDER_MINUTE_STEP), ReminderStep.entries.map { it.stepUnits })
    assertEquals(
        listOf(MINUTES_PER_DAY, MINUTES_PER_HOUR, 1),
        ReminderStep.entries.map { it.unitMinutes },
    )
    // No two columns share a text.
    listOf<(ReminderStep) -> Int>(
            { it.partRes },
            { it.labelRes },
            { it.moreRes },
            { it.lessRes },
        )
        .forEach { res -> assertEquals(3, ReminderStep.entries.map(res).distinct().size) }
  }

  @Test
  fun theDaysColumnHasItsOwnLabel() {
    // Not the one of the repeat section, so the reminders don't depend on its texts.
    assertEquals(R.plurals.addAppointmentReminderUnitDays, ReminderStep.DAYS.labelRes)
  }

  @Test
  fun thePopupStartsOneDayBefore() {
    assertEquals(MINUTES_PER_DAY, DEFAULT_REMINDER_DRAFT_MINUTES)
  }
}
