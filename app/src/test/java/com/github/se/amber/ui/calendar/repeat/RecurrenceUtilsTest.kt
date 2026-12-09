// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.repeat

import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.utils.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

/** Tests [recurrenceUnitLabelRes] and [recurrenceRhythm]: the texts picked for each unit. */
class RecurrenceUtilsTest {

  @Test
  fun eachUnitHasItsChipLabel() {
    assertEquals(R.plurals.addAppointmentRepeatUnitDays, recurrenceUnitLabelRes(RecurrenceUnit.DAY))
    assertEquals(
        R.plurals.addAppointmentRepeatUnitWeeks,
        recurrenceUnitLabelRes(RecurrenceUnit.WEEK),
    )
    assertEquals(
        R.plurals.addAppointmentRepeatUnitMonths,
        recurrenceUnitLabelRes(RecurrenceUnit.MONTH),
    )
  }

  @Test
  fun theChipLabelIsTheOneOfWeeksByDefault() {
    assertEquals(recurrenceUnitLabelRes(RecurrenceUnit.WEEK), recurrenceUnitLabelRes())
  }

  @Test
  fun eachUnitHasItsRhythmReadWithTheNumberOfUnits() {
    assertEquals(
        UiText.Plural(R.plurals.addAppointmentRepeatRhythmDays, 3),
        recurrenceRhythm(RecurrenceUnit.DAY, 3),
    )
    assertEquals(
        UiText.Plural(R.plurals.addAppointmentRepeatRhythmWeeks, 2),
        recurrenceRhythm(RecurrenceUnit.WEEK, 2),
    )
    assertEquals(
        UiText.Plural(R.plurals.addAppointmentRepeatRhythmMonths, 12),
        recurrenceRhythm(RecurrenceUnit.MONTH, 12),
    )
  }

  @Test
  fun theRhythmIsEveryWeekByDefault() {
    assertEquals(UiText.Plural(R.plurals.addAppointmentRepeatRhythmWeeks, 1), recurrenceRhythm())
  }
}
