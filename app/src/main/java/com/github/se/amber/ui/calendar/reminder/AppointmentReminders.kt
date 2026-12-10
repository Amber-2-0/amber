// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.icu.text.ListFormatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.appointment.DEFAULT_REMINDER_MINUTES
import com.github.se.amber.model.appointment.MAX_REMINDERS
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableList
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR

/** Test tags owned by [DisplayAppointmentReminders]. */
object AppointmentRemindersTestTags {
  const val LIST = "appointment_reminders_list"
  const val ADD_BUTTON = "appointment_reminders_add_button"
  const val HINT = "appointment_reminders_hint"
}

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

/**
 * Displays the reminders of an appointment, as in Figma: a title, the reminders in a list where
 * each can be removed, a button that adds one, and a hint on how they work.
 *
 * It only shows the reminders it is given and reports the clicks: the ViewModel owns the list.
 *
 * @param modifier the modifier applied to the whole section.
 * @param reminderMinutesBefore when the reminders come, in minutes before the start, in the order
 *   they are shown.
 * @param onRemove called with the minutes of the reminder whose remove button is clicked.
 * @param canAdd whether one more reminder can be added. The add button is disabled when not.
 * @param onAddClick called by the add button.
 */
@Composable
fun DisplayAppointmentReminders(
    modifier: Modifier = Modifier,
    reminderMinutesBefore: List<Int> = DEFAULT_REMINDER_MINUTES,
    onRemove: (Int) -> Unit = {},
    canAdd: Boolean = true,
    onAddClick: () -> Unit = {},
) {
  Column(
      modifier = modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
  ) {
    Text(
        text = stringResource(R.string.addAppointmentReminders),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.titleMedium,
    )
    DisplayCaregiverRemovableList(
        items = reminderMinutesBefore.map { reminderSentence(it) },
        icon = Icons.Outlined.Notifications,
        onRemove = { index -> onRemove(reminderMinutesBefore[index]) },
        testTag = AppointmentRemindersTestTags.LIST,
    )
    DisplayCaregiverButton(
        onClick = onAddClick,
        enabled = canAdd,
        icon = Icons.Default.Add,
        description = stringResource(R.string.addAppointmentReminderAdd),
        text = stringResource(R.string.addAppointmentReminderAdd),
        widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
        buttonTestTag = AppointmentRemindersTestTags.ADD_BUTTON,
    )
    Text(
        modifier = Modifier.testTag(AppointmentRemindersTestTags.HINT),
        text =
            pluralStringResource(
                R.plurals.addAppointmentReminderHint,
                MAX_REMINDERS,
                MAX_REMINDERS,
            ),
        color = MaterialTheme.colorScheme.outline,
        style = MaterialTheme.typography.bodySmall,
    )
  }
}

/** Preview of [DisplayAppointmentReminders] with a reminder 1 day before and one 1 hour before. */
@Preview(showBackground = true)
@Composable
internal fun DisplayAppointmentRemindersPreview() {
  AmberAppTheme(dynamicColor = false, darkTheme = false) {
    DisplayAppointmentReminders(reminderMinutesBefore = listOf(MINUTES_PER_DAY, MINUTES_PER_HOUR))
  }
}
