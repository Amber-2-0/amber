// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.icu.text.ListFormatter
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.github.se.amber.R

/**
 * A reminder as a sentence, in days, hours and minutes, leaving out the parts at 0: "1 day and 2
 * hours before" by default. A reminder at 0 comes at the start, and says so.
 *
 * The parts are joined as a list in the app language, so each language picks its own commas and
 * "and": "1 day, 2 hours, and 30 minutes" in English, "1 jour, 2 heures et 30 minutes" in French.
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
  val locale = LocalConfiguration.current.locales[0]
  val parts =
      ReminderStep.entries
          .map { it to it.valueIn(minutesBefore) }
          .filter { (_, value) -> value > 0 }
          .map { (step, value) -> pluralStringResource(step.partRes, value, value) }
  return stringResource(sentenceRes, ListFormatter.getInstance(locale).format(parts))
}
