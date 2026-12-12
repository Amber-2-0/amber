// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.appointment.MAX_REMINDER_DAYS
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverStepper
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.POPUP_DIALOG_FIT_CONTENT
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.PopupDialog

/** Test tags owned by [AppointmentReminderPopup]. */
internal object AppointmentReminderTestTags {
  const val DIALOG = "appointment_reminder_dialog"
  const val SUMMARY = "appointment_reminder_summary"
  const val MAX_HINT = "appointment_reminder_max_hint"
  const val ALREADY_ADDED = "appointment_reminder_already_added"
  const val CONFIRM_BUTTON = "appointment_reminder_confirm_button"
  const val CANCEL_BUTTON = "appointment_reminder_cancel_button"

  /**
   * The minus button of the stepper of [step]. Each stepper has its own tag, so [step] has no
   * default.
   *
   * @param step the step of the stepper.
   */
  fun decrease(step: ReminderStep) = "appointment_reminder_decrease_${step.name}"

  /**
   * The value of the stepper of [step]. Each stepper has its own tag, so [step] has no default.
   *
   * @param step the step of the stepper.
   */
  fun value(step: ReminderStep) = "appointment_reminder_value_${step.name}"

  /**
   * The plus button of the stepper of [step]. Each stepper has its own tag, so [step] has no
   * default.
   *
   * @param step the step of the stepper.
   */
  fun increase(step: ReminderStep) = "appointment_reminder_increase_${step.name}"
}

/**
 * Asks when a new reminder comes, as in Figma: a stepper each for the days, the hours and the
 * minutes before the start, a sentence that sums up the choice, then an add and a cancel button.
 *
 * A reminder comes at most 7 days before the start, which the popup recalls. One already in the
 * list can't be added again: the add button is disabled, and the popup says why.
 *
 * It only shows the reminder it is given and reports the clicks: the ViewModel owns the choice and
 * its limits ([ReminderStep]).
 *
 * @param draftMinutes the reminder being chosen, in minutes before the start.
 * @param isAlreadyAdded whether that reminder is already in the list.
 * @param onIncrease called with the step whose plus button is clicked.
 * @param onDecrease called with the step whose minus button is clicked.
 * @param onConfirm called by the add button.
 * @param onDismiss called by the cancel button, the close icon and the system dismissal.
 */
@Composable
internal fun AppointmentReminderPopup(
    draftMinutes: Int = DEFAULT_REMINDER_DRAFT_MINUTES,
    isAlreadyAdded: Boolean = false,
    onIncrease: (ReminderStep) -> Unit = {},
    onDecrease: (ReminderStep) -> Unit = {},
    onConfirm: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
  PopupDialog(
      isPatient = false,
      title = stringResource(R.string.addAppointmentReminderAdd),
      onDismiss = onDismiss,
      minHeightFraction = POPUP_DIALOG_FIT_CONTENT,
      // No bottom button: the add and cancel buttons are in the content, as in Figma.
      dialogTestTag = AppointmentReminderTestTags.DIALOG,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR)) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
      ) {
        ReminderStep.entries.forEach { step ->
          val value = step.valueIn(draftMinutes)
          DisplayCaregiverStepper(
              modifier = Modifier.weight(WEIGHT_ONE),
              value = value.toString(),
              onDecrease = { onDecrease(step) },
              onIncrease = { onIncrease(step) },
              canDecrease = step.canDecrease(draftMinutes),
              canIncrease = step.canIncrease(draftMinutes),
              decreaseDescription =
                  pluralStringResource(step.lessRes, step.stepUnits, step.stepUnits),
              increaseDescription =
                  pluralStringResource(step.moreRes, step.stepUnits, step.stepUnits),
              label = pluralStringResource(step.labelRes, value),
              isVertical = true,
              decreaseTestTag = AppointmentReminderTestTags.decrease(step),
              valueTestTag = AppointmentReminderTestTags.value(step),
              increaseTestTag = AppointmentReminderTestTags.increase(step),
          )
        }
      }
      Text(
          modifier = Modifier.fillMaxWidth().testTag(AppointmentReminderTestTags.SUMMARY),
          text = reminderSentence(draftMinutes, R.string.addAppointmentReminderBeforeStart),
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.bodyLarge,
          textAlign = TextAlign.Center,
      )
      Text(
          modifier = Modifier.fillMaxWidth().testTag(AppointmentReminderTestTags.MAX_HINT),
          text =
              pluralStringResource(
                  R.plurals.addAppointmentReminderMaxHint,
                  MAX_REMINDER_DAYS,
                  MAX_REMINDER_DAYS,
              ),
          color = MaterialTheme.colorScheme.secondary,
          style = MaterialTheme.typography.labelLarge,
          textAlign = TextAlign.Center,
      )
      if (isAlreadyAdded) {
        Text(
            modifier = Modifier.fillMaxWidth().testTag(AppointmentReminderTestTags.ALREADY_ADDED),
            text = stringResource(R.string.addAppointmentReminderAlreadyAdded),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
      }
      DisplayCaregiverButton(
          onClick = onConfirm,
          enabled = !isAlreadyAdded,
          text = stringResource(R.string.addAppointmentReminderConfirm),
          widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
          buttonTestTag = AppointmentReminderTestTags.CONFIRM_BUTTON,
      )
      DisplayCaregiverButton(
          onClick = onDismiss,
          text = stringResource(R.string.navigationCancel),
          widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
          buttonTestTag = AppointmentReminderTestTags.CANCEL_BUTTON,
      )
    }
  }
}

/** Preview of the popup on a reminder 1 day before the start. */
@Preview(showBackground = true)
@Composable
internal fun AppointmentReminderPopupPreview() {
  AmberAppTheme { AppointmentReminderPopup(draftMinutes = MINUTES_PER_DAY) }
}
