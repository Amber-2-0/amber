// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.model.appointment

import com.github.se.amber.model.appointment.TestAppointmentTimes.NEW_YORK
import com.github.se.amber.model.appointment.TestAppointmentTimes.ZURICH
import com.github.se.amber.model.appointment.TestAppointmentTimes.time
import com.github.se.amber.model.appointment.TestAppointmentTimes.zurichSeries
import com.github.se.amber.model.calendar.DayWindow
import com.github.se.amber.model.calendar.MAX_DURATION_MINUTES
import com.github.se.amber.model.calendar.dayWindow
import com.github.se.amber.model.calendar.occurrenceKey
import com.github.se.amber.model.calendar.startDateTime
import com.github.se.amber.model.location.GeoLocation
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests [occurrencesIn], for one-off and repeating appointments.
 *
 * It relies on `overlaps`, so the edges of the window (an appointment that ends right at its start,
 * or starts right at its end) are left to DayWindowTest. The dates are real ones in Zurich (see
 * [TestAppointmentTimes]), and each series counts in Zurich, unless a test says otherwise.
 */
class AppointmentOccurrencesTest {

  private val zone = ZURICH
  private val hour = 1.hours.inWholeMilliseconds

  /** @return a one-hour appointment that starts at [startAt] and repeats as [recurrence]. */
  private fun at(startAt: Long, recurrence: Recurrence? = null) =
      Appointment(id = "a1", title = "Physio", startAt = startAt, recurrence = recurrence)

  /** @return the window of [days] days from the given day, in Zurich. */
  private fun days(year: Int, month: Int, day: Int, days: Int) =
      dayWindow(LocalDate.of(year, month, day), days, zone)

  /** @return the clock times the occurrences of [appointment] in [window] start at. */
  private fun startsIn(appointment: Appointment, window: DayWindow): List<LocalDateTime> =
      appointment.occurrencesIn(window).map { it.startDateTime(zone) }

  /** @return the given clock times. */
  private fun clock(vararg times: Long): List<LocalDateTime> = times.map {
    at(it).startDateTime(zone)
  }

  // One-off appointments

  @Test
  fun anAppointmentInsideTheWindowIsGivenItself() {
    val window = DayWindow(startMillis = 100 * hour, endMillis = 124 * hour)
    val appointment = at(110 * hour)

    // The very same object: nothing is copied or changed for a one-off appointment.
    assertSame(appointment, appointment.occurrencesIn(window).single())
  }

  @Test
  fun anAppointmentOutsideTheWindowIsNotGiven() {
    val window = DayWindow(startMillis = 100 * hour, endMillis = 124 * hour)

    assertEquals(emptyList<Appointment>(), at(10 * hour).occurrencesIn(window))
    assertEquals(emptyList<Appointment>(), at(500 * hour).occurrencesIn(window))
  }

  // Each unit, every 1 and more

  @Test
  fun aDailySeriesGivesEachDay() {
    val daily = at(time(2026, 11, 2), zurichSeries(unit = RecurrenceUnit.DAY))

    assertEquals(
        clock(time(2026, 11, 2), time(2026, 11, 3), time(2026, 11, 4)),
        startsIn(daily, days(2026, 11, 2, 3)),
    )
  }

  @Test
  fun aSeriesEveryThreeDaysSkipsTheDaysBetween() {
    val series = at(time(2026, 11, 2), zurichSeries(unit = RecurrenceUnit.DAY, every = 3))

    assertEquals(
        clock(time(2026, 11, 2), time(2026, 11, 5), time(2026, 11, 8), time(2026, 11, 11)),
        startsIn(series, days(2026, 11, 2, 10)),
    )
  }

