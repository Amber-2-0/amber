// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.model.appointment

import com.github.se.amber.model.calendar.toEpochMillis
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Times shared by the recurrence tests: real ones in Zurich, where the clocks change on 29 March
 * and 25 October 2026. 3 November 2026 is a Tuesday.
 */
object TestAppointmentTimes {

  /** The zone of the series in these tests. */
  val ZURICH: ZoneId = ZoneId.of("Europe/Zurich")

  /**
   * A zone whose clocks change on other days: on 8 March and 1 November 2026, three weeks and one
   * week before and after Zurich's.
   */
  val NEW_YORK: ZoneId = ZoneId.of("America/New_York")

  /** @return the given clock time in Zurich, in epoch milliseconds. */
  fun time(year: Int, month: Int, day: Int, hour: Int = 10, minute: Int = 0): Long =
      LocalDateTime.of(year, month, day, hour, minute).toEpochMillis(ZURICH)

  /** @return a series that counts in Zurich, which every unit test of a series uses. */
  fun zurichSeries(
      unit: RecurrenceUnit = RecurrenceUnit.WEEK,
      every: Int = 1,
      untilAt: Long? = null,
      cancelledStarts: List<Long> = emptyList(),
  ): Recurrence = Recurrence(unit, every, untilAt, cancelledStarts, ZURICH.id)
}
