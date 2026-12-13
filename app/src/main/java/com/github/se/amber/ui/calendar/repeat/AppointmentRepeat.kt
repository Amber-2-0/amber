// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar.repeat

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.calendar.dayMonthYearText
import com.github.se.amber.ui.caregiver.DisplayCaregiverStepper
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.SelectableChipCheckIcon
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.picker.DisplayScrollableBoundedDatePicker
import com.github.se.amber.ui.utils.selectableChipBorder
import com.github.se.amber.ui.utils.selectableChipColors
import java.time.LocalDate

/** Test tags owned by [DisplayAppointmentRepeat]. */
object AppointmentRepeatTestTags {
  const val RECURRENT_SWITCH = "appointment_repeat_recurrent_switch"
  const val OPTIONS = "appointment_repeat_options"
  const val DECREASE_EVERY = "appointment_repeat_decrease_every"
  const val EVERY_VALUE = "appointment_repeat_every_value"
  const val INCREASE_EVERY = "appointment_repeat_increase_every"
  const val NO_END_SWITCH = "appointment_repeat_no_end_switch"
  const val UNTIL_PICKER = "appointment_repeat_until_picker"
  const val SUMMARY = "appointment_repeat_summary"

  /** The chip that makes the series count in [unit]. */
  fun unitChip(unit: RecurrenceUnit) = "appointment_repeat_unit_${unit.name}"
}

/**
 * Displays how an appointment repeats: a "Recurrent" switch, and once it is on, a box with the
 * rhythm and the end date.
 *
 * The box holds:
 * - a stepper for how many units lie between two occurrences, from [MIN_RECURRENCE_EVERY] to
 *   [maxEvery];
 * - a chip for each unit: days, weeks and months;
 * - a "No end date" switch, off by default, and while it is off, a picker for the last day, from
 *   [startDate] up to [MAX_RECURRENCE_END_YEARS] years later;
 * - a sentence that sums up the choice.
 *
 * It only shows the state it is given and reports the clicks: the ViewModel owns the choice.
 *
 * @param modifier the modifier applied to the whole section.
 * @param isRecurrent whether the appointment repeats. The box is hidden when it doesn't.
 * @param onRecurrentChange called with the new value when the switch is flipped.
 * @param unit the calendar unit of the series, whose chip is selected.
 * @param onUnitSelected called with the unit of the chip that is clicked.
 * @param every how many [unit]s lie between two occurrences.
 * @param maxEvery the largest [every]. The plus button is disabled there.
 * @param onDecreaseEvery called by the minus button. It is disabled at [MIN_RECURRENCE_EVERY].
 * @param onIncreaseEvery called by the plus button.
 * @param startDate the day of the first occurrence, for the summary and the first day of the
 *   picker.
 * @param untilDate the last day an occurrence may start on, or null for a series with no end.
 * @param onNoEndDateChange called with the new value when the "No end date" switch is flipped.
 * @param onUntilDateChange called with the day picked as the last day.
 */
