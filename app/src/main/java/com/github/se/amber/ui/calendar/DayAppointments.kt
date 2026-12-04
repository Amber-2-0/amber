// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.utils.PopupDialog
import java.time.LocalDate

internal object DayAppointmentsTestTags {
  const val DIALOG = "day_appointments_dialog"
  const val TITLE = "day_appointments_title"
  const val DATE = "day_appointments_date"
  const val CLOSE_BUTTON = "day_appointments_close_button"
  const val ADD_BUTTON = "day_appointments_add_button"
  const val BOTTOM_CLOSE_BUTTON = "day_appointments_bottom_close_button"
}

/**
 * A popup for one day of the calendar: "Event on" as its title, the day, month and year on the next
 * line. A caregiver gets a button to add an appointment on that day, as wide as the popup. A
 * patient can't add an appointment, and gets a close button at the bottom instead.
 *
 * Its content is empty for now: it will show all the appointments of [date].
 *
 * @param date the day clicked on the calendar.
 * @param onDismiss called by the close buttons and the system dismissal.
 * @param onAddAppointmentClick called by the add button, to add an appointment on [date].
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. A patient can't
 *   add an appointment, so the add button is replaced by a close button at the bottom.
 * @param viewModel the ViewModel of the popup.
 */
@Composable
// The @NonRestartableComposable will be removed once the viewModel
// or the rest of the UI is implemented.
// Otherwise, a coverage of 95% is not reachable.
@NonRestartableComposable
fun DayAppointmentsPopup(
    viewModel: DayAppointmentsViewModel = viewModel(),
    date: LocalDate = LocalDate.now(),
    onDismiss: () -> Unit = {},
    onAddAppointmentClick: () -> Unit = {},
    isPatient: Boolean = true,
) {
  // The app language decides how the day is written.
  val locale = LocalConfiguration.current.locales[0]

  PopupDialog(
      title = stringResource(R.string.dayAppointmentsTitle),
      onDismiss = onDismiss,
      // The bottom button closes the popup, for a patient only: a blank text hides it.
      actionText = if (isPatient) stringResource(R.string.dayAppointmentsClose) else "",
      onAction = onDismiss,
      dialogTestTag = DayAppointmentsTestTags.DIALOG,
      titleTestTag = DayAppointmentsTestTags.TITLE,
      dismissTestTag = DayAppointmentsTestTags.CLOSE_BUTTON,
      actionTestTag = DayAppointmentsTestTags.BOTTOM_CLOSE_BUTTON,
  ) {
    // Moved up so that the date reads as the second line of the title: the title and the body of
    // PopupDialog are otherwise far apart. Only the drawing moves, the layout stays the same.
    Column(
        modifier = Modifier.offset(y = -(CAREGIVER_PADDING_MEDIUM + CAREGIVER_PADDING_SMALL)),
        verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
    ) {
      Text(
          text = dayMonthYearText(date, locale),
          modifier = Modifier.fillMaxWidth().testTag(DayAppointmentsTestTags.DATE),
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.titleLarge,
      )
      // The appointments of the day will be shown here.

      // In the body, not as the bottom button of PopupDialog, so that it can fill the width.
      if (!isPatient) {
        DisplayCaregiverButton(
            text = stringResource(R.string.dayAppointmentsAdd),
            onClick = onAddAppointmentClick,
            widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
            buttonTestTag = DayAppointmentsTestTags.ADD_BUTTON,
        )
      }
    }
  }
}

private val previewDayAppointmentsViewModel = DayAppointmentsViewModel()

/** Preview of the popup on today. */
@Preview(showBackground = true)
@Composable
internal fun DayAppointmentsPopupPreview() {
  AmberAppTheme { DayAppointmentsPopup(viewModel = previewDayAppointmentsViewModel) }
}
