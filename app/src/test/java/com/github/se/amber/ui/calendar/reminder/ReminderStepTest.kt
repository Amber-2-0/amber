// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import com.github.se.amber.model.appointment.MAX_REMINDER_DAYS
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

  // 6 days: the last whole day before the 7 days cap.
  private val lastDay = (MAX_REMINDER_DAYS - 1) * MINUTES_PER_DAY

  // ---------- valueIn ----------

  @Test
  fun eachColumnShowsItsShareOfTheReminder() {
    assertEquals(1, DAYS.valueIn(mixed))
    assertEquals(2, HOURS.valueIn(mixed))
    assertEquals(30, MINUTES.valueIn(mixed))
    // 7 days shows only in the days.
    assertEquals(MAX_REMINDER_DAYS, DAYS.valueIn(MAX_REMINDER_MINUTES))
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
  fun theHoursAndMinutesStopBeforeTheNextUnit() {
    // 23 hours: one more would make a whole day.
    val lastHour = MINUTES_PER_DAY - MINUTES_PER_HOUR
    assertFalse(HOURS.canIncrease(lastHour))
    assertTrue(HOURS.canIncrease(lastHour - MINUTES_PER_HOUR))
    // 45 minutes: one more step would make a whole hour.
    val lastStep = MINUTES_PER_HOUR - REMINDER_MINUTE_STEP
    assertFalse(MINUTES.canIncrease(lastStep))
    assertTrue(MINUTES.canIncrease(lastStep - REMINDER_MINUTE_STEP))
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
  fun theDaysGoUpUntilExactlySevenDays() {
    // The days have no limit of their own below 7 days.
    assertTrue(DAYS.canIncrease(lastDay))
    assertEquals(MAX_REMINDER_DAYS - 1, DAYS.valueIn(lastDay))
    // 6 days and 3 hours: one more day would pass 7 days, so it stops at exactly 7.
    val lastDayAndThreeHours = lastDay + 3 * MINUTES_PER_HOUR
    assertTrue(DAYS.canIncrease(lastDayAndThreeHours))
    assertEquals(MAX_REMINDER_MINUTES, DAYS.increase(lastDayAndThreeHours))
  }

  // ---------- Resources ----------

  @Test
  fun noTwoColumnsShareAText() {
    listOf<(ReminderStep) -> Int>(
            { it.partRes },
            { it.labelRes },
            { it.moreRes },
            { it.lessRes },
        )
        .forEach { res ->
          assertEquals(ReminderStep.entries.size, ReminderStep.entries.map(res).distinct().size)
        }
  }
}
