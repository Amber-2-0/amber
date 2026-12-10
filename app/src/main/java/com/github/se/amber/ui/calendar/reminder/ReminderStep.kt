// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import androidx.annotation.PluralsRes
import com.github.se.amber.R
import com.github.se.amber.model.appointment.MAX_REMINDER_MINUTES
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR

/** The reminder the "Add a reminder" popup starts with: 1 day before the start, in minutes. */
const val DEFAULT_REMINDER_DRAFT_MINUTES = MINUTES_PER_DAY

/** How many minutes the minutes column of the "Add a reminder" popup adds or removes. */
const val REMINDER_MINUTE_STEP = 15

/**
 * One column of the "Add a reminder" popup: the days, the hours or the minutes.
 *
 * The popup holds a reminder as one number: the minutes before the start. Each column shows its
 * share of that number and changes it. For a reminder 1 day, 2 hours and 30 minutes before the
 * start (1590 minutes), the days column shows 1, the hours column 2 and the minutes column 30.
 *
 * Each column stays within its own range: the hours go from 0 to 23 and the minutes from 0 to 45,
 * so a click never changes another column. The whole reminder stays between 0 and
 * [MAX_REMINDER_MINUTES], 7 days. To keep that true, the last click on the days lands on exactly 7
 * days, which puts the hours and the minutes back to 0.
 *
 * @property unitMinutes the minutes in one unit of the column: 1440 for a day, 60 for an hour.
 * @property stepUnits how many units a click adds or removes: 1 day, 1 hour or 15 minutes.
 * @property limitMinutes the column's share always stays below it: under 1 day for the hours, under
 *   1 hour for the minutes. The days have no limit of their own, only the 7 days of a reminder.
 * @property partRes the column's share in a sentence, such as "2 hours" (plurals).
 * @property labelRes the name shown under the column, such as "hours" (plurals, read with the value
 *   of the column).
 * @property moreRes the description of the plus button, such as "1 more hour" (plurals).
 * @property lessRes the description of the minus button, such as "1 hour less" (plurals).
 */
enum class ReminderStep(
    val unitMinutes: Int,
    val stepUnits: Int,
    private val limitMinutes: Int,
    @param:PluralsRes val partRes: Int,
    @param:PluralsRes val labelRes: Int,
    @param:PluralsRes val moreRes: Int,
    @param:PluralsRes val lessRes: Int,
) {
  DAYS(
      unitMinutes = MINUTES_PER_DAY,
      stepUnits = 1,
      limitMinutes = Int.MAX_VALUE,
      partRes = R.plurals.addAppointmentReminderDays,
      labelRes = R.plurals.addAppointmentReminderUnitDays,
      moreRes = R.plurals.addAppointmentReminderMoreDays,
      lessRes = R.plurals.addAppointmentReminderLessDays,
  ),
  HOURS(
      unitMinutes = MINUTES_PER_HOUR,
      stepUnits = 1,
      limitMinutes = MINUTES_PER_DAY,
      partRes = R.plurals.addAppointmentReminderHours,
      labelRes = R.plurals.addAppointmentReminderUnitHours,
      moreRes = R.plurals.addAppointmentReminderMoreHours,
      lessRes = R.plurals.addAppointmentReminderLessHours,
  ),
  MINUTES(
      unitMinutes = 1,
      stepUnits = REMINDER_MINUTE_STEP,
      limitMinutes = MINUTES_PER_HOUR,
      partRes = R.plurals.addAppointmentReminderMinutes,
      labelRes = R.plurals.addAppointmentReminderUnitMinutes,
      moreRes = R.plurals.addAppointmentReminderMoreMinutes,
      lessRes = R.plurals.addAppointmentReminderLessMinutes,
  );

  /** The minutes one click adds or removes: 1440, 60 or 15. */
  private val stepMinutes: Int
    get() = stepUnits * unitMinutes

  /**
   * The number the column shows for a reminder [minutesBefore] the start. For 1590 minutes (1 day,
   * 2 hours, 30 minutes), it is 1 for the days, 2 for the hours and 30 for the minutes.
   */
  fun valueIn(minutesBefore: Int): Int = minutesBefore % limitMinutes / unitMinutes

  /**
   * The column's share of [minutesBefore], in minutes: its value times its unit. For 1590 minutes,
   * it is 1440 for the days, 120 for the hours and 30 for the minutes.
   */
  private fun columnMinutes(minutesBefore: Int): Int = valueIn(minutesBefore) * unitMinutes

  /**
   * Whether the plus button works: the reminder is below 7 days, and one more step keeps the
   * column's share below its limit. At 23 hours, the hours can't go up.
   */
  fun canIncrease(minutesBefore: Int): Boolean =
      minutesBefore < MAX_REMINDER_MINUTES &&
          columnMinutes(minutesBefore) + stepMinutes < limitMinutes

  /** Whether the minus button works: the column shows more than 0. */
  fun canDecrease(minutesBefore: Int): Boolean = columnMinutes(minutesBefore) > 0

  /**
   * The reminder after a click on the plus button. It never goes past 7 days: from 6 days and 3
   * hours, one more day gives exactly 7 days. Only the days can reach that cap, since the hours and
   * the minutes stop at their limit first. Call it only when [canIncrease] is true.
   */
  fun increase(minutesBefore: Int): Int = minOf(minutesBefore + stepMinutes, MAX_REMINDER_MINUTES)

  /**
   * The reminder after a click on the minus button. The column never goes below 0: when it shows
   * less than one step, it goes down to 0.
   */
  fun decrease(minutesBefore: Int): Int =
      minutesBefore - minOf(stepMinutes, columnMinutes(minutesBefore))
}
