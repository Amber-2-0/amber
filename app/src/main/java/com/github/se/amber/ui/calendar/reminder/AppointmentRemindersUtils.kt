// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.github.se.amber.R

/**
 * A reminder as a sentence, in days, hours and minutes, leaving out the parts at 0: "1 day 2 hours
 * before" by default. A reminder at 0 comes at the start, and says so.
 *
 * @param minutesBefore how long before the start the reminder comes, in minutes.
 * @param sentenceRes the sentence the duration goes in, with one `%1$s` placeholder.
 * @return the text, in the app language.
 */
@Composable
internal fun reminderSentence(
    minutesBefore: Int = 0,
    @StringRes sentenceRes: Int = R.string.addAppointmentReminderBefore,
): String {
  if (minutesBefore <= 0) return stringResource(R.string.addAppointmentReminderAtStart)
  val separator = stringResource(R.string.wordSeparator)
  val duration =
      ReminderStep.entries
          .map { it to it.valueIn(minutesBefore) }
          .filter { (_, value) -> value > 0 }
          .map { (step, value) -> pluralStringResource(step.partRes, value, value) }
          .joinToString(separator)
  return stringResource(sentenceRes, duration)
}
