// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.calendar.dayMonthYearText
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverStepper
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.selectableChipColors
import java.time.LocalDate

/** Test tags owned by [DisplayAppointmentRepeat]. */
object AppointmentRepeatTestTags {
  const val RECURRENT_SWITCH = "appointment_repeat_recurrent_switch"
  const val OPTIONS = "appointment_repeat_options"
  const val DECREASE_EVERY = "appointment_repeat_decrease_every"
  const val EVERY_VALUE = "appointment_repeat_every_value"
  const val INCREASE_EVERY = "appointment_repeat_increase_every"
  const val UNTIL_BUTTON = "appointment_repeat_until_button"
  const val SUMMARY = "appointment_repeat_summary"

  /** The chip that makes the series count in [unit]. */
  fun unitChip(unit: RecurrenceUnit) = "appointment_repeat_unit_${unit.name}"
}

/**
 * Displays how an appointment repeats: a "Recurrent" switch, and once it is on, a box with the
 * rhythm and the end date.
 *
 * The box holds:
 * - a stepper for how many units lie between two occurrences, from 1 to [maxEvery];
 * - a chip for each unit: days, weeks and months;
 * - the end date, on a button that picks it;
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
 * @param onDecreaseEvery called by the minus button. It is disabled at 1.
 * @param onIncreaseEvery called by the plus button.
 * @param startDate the day of the first occurrence, for the summary.
 * @param untilDate the last day an occurrence may start on, or null for a series with no end.
 * @param canPickUntilDate whether the end date button can be clicked.
 * @param onPickUntilDate called by the end date button.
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
    canPickUntilDate: Boolean = true,
    onPickUntilDate: () -> Unit = {},
) {
  // Dates follow the app language
  val locale = LocalConfiguration.current.locales[0]

  Column(
      modifier = modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
  ) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(
          modifier = Modifier.weight(WEIGHT_ONE),
          text = stringResource(R.string.addAppointmentRecurrent),
          color = MaterialTheme.colorScheme.onBackground,
          style = MaterialTheme.typography.titleMedium,
      )
      Switch(
          modifier = Modifier.testTag(AppointmentRepeatTestTags.RECURRENT_SWITCH),
          checked = isRecurrent,
          onCheckedChange = onRecurrentChange,
          colors =
              SwitchDefaults.colors(
                  checkedTrackColor = MaterialTheme.colorScheme.tertiary,
                  checkedThumbColor = MaterialTheme.colorScheme.surface,
                  checkedBorderColor = MaterialTheme.colorScheme.tertiary,
              ),
      )
    }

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
              canDecrease = every > 1,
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
            FilterChip(
                modifier =
                    Modifier.weight(WEIGHT_ONE).testTag(AppointmentRepeatTestTags.unitChip(option)),
                selected = option == unit,
                onClick = { onUnitSelected(option) },
                label = {
                  Text(
                      modifier = Modifier.fillMaxWidth(),
                      text = pluralStringResource(recurrenceUnitLabelRes(option), every),
                      style = MaterialTheme.typography.labelMedium,
                      textAlign = TextAlign.Center,
                  )
                },
                colors = selectableChipColors(),
            )
          }
        }

        // The end date
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
        ) {
          Text(
              text = stringResource(R.string.addAppointmentRepeatUntil),
              color = MaterialTheme.colorScheme.onSurface,
              style = MaterialTheme.typography.titleMedium,
          )
          DisplayCaregiverButton(
              modifier = Modifier.weight(WEIGHT_ONE),
              onClick = onPickUntilDate,
              enabled = canPickUntilDate,
              text =
                  untilDate?.let { dayMonthYearText(it, locale) }
                      ?: stringResource(R.string.addAppointmentRepeatNoEnd),
              widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
              buttonTestTag = AppointmentRepeatTestTags.UNTIL_BUTTON,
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

/** Preview of [DisplayAppointmentRepeat] turned on, every 2 weeks with no end date. */
@Preview(showBackground = true)
@Composable
internal fun DisplayAppointmentRepeatPreview() {
  AmberAppTheme(dynamicColor = false, darkTheme = false) {
    DisplayAppointmentRepeat(isRecurrent = true, every = 2)
  }
}
