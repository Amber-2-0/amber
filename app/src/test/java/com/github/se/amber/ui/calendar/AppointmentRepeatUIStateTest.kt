// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.toEpochMillis
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests how the add appointment screen holds a series: [AppointmentRepeatUIState]. */
class AppointmentRepeatUIStateTest {

  private val zone = ZoneId.of("Europe/Zurich")
  private val tokyo = ZoneId.of("Asia/Tokyo")
  private val start = LocalDate.of(2026, 12, 7)

  // ---------- Repeat: endsBefore ----------

  @Test
  fun aSeriesEndingBeforeItsFirstDayEndsBefore() {
    val repeat = AppointmentRepeatUIState(isRecurrent = true, untilDate = start.minusDays(1))
    assertTrue(repeat.endsBefore(start))
  }

  @Test
  fun aSeriesEndingOnItsFirstDayOrWithNoEndDoesNotEndBefore() {
    assertFalse(AppointmentRepeatUIState(isRecurrent = true, untilDate = start).endsBefore(start))
    assertFalse(AppointmentRepeatUIState(isRecurrent = true).endsBefore(start))
  }

  @Test
  fun aOneOffNeverEndsBeforeEvenWithAnOldEndDateKept() {
    val repeat = AppointmentRepeatUIState(isRecurrent = false, untilDate = start.minusDays(1))
    assertFalse(repeat.endsBefore(start))
  }

  // ---------- Repeat: toRecurrence ----------

  @Test
  fun aOneOffHasNoRecurrence() {
    assertNull(AppointmentRepeatUIState(isRecurrent = false).toRecurrence(zone))
  }

  @Test
  fun aNewSeriesHasTheChosenRhythmAndNoZone() {
    val recurrence =
        AppointmentRepeatUIState(isRecurrent = true, unit = RecurrenceUnit.MONTH, every = 3)
            .toRecurrence(zone)
    assertEquals(Recurrence(unit = RecurrenceUnit.MONTH, every = 3, untilAt = null), recurrence)
  }

  @Test
  fun theEndDateLastsUntilTheLastMillisecondOfThatDayInTheZone() {
    val untilAt =
        AppointmentRepeatUIState(isRecurrent = true, untilDate = start).toRecurrence(zone)?.untilAt
    assertEquals(start.plusDays(1).atStartOfDay().toEpochMillis(zone) - 1, untilAt)
  }

  @Test
  fun theSameEndDateEndsAtADifferentInstantInAnotherZone() {
    val repeat = AppointmentRepeatUIState(isRecurrent = true, untilDate = start)
    val inTokyo = repeat.toRecurrence(tokyo)?.untilAt
    assertEquals(start.plusDays(1).atStartOfDay().toEpochMillis(tokyo) - 1, inTokyo)
    // Tokyo is 8 hours ahead of Zurich in December, so its day ends 8 hours earlier.
    assertEquals(8 * 60 * 60 * 1000L, repeat.toRecurrence(zone)!!.untilAt!! - inTokyo!!)
  }

  @Test
  fun aChoiceKeptWhileTheRepeatIsOffIsSavedOnceItIsBackOn() {
    val repeat = AppointmentRepeatUIState(isRecurrent = false, unit = RecurrenceUnit.DAY, every = 5)
    assertNull(repeat.toRecurrence(zone))
    assertEquals(
        Recurrence(unit = RecurrenceUnit.DAY, every = 5),
        repeat.copy(isRecurrent = true).toRecurrence(zone),
    )
  }
}
