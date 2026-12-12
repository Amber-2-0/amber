// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.repeat

import androidx.annotation.PluralsRes
import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.utils.UiText

/** The fewest units the caregiver can put between two occurrences: one unit, as in every week. */
const val MIN_RECURRENCE_EVERY = 1

/**
 * The most units the caregiver can put between two occurrences of a repeating appointment. Two
 * digits are enough for any real rhythm, such as every 12 months, and still fit the stepper.
 */
const val MAX_RECURRENCE_EVERY = 99

/**
 * How many years after the first occurrence the last day of a series can be picked. A series that
 * should go on longer can simply have no end date.
 */
const val MAX_RECURRENCE_END_YEARS = 5L

/** How many years after the first occurrence a new series ends, until the caregiver changes it. */
const val DEFAULT_RECURRENCE_END_YEARS = 1L

/**
 * The name of [unit], to show on its chip, as plurals: read with the number of units between two
 * occurrences, it is singular for every single unit ("week") and plural otherwise ("weeks").
 *
 * @param unit the calendar unit of the series.
 * @return the plurals resource of the unit's name.
 */
@PluralsRes
internal fun recurrenceUnitLabelRes(unit: RecurrenceUnit): Int =
    when (unit) {
      RecurrenceUnit.DAY -> R.plurals.addAppointmentRepeatUnitDays
      RecurrenceUnit.WEEK -> R.plurals.addAppointmentRepeatUnitWeeks
      RecurrenceUnit.MONTH -> R.plurals.addAppointmentRepeatUnitMonths
    }

/**
 * How often a series repeats, as a phrase to put in a sentence: "every week" for every single unit,
 * "every 2 weeks" otherwise. It is a [UiText], so a ViewModel can hold it too.
 *
 * @param unit the calendar unit of the series.
 * @param every how many units lie between two occurrences.
 * @return the phrase, to resolve in the app language.
 */
internal fun recurrenceRhythm(unit: RecurrenceUnit, every: Int): UiText =
    UiText.Plural(
        when (unit) {
          RecurrenceUnit.DAY -> R.plurals.addAppointmentRepeatRhythmDays
          RecurrenceUnit.WEEK -> R.plurals.addAppointmentRepeatRhythmWeeks
          RecurrenceUnit.MONTH -> R.plurals.addAppointmentRepeatRhythmMonths
        },
        every,
    )
