// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.caregiver.CaregiverButtonStyle
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.POPUP_DIALOG_FIT_CONTENT
import com.github.se.amber.ui.utils.PopupDialog
import com.github.se.amber.ui.utils.asString
import java.time.LocalDateTime

/** Test tags owned by [AppointmentDeletePopup]. */
internal object AppointmentDeleteTestTags {
  const val DIALOG = "appointment_delete_dialog"
  const val BODY = "appointment_delete_body"
  const val ONLY_THIS_ONE_BUTTON = "appointment_delete_only_this_one_button"
  const val WHOLE_SERIES_BUTTON = "appointment_delete_whole_series_button"
  const val CONFIRM_BUTTON = "appointment_delete_confirm_button"
  const val CANCEL_BUTTON = "appointment_delete_cancel_button"
  const val ERROR = "appointment_delete_error"
}

/**
 * Asks what to delete before deleting an appointment, as in Figma: the choice that keeps the series
 * is outlined, the ones that delete are filled in red, and Cancel is gray.
 *
 * For a repeating appointment, it offers to cancel only the occurrence shown, and keep the rest of
 * the series, or to delete the whole series. For an appointment that happens once, it only asks to
 * confirm. A Cancel button and the close icon leave without deleting anything.
 *
 * @param title the title of the appointment, quoted in the question.
 * @param repeatRhythm how often the appointment repeats ("every 2 weeks"), or null when it happens
 *   once.
 * @param occurrence the text of the "only this one" button, with the day and the time of the
 *   occurrence shown. Null when its start isn't known: only the whole series can then be deleted.
 * @param isDeleting whether a cancellation or a deletion is running. All the buttons are disabled
 *   then, and the popup can't be left: the deletion would go on unseen, and its error would be
 *   lost.
 * @param errorMsgRes the error of the last attempt, shown under the buttons, if any.
 * @param onCancelOccurrence called by the "only this one" button.
 * @param onDeleteAll called by the "whole series" button, or the delete button of a one-off.
 * @param onDismiss called by the Cancel button, the close icon and the system dismissal, unless a
 *   deletion is running.
 */
@Composable
internal fun AppointmentDeletePopup(
    title: String = "",
    repeatRhythm: String? = null,
    occurrence: String? = null,
    isDeleting: Boolean = false,
    @StringRes errorMsgRes: Int? = null,
    onCancelOccurrence: () -> Unit = {},
    onDeleteAll: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
  PopupDialog(
      isPatient = false,
      title = stringResource(R.string.appointmentDeleteTitle),
      onDismiss = { if (!isDeleting) onDismiss() },
      minHeightFraction = POPUP_DIALOG_FIT_CONTENT,
      // No bottom button: the choices are in the content.
      dialogTestTag = AppointmentDeleteTestTags.DIALOG,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR)) {
      Text(
          modifier = Modifier.fillMaxWidth().testTag(AppointmentDeleteTestTags.BODY),
          text =
              if (repeatRhythm == null) {
                stringResource(R.string.appointmentDeleteBodyOnce, title)
              } else {
                stringResource(R.string.appointmentDeleteBodyRepeating, title, repeatRhythm)
              },
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.bodyLarge,
      )
      if (repeatRhythm == null) {
        DisplayCaregiverButton(
            onClick = onDeleteAll,
            enabled = !isDeleting,
            icon = Icons.Outlined.Delete,
            description = stringResource(R.string.appointmentDetailsDelete),
            text = stringResource(R.string.appointmentDetailsDelete),
            widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
            buttonTestTag = AppointmentDeleteTestTags.CONFIRM_BUTTON,
            iconBeforeText = true,
            buttonStyle = CaregiverButtonStyle.DESTRUCTIVE,
        )
      } else {
        if (occurrence != null) {
          DisplayCaregiverButton(
              onClick = onCancelOccurrence,
              enabled = !isDeleting,
              text = occurrence,
              widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
              buttonTestTag = AppointmentDeleteTestTags.ONLY_THIS_ONE_BUTTON,
              buttonStyle = CaregiverButtonStyle.OUTLINED,
          )
        }
        DisplayCaregiverButton(
            onClick = onDeleteAll,
            enabled = !isDeleting,
            text = stringResource(R.string.appointmentDeleteWholeSeries),
            widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
            buttonTestTag = AppointmentDeleteTestTags.WHOLE_SERIES_BUTTON,
            buttonStyle = CaregiverButtonStyle.DESTRUCTIVE,
        )
      }
      DisplayCaregiverButton(
          onClick = onDismiss,
          enabled = !isDeleting,
          text = stringResource(R.string.navigationCancel),
          widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
          buttonTestTag = AppointmentDeleteTestTags.CANCEL_BUTTON,
          buttonStyle = CaregiverButtonStyle.NEUTRAL,
      )
      errorMsgRes?.let {
        Text(
            modifier = Modifier.fillMaxWidth().testTag(AppointmentDeleteTestTags.ERROR),
            text = stringResource(it),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
      }
    }
  }
}

/** Preview of the popup that asks what to delete, for a series. */
@Preview(showBackground = true)
@Composable
internal fun AppointmentDeletePopupPreview() {
  val start = LocalDateTime.now()
  val locale = LocalConfiguration.current.locales[0]
  AmberAppTheme {
    AppointmentDeletePopup(
        title = "Physio",
        repeatRhythm = recurrenceRhythm(RecurrenceUnit.WEEK, 2).asString(LocalResources.current),
        occurrence =
            stringResource(
                R.string.appointmentDeleteOnlyThisOne,
                appointmentDateText(start, locale),
                appointmentClockText(start, locale),
            ),
    )
  }
}