@Composable
fun DisplayAppointmentRepeat(
    modifier: Modifier = Modifier,
    isRecurrent: Boolean = false,
    onRecurrentChange: (Boolean) -> Unit = {},
    unit: RecurrenceUnit = RecurrenceUnit.WEEK,
    onUnitSelected: (RecurrenceUnit) -> Unit = {},
    every: Int = 1,
    maxEvery: Int = MAX_RECURRENCE_EVERY,
    onDecreaseEvery: () -> Unit = {},
    onIncreaseEvery: () -> Unit = {},
    startDate: LocalDate = LocalDate.now(),
    untilDate: LocalDate? = null,
    onNoEndDateChange: (Boolean) -> Unit = {},
    onUntilDateChange: (LocalDate) -> Unit = {},
) {
  // Dates follow the app language
  val locale = LocalConfiguration.current.locales[0]

  Column(
      modifier = modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
  ) {
    RepeatSwitchRow(
        text = stringResource(R.string.addAppointmentRecurrent),
        textColor = MaterialTheme.colorScheme.onBackground,
        checked = isRecurrent,
        onCheckedChange = onRecurrentChange,
        switchTestTag = AppointmentRepeatTestTags.RECURRENT_SWITCH,
    )

    if (isRecurrent) {
      Column(
          modifier =
              Modifier.fillMaxWidth()
                  .border(
                      width = BORDER_THICKNESS,
                      color = MaterialTheme.colorScheme.tertiary,
                      shape = RoundedCornerShape(ROUND_CORNER),
                  )
                  .padding(CAREGIVER_PADDING_MEDIUM)
                  .testTag(AppointmentRepeatTestTags.OPTIONS),
          verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
      ) {
        // How many units between two occurrences
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
        ) {
          Text(
              modifier = Modifier.weight(WEIGHT_ONE),
              text = stringResource(R.string.addAppointmentRepeatEvery),
              color = MaterialTheme.colorScheme.onSurface,
              style = MaterialTheme.typography.titleMedium,
          )
          DisplayCaregiverStepper(
              value = every.toString(),
              onDecrease = onDecreaseEvery,
              onIncrease = onIncreaseEvery,
              canDecrease = every > MIN_RECURRENCE_EVERY,
              canIncrease = every < maxEvery,
              decreaseDescription = stringResource(R.string.addAppointmentRepeatLess),
              increaseDescription = stringResource(R.string.addAppointmentRepeatMore),
              decreaseTestTag = AppointmentRepeatTestTags.DECREASE_EVERY,
              valueTestTag = AppointmentRepeatTestTags.EVERY_VALUE,
              increaseTestTag = AppointmentRepeatTestTags.INCREASE_EVERY,
          )
        }

        // The unit: days, weeks or months
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
        ) {
          RecurrenceUnit.entries.forEach { option ->
            val selected = option == unit
            FilterChip(
                modifier =
                    Modifier.weight(WEIGHT_ONE).testTag(AppointmentRepeatTestTags.unitChip(option)),
                selected = selected,
                onClick = { onUnitSelected(option) },
                label = {
                  Text(
                      modifier = Modifier.fillMaxWidth(),
                      text = pluralStringResource(recurrenceUnitLabelRes(option), every),
                      style = MaterialTheme.typography.labelMedium,
                      textAlign = TextAlign.Center,
                  )
                },
                leadingIcon =
                    if (selected) ({ SelectableChipCheckIcon(selected = true) }) else null,
                colors = selectableChipColors(),
                border = selectableChipBorder(selected),
            )
          }
        }

        // The end date: a day from the first occurrence onwards, unless the series has no end
        RepeatSwitchRow(
            text = stringResource(R.string.addAppointmentRepeatNoEnd),
            textColor = MaterialTheme.colorScheme.onSurface,
            checked = untilDate == null,
            onCheckedChange = onNoEndDateChange,
            switchTestTag = AppointmentRepeatTestTags.NO_END_SWITCH,
        )
        if (untilDate != null) {
          DisplayScrollableBoundedDatePicker(
              modifier = Modifier.testTag(AppointmentRepeatTestTags.UNTIL_PICKER),
              date = untilDate,
              minDate = startDate,
              maxDate = startDate.plusYears(MAX_RECURRENCE_END_YEARS),
              onDateSelected = onUntilDateChange,
          )
        }

        val rhythm = recurrenceRhythm(unit, every).asString(LocalResources.current)
        val start = dayMonthYearText(startDate, locale)
        Text(
            modifier = Modifier.testTag(AppointmentRepeatTestTags.SUMMARY),
            text =
                if (untilDate == null) {
                  stringResource(R.string.addAppointmentRepeatSummaryNoEnd, rhythm, start)
                } else {
                  stringResource(
                      R.string.addAppointmentRepeatSummaryUntil,
                      rhythm,
                      start,
                      dayMonthYearText(untilDate, locale),
                  )
                },
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

/**
 * A row with [text] on the left and a switch on the right.
 *
 * Only the switch can be tapped. Screen readers read [text] with the switch, as its label.
 *
 * @param text the label of the switch.
 * @param textColor the color of [text], which depends on the background behind it.
 * @param checked whether the switch is on.
 * @param onCheckedChange called with the new value when the switch is flipped.
 * @param switchTestTag the test tag of the switch.
 */
@Composable
private fun RepeatSwitchRow(
    text: String,
    textColor: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String,
) {
  Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(
        // Read with the switch below, so it isn't read a second time on its own
        modifier = Modifier.weight(WEIGHT_ONE).clearAndSetSemantics {},
        text = text,
        color = textColor,
        style = MaterialTheme.typography.titleMedium,
    )
    Switch(
        modifier = Modifier.testTag(switchTestTag).semantics { contentDescription = text },
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors =
            SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.tertiary,
                checkedThumbColor = MaterialTheme.colorScheme.surface,
                checkedBorderColor = MaterialTheme.colorScheme.tertiary,
            ),
    )
  }
}

/** Preview of [DisplayAppointmentRepeat] turned on, every 2 weeks with no end date. */
@Preview(showBackground = true)
@Composable
internal fun DisplayAppointmentRepeatPreview() {
  AmberAppTheme(dynamicColor = false, darkTheme = false) {
    DisplayAppointmentRepeat(isRecurrent = true, every = 2)
  }
}