  @Test
  fun aWeeklySeriesGivesTheSameWeekday() {
    val weekly = at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK))

    assertEquals(
        clock(time(2026, 11, 3), time(2026, 11, 10), time(2026, 11, 17)),
        startsIn(weekly, days(2026, 11, 1, 21)),
    )
  }

  @Test
  fun aSeriesEveryOtherWeekSkipsAWeek() {
    val series = at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK, every = 2))

    assertEquals(
        clock(time(2026, 11, 3), time(2026, 11, 17)),
        startsIn(series, days(2026, 11, 1, 28)),
    )
  }

  @Test
  fun aSeriesEveryOtherWeekStillGivesItsWeeksMonthsLater() {
    val series = at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK, every = 2))

    // 3 November plus 18 and 20 weeks
    assertEquals(
        clock(time(2027, 3, 9), time(2027, 3, 23)),
        startsIn(series, days(2027, 3, 1, 28)),
    )
  }

  @Test
  fun aMonthlySeriesGivesTheSameDayOfTheMonth() {
    val monthly = at(time(2026, 1, 15), zurichSeries(unit = RecurrenceUnit.MONTH))

    assertEquals(
        clock(time(2026, 1, 15), time(2026, 2, 15), time(2026, 3, 15), time(2026, 4, 15)),
        startsIn(monthly, days(2026, 1, 1, 120)),
    )
  }

  @Test
  fun aSeriesEveryThreeMonthsGivesOneDayAQuarter() {
    val series = at(time(2026, 1, 15), zurichSeries(unit = RecurrenceUnit.MONTH, every = 3))

    assertEquals(
        clock(time(2026, 1, 15), time(2026, 4, 15), time(2026, 7, 15), time(2026, 10, 15)),
        startsIn(series, days(2026, 1, 1, 365)),
    )
  }

  // The calendar

  @Test
  fun aMonthlySeriesOnThe31stFallsOnTheLastDayOfShorterMonths() {
    val monthly = at(time(2026, 1, 31), zurichSeries(unit = RecurrenceUnit.MONTH))

    // Counted from the first start: 31 March again after 28 February, not 28 March.
    assertEquals(
        clock(time(2026, 1, 31), time(2026, 2, 28), time(2026, 3, 31), time(2026, 4, 30)),
        startsIn(monthly, days(2026, 1, 1, 150)),
    )
  }

  @Test
  fun aMonthlySeriesOnThe31stFallsOnThe29thOfFebruaryInALeapYear() {
    val monthly = at(time(2028, 1, 31), zurichSeries(unit = RecurrenceUnit.MONTH))

    assertEquals(clock(time(2028, 2, 29)), startsIn(monthly, days(2028, 2, 1, 29)))
  }

  @Test
  fun aWeeklySeriesKeepsItsClockTimeWhenTheClocksGoForward() {
    val weekly = at(time(2026, 3, 23), zurichSeries(unit = RecurrenceUnit.WEEK))

    val occurrences = weekly.occurrencesIn(days(2026, 3, 23, 14))

    assertEquals(
        clock(time(2026, 3, 23), time(2026, 3, 30)),
        occurrences.map { it.startDateTime(zone) },
    )
    // The week of the change is one hour short.
    assertEquals(7.days.inWholeMilliseconds - hour, occurrences[1].startAt - occurrences[0].startAt)
  }

  @Test
  fun aWeeklySeriesKeepsItsClockTimeWhenTheClocksGoBack() {
    val weekly = at(time(2026, 10, 19), zurichSeries(unit = RecurrenceUnit.WEEK))

    val occurrences = weekly.occurrencesIn(days(2026, 10, 19, 14))

    assertEquals(
        clock(time(2026, 10, 19), time(2026, 10, 26)),
        occurrences.map { it.startDateTime(zone) },
    )
    // The week of the change is one hour long.
    assertEquals(7.days.inWholeMilliseconds + hour, occurrences[1].startAt - occurrences[0].startAt)
  }

  // The end of the series, and cancelled occurrences

  @Test
  fun aSeriesStopsAtItsLastStart() {
    val weekly = zurichSeries(unit = RecurrenceUnit.WEEK)
    val window = days(2026, 11, 1, 35)

    // An occurrence that starts right at untilAt is kept.
    assertEquals(
        clock(time(2026, 11, 3), time(2026, 11, 10), time(2026, 11, 17)),
        startsIn(at(time(2026, 11, 3), weekly.copy(untilAt = time(2026, 11, 17))), window),
    )
    assertEquals(
        clock(time(2026, 11, 3), time(2026, 11, 10)),
        startsIn(at(time(2026, 11, 3), weekly.copy(untilAt = time(2026, 11, 16))), window),
    )
  }

  @Test
  fun aSeriesThatEndedBeforeTheWindowGivesNothing() {
    val series =
        at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK, untilAt = time(2026, 11, 3)))

    assertEquals(emptyList<LocalDateTime>(), startsIn(series, days(2026, 12, 1, 7)))
  }

  @Test
  fun aSeriesWithoutAnEndKeepsGoingYearsLater() {
    val daily = at(time(2020, 1, 1), zurichSeries(unit = RecurrenceUnit.DAY))

    assertEquals(
        clock(time(2030, 6, 10), time(2030, 6, 11)),
        startsIn(daily, days(2030, 6, 10, 2)),
    )
  }

  @Test
  fun aSeriesGivesNothingBeforeItsFirstStart() {
    val weekly = at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK))

    assertEquals(emptyList<LocalDateTime>(), startsIn(weekly, days(2026, 10, 1, 30)))
  }

  @Test
  fun aCancelledOccurrenceIsLeftOutAndTheOthersStay() {
    val weekly = zurichSeries(unit = RecurrenceUnit.WEEK)
    val window = days(2026, 11, 1, 21)

    assertEquals(
        clock(time(2026, 11, 3), time(2026, 11, 17)),
        startsIn(
            at(time(2026, 11, 3), weekly.copy(cancelledStarts = listOf(time(2026, 11, 10)))),
            window,
        ),
    )
    // A start that isn't one of an occurrence, as after the series moved, changes nothing.
    assertEquals(
        clock(time(2026, 11, 3), time(2026, 11, 10), time(2026, 11, 17)),
        startsIn(
            at(time(2026, 11, 3), weekly.copy(cancelledStarts = listOf(time(2026, 11, 10, 11)))),
            window,
        ),
    )
  }

  // The zone of the series

  @Test
  fun aPhoneInAnotherZoneGetsTheSameOccurrences() {
    // A weekly physio at 10:00 in Zurich, read in New York, where the clocks went forward on 8
    // March, three weeks before Zurich's. The 24 March session was cancelled from a Zurich phone.
    val series = at(time(2026, 3, 3), zurichSeries(cancelledStarts = listOf(time(2026, 3, 24))))
    val newYorkDays = dayWindow(LocalDate.of(2026, 3, 15), 14, NEW_YORK)

    // Still at 10:00 in Zurich, and the cancelled session stays cancelled.
    assertEquals(clock(time(2026, 3, 17)), startsIn(series, newYorkDays))
  }

  @Test
  fun aSeriesWithoutAZoneItCanReadCountsInUtc() {
    // Only a document written by hand can hold it. In UTC, the week of Zurich's change has no
    // missing hour, so the second occurrence is at 11:00 in Zurich.
    listOf(null, "Mars/Olympus").forEach { zoneId ->
      val series = at(time(2026, 3, 23), Recurrence(unit = RecurrenceUnit.WEEK, zoneId = zoneId))

      assertEquals(
          "$zoneId",
          clock(time(2026, 3, 23), time(2026, 3, 30, hour = 11)),
          startsIn(series, days(2026, 3, 23, 14)),
      )
    }
  }

  // Occurrences around the window, and their fields

  @Test
  fun anOccurrenceThatStartedBeforeTheWindowAndIsNotOverIsGiven() {
    val lateNight =
        Appointment(
            id = "a1",
            title = "Night shift",
            startAt = time(2026, 11, 1, hour = 23),
            durationMinutes = 120,
            recurrence = zurichSeries(unit = RecurrenceUnit.DAY),
        )

    // The 4 November one ends at 01:00 on the 5th. The 3 November one is over.
    assertEquals(
        clock(time(2026, 11, 4, hour = 23), time(2026, 11, 5, hour = 23)),
        startsIn(lateNight, days(2026, 11, 5, 1)),
    )
  }

  @Test
  fun aDayLongOccurrenceTwoStartsBeforeTheWindowIsGivenWhenTheClocksGoForward() {
    val daily =
        Appointment(
            id = "a1",
            title = "Night shift",
            startAt = time(2026, 3, 28, hour = 23, minute = 30),
            durationMinutes = MAX_DURATION_MINUTES,
            recurrence = zurichSeries(unit = RecurrenceUnit.DAY),
        )

    // 29 March is 23 hours long: the 28 March occurrence ends at 00:30 on the 30th.
    assertEquals(
        clock(
            time(2026, 3, 28, hour = 23, minute = 30),
            time(2026, 3, 29, hour = 23, minute = 30),
            time(2026, 3, 30, hour = 23, minute = 30),
        ),
        startsIn(daily, days(2026, 3, 30, 1)),
    )
  }

  @Test
  fun eachOccurrenceKeepsEveryFieldButItsStart() {
    val series =
        Appointment(
            id = "a1",
            title = "Physio",
            notes = "Bring a towel",
            startAt = time(2026, 11, 3),
            durationMinutes = 45,
            recurrence = zurichSeries(unit = RecurrenceUnit.WEEK, untilAt = time(2026, 12, 29)),
            location = GeoLocation(lat = 46.5, lng = 6.6, placeName = "Physio Lausanne"),
            attendeeIds = listOf("u1"),
            reminderMinutesBefore = listOf(60),
            patientId = "pat",
            lastEndAt = Long.MAX_VALUE,
            createdBy = "u1",
            createdAt = 1L,
            updatedBy = "u2",
            updatedAt = 2L,
        )

    val occurrences = series.occurrencesIn(days(2026, 11, 1, 21))

    assertEquals(3, occurrences.size)
    occurrences.forEach { assertEquals(series.copy(startAt = it.startAt), it) }
  }

  @Test
  fun eachOccurrenceOfASeriesHasItsOwnKey() {
    val weekly = at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK))

    val keys = weekly.occurrencesIn(days(2026, 11, 1, 21)).map { it.occurrenceKey() }

    // The same id, told apart by the start.
    assertEquals(
        listOf(time(2026, 11, 3), time(2026, 11, 10), time(2026, 11, 17)).map { "a1@$it" },
        keys,
    )
  }

  @Test
  fun aSeriesWithEveryBelowOneIsGivenOnce() {
    // Only a document written by hand can hold it: validationError refuses it.
    val window = days(2026, 11, 1, 21)
    listOf(0, -1).forEach { every ->
      val broken = at(time(2026, 11, 3), zurichSeries(unit = RecurrenceUnit.WEEK, every = every))

      assertSame(broken, broken.occurrencesIn(window).single())
    }
  }

  // isRepeating

  @Test
  fun onlyAnAppointmentWithAValidRecurrenceRepeats() {
    assertFalse(at(time(2026, 11, 3)).isRepeating())
    assertTrue(at(time(2026, 11, 3), Recurrence()).isRepeating())
    assertTrue(
        at(time(2026, 11, 3), Recurrence(unit = RecurrenceUnit.DAY, every = 3)).isRepeating()
    )
    // Given once by occurrencesIn, so it doesn't count as repeating either.
    assertFalse(at(time(2026, 11, 3), Recurrence(every = 0)).isRepeating())
  }
}
