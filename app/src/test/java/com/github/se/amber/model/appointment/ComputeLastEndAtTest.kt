// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.model.appointment

import com.github.se.amber.model.appointment.TestAppointmentTimes.NEW_YORK
import com.github.se.amber.model.appointment.TestAppointmentTimes.time
import com.github.se.amber.model.appointment.TestAppointmentTimes.zurichSeries
import kotlin.time.Duration.Companion.minutes
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests [computeLastEndAt]: the end of the last occurrence, which the repository stores in
 * [Appointment.lastEndAt]. The dates are real ones in Zurich (see [TestAppointmentTimes]), and each
 * series counts in Zurich, unless a test says otherwise.
 */
class ComputeLastEndAtTest {

  private val weekly = zurichSeries(unit = RecurrenceUnit.WEEK)
  private val monthly = zurichSeries(unit = RecurrenceUnit.MONTH)

  /** @return [minutes] in milliseconds. */
  private fun minutes(minutes: Int) = minutes.minutes.inWholeMilliseconds

  /** @return an appointment that starts at [startAt], lasts [durationMinutes] and repeats so. */
  private fun at(startAt: Long, recurrence: Recurrence? = null, durationMinutes: Int? = null) =
      Appointment(
          id = "a1",
          title = "Physio",
          startAt = startAt,
          durationMinutes = durationMinutes,
          recurrence = recurrence,
      )

  @Test
  fun aOneOffAppointmentEndsAtItsOwnEnd() {
    val start = time(2026, 11, 3)

    assertEquals(start + minutes(30), at(start, durationMinutes = 30).computeLastEndAt())
    // An unknown duration counts as 60 minutes.
    assertEquals(start + minutes(60), at(start).computeLastEndAt())
  }

  @Test
  fun aSeriesWithoutAnEndNeverEnds() {
    assertEquals(Long.MAX_VALUE, at(time(2026, 11, 3), weekly).computeLastEndAt())
  }

  @Test
  fun aSeriesEndsWithItsOccurrenceThatStartsAtItsLastStart() {
    val series = at(time(2026, 11, 3), weekly.copy(untilAt = time(2026, 11, 17)), 45)

    assertEquals(time(2026, 11, 17) + minutes(45), series.computeLastEndAt())
  }

  @Test
  fun aSeriesEndsWithItsLastOccurrenceBeforeItsLastStart() {
    // 20 November is a Friday: the last occurrence is on Tuesday the 17th.
    val series = at(time(2026, 11, 3), weekly.copy(untilAt = time(2026, 11, 20)))

    assertEquals(time(2026, 11, 17) + minutes(60), series.computeLastEndAt())
  }

  @Test
  fun aSeriesEveryOtherWeekEndsOnItsOwnWeek() {
    // untilAt is on the 24th, but the occurrences are on the 3rd and the 17th.
    val series = at(time(2026, 11, 3), weekly.copy(every = 2, untilAt = time(2026, 11, 24, 9)))

    assertEquals(time(2026, 11, 17) + minutes(60), series.computeLastEndAt())
  }

  @Test
  fun aSeriesThatEndsAtItsFirstStartHasOneOccurrence() {
    val start = time(2026, 11, 3)

    assertEquals(
        start + minutes(60),
        at(start, weekly.copy(untilAt = start)).computeLastEndAt(),
    )
  }

  @Test
  fun aMonthlySeriesOnThe31stEndsOnTheLastDayOfAShorterMonth() {
    // A whole month hasn't passed from 31 January to 28 February, yet 28 February is an
    // occurrence: it must not be missed.
    val series = at(time(2026, 1, 31), monthly.copy(untilAt = time(2026, 2, 28, 12)))

    assertEquals(time(2026, 2, 28) + minutes(60), series.computeLastEndAt())
  }

  @Test
  fun aSeriesKeepsItsClockTimeUpToItsLastOccurrence() {
    // The clocks go forward on 29 March: the last occurrence is still at 10:00.
    val series = at(time(2026, 3, 23), weekly.copy(untilAt = time(2026, 3, 30)))

    assertEquals(time(2026, 3, 30, 11), series.computeLastEndAt())
  }

  @Test
  fun aSeriesWithEveryBelowOneEndsAtItsFirstEnd() {
    // Only a document written by hand can hold it: validationError refuses it.
    val start = time(2026, 11, 3)

    assertEquals(
        start + minutes(60),
        at(start, weekly.copy(every = 0, untilAt = null)).computeLastEndAt(),
    )
  }

  @Test
  fun aSeriesCountsItsEndInItsOwnZone() {
    // Counted in New York, two weeks after 3 March at 10:00 in Zurich is 17 March at 09:00 in
    // Zurich, since New York's clocks went forward on 8 March. It starts before untilAt, so it is
    // the last one. Counted in Zurich, the last one would be on 10 March.
    val series =
        at(
            time(2026, 3, 3),
            weekly.copy(untilAt = time(2026, 3, 17, hour = 9), zoneId = NEW_YORK.id),
        )

    assertEquals(time(2026, 3, 17, hour = 10), series.computeLastEndAt())
  }
}
