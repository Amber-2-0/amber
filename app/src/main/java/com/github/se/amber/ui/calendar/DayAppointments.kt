// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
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
}

/**
 * A popup for one day of the calendar: "Event on" as its title, the day, month and year on the next
 * line, and, for a caregiver, a button to add an appointment on that day.
 *
 * Its content is empty for now: it will show all the appointments of [date].
 *
 * @param date the day clicked on the calendar.
 * @param onDismiss called by the close button and the system dismissal.
 * @param onAddAppointmentClick called by the add button, to add an appointment on [date].
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. A patient can't
 *   add an appointment, so the add button is hidden.
 * @param viewModel the ViewModel of the popup.
 */
@Composable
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
      // A blank text hides the bottom button: only a caregiver can add an appointment.
      actionText = if (isPatient) "" else stringResource(R.string.dayAppointmentsAdd),
      onAction = onAddAppointmentClick,
      dialogTestTag = DayAppointmentsTestTags.DIALOG,
      titleTestTag = DayAppointmentsTestTags.TITLE,
      dismissTestTag = DayAppointmentsTestTags.CLOSE_BUTTON,
      actionTestTag = DayAppointmentsTestTags.ADD_BUTTON,
  ) {
    // Moved up so that the date reads as the second line of the title: the title and the body of
    // PopupDialog are otherwise far apart. Only the drawing moves, the layout stays the same.
    Column(modifier = Modifier.offset(y = -(CAREGIVER_PADDING_MEDIUM + CAREGIVER_PADDING_SMALL))) {
      Text(
          text = dayMonthYearText(date, locale),
          modifier = Modifier.fillMaxWidth().testTag(DayAppointmentsTestTags.DATE),
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.titleLarge,
      )
      // The appointments of the day will be shown here.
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
