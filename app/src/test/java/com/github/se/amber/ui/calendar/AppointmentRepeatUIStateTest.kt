// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.toEpochMillis
import com.github.se.amber.ui.calendar.repeat.MAX_RECURRENCE_EVERY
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
  fun anEditedSeriesKeepsItsZoneAndItsCancelledOccurrences() {
    val existing =
        Recurrence(
            unit = RecurrenceUnit.WEEK,
            every = 1,
            cancelledStarts = listOf(1L, 2L),
            zoneId = "Europe/Zurich",
        )
    val recurrence =
        AppointmentRepeatUIState(isRecurrent = true, unit = RecurrenceUnit.DAY, every = 2)
            .toRecurrence(zone, existing)
    assertEquals(
        existing.copy(unit = RecurrenceUnit.DAY, every = 2, untilAt = null),
        recurrence,
    )
  }

  // ---------- Repeat: of ----------

  @Test
  fun noRecurrenceShowsAOneOff() {
    assertEquals(AppointmentRepeatUIState(), AppointmentRepeatUIState.of(null, zone))
  }

  @Test
  fun aRecurrenceShowsItsRhythmAndItsEndDayInTheZone() {
    val untilAt = start.plusDays(1).atStartOfDay().toEpochMillis(zone) - 1
    val state =
        AppointmentRepeatUIState.of(
            Recurrence(unit = RecurrenceUnit.DAY, every = 4, untilAt = untilAt),
            zone,
        )
    assertEquals(
        AppointmentRepeatUIState(
            isRecurrent = true,
            unit = RecurrenceUnit.DAY,
            every = 4,
            untilDate = start,
        ),
        state,
    )
  }

  @Test
  fun aRhythmLargerThanTheStepperIsShownAtItsMax() {
    val state = AppointmentRepeatUIState.of(Recurrence(every = MAX_RECURRENCE_EVERY + 50), zone)
    assertEquals(MAX_RECURRENCE_EVERY, state.every)
  }

  @Test
  fun readingThenSavingASeriesGivesItBack() {
    val untilAt = start.plusDays(1).atStartOfDay().toEpochMillis(zone) - 1
    val stored =
        Recurrence(
            unit = RecurrenceUnit.MONTH,
            every = 2,
            untilAt = untilAt,
            cancelledStarts = listOf(5L),
            zoneId = "Europe/Zurich",
        )
    assertEquals(stored, AppointmentRepeatUIState.of(stored, zone).toRecurrence(zone, stored))
  }

  /** A series the screen can only show rounded: a rhythm above the stepper, an end at noon. */
  private val roundedSeries =
      Recurrence(
          unit = RecurrenceUnit.DAY,
          every = MAX_RECURRENCE_EVERY + 21,
          untilAt = start.atTime(12, 0).toEpochMillis(zone),
          zoneId = "Europe/Zurich",
      )

  @Test
  fun anUnchangedSeriesKeepsItsStoredRhythmAndEnd() {
    val shown = AppointmentRepeatUIState.of(roundedSeries, zone)
    assertEquals(roundedSeries, shown.toRecurrence(zone, roundedSeries))
  }

  @Test
  fun aChangedRhythmIsSavedAndTheEndIsKept() {
    val shown = AppointmentRepeatUIState.of(roundedSeries, zone)
    assertEquals(
        roundedSeries.copy(every = 3),
        shown.copy(every = 3).toRecurrence(zone, roundedSeries),
    )
  }

  @Test
  fun aChangedEndDateLastsUntilTheEndOfThatDayAndTheRhythmIsKept() {
    val shown = AppointmentRepeatUIState.of(roundedSeries, zone)
    val newEnd = start.plusDays(5)
    assertEquals(
        roundedSeries.copy(untilAt = newEnd.plusDays(1).atStartOfDay().toEpochMillis(zone) - 1),
        shown.copy(untilDate = newEnd).toRecurrence(zone, roundedSeries),
    )
  }

  @Test
  fun aRemovedEndDateGivesASeriesWithNoEnd() {
    val shown = AppointmentRepeatUIState.of(roundedSeries, zone)
    assertEquals(
        roundedSeries.copy(untilAt = null),
        shown.copy(untilDate = null).toRecurrence(zone, roundedSeries),
    )
  }
}
