// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils.picker

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests the limits of [DisplayScrollableDayPicker]: [dayFieldRange] and [withDayField]. */
class DayPickerRangeTest {

  private val minDate = LocalDate.of(2026, 12, 7)
  private val maxDate = LocalDate.of(2028, 3, 15)

  private fun range(field: DateField, date: LocalDate) =
      dayFieldRange(field, date, minDate, maxDate)

  // ---------- dayFieldRange ----------

  @Test
  fun theYearsGoFromTheFirstToTheLastAllowedYear() {
    assertEquals(2026..2028, range(DateField.YEAR, LocalDate.of(2027, 6, 1)))
  }

  @Test
  fun theMonthsStartAtTheFirstAllowedMonthInTheFirstYear() {
    assertEquals(12..12, range(DateField.MONTH, minDate))
  }

  @Test
  fun theMonthsStopAtTheLastAllowedMonthInTheLastYear() {
    assertEquals(1..3, range(DateField.MONTH, LocalDate.of(2028, 1, 10)))
  }

  @Test
  fun aYearInBetweenOffersEveryMonth() {
    assertEquals(1..12, range(DateField.MONTH, LocalDate.of(2027, 6, 1)))
  }

  @Test
  fun theDaysStartAtTheFirstAllowedDayInTheFirstMonth() {
    assertEquals(7..31, range(DateField.DAY, LocalDate.of(2026, 12, 20)))
  }

  @Test
  fun theDaysStopAtTheLastAllowedDayInTheLastMonth() {
    assertEquals(1..15, range(DateField.DAY, LocalDate.of(2028, 3, 2)))
  }

  @Test
  fun theDaysFollowTheLengthOfTheMonthAndLeapYears() {
    assertEquals(1..30, range(DateField.DAY, LocalDate.of(2027, 4, 1)))
    assertEquals(1..28, range(DateField.DAY, LocalDate.of(2027, 2, 1)))
    assertEquals(1..29, range(DateField.DAY, LocalDate.of(2028, 2, 1)))
  }

  @Test
  fun aSingleAllowedDayOffersOnlyThatDay() {
    val day = LocalDate.of(2027, 5, 9)
    for (field in DateField.entries) {
      val value = dayFieldValue(field, day)
      assertEquals(value..value, dayFieldRange(field, day, day, day))
    }
  }

  // ---------- withDayField ----------

  @Test
  fun eachFieldReplacesItsOwnPart() {
    val date = LocalDate.of(2027, 1, 10)
    assertEquals(
        LocalDate.of(2028, 1, 10),
        date.withDayField(DateField.YEAR, 2028, minDate, maxDate),
    )
    assertEquals(LocalDate.of(2027, 6, 10), date.withDayField(DateField.MONTH, 6, minDate, maxDate))
    assertEquals(LocalDate.of(2027, 1, 25), date.withDayField(DateField.DAY, 25, minDate, maxDate))
  }

  @Test
  fun aShorterMonthMovesTheDayToItsLastDay() {
    val date = LocalDate.of(2027, 3, 31)
    assertEquals(LocalDate.of(2027, 4, 30), date.withDayField(DateField.MONTH, 4, minDate, maxDate))
  }

  @Test
  fun theTwentyNinthOfFebruaryBecomesTheTwentyEighthInACommonYear() {
    val date = LocalDate.of(2028, 2, 29)
    assertEquals(
        LocalDate.of(2027, 2, 28),
        date.withDayField(DateField.YEAR, 2027, minDate, maxDate),
    )
  }

  @Test
  fun aDayBeforeTheFirstAllowedDayBecomesTheFirstAllowedDay() {
    val date = LocalDate.of(2027, 12, 1)
    assertEquals(minDate, date.withDayField(DateField.YEAR, 2026, minDate, maxDate))
  }

  @Test
  fun aDayAfterTheLastAllowedDayBecomesTheLastAllowedDay() {
    val date = LocalDate.of(2027, 11, 30)
    assertEquals(maxDate, date.withDayField(DateField.YEAR, 2028, minDate, maxDate))
  }
}
