// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialog
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.asString
import java.time.LocalDateTime

internal object AppointmentDetailsTestTags {
  const val DIALOG = "appointment_details_dialog"
  const val TITLE = "appointment_details_title"
  const val CLOSE_BUTTON = "appointment_details_close_button"
  const val DONE_BUTTON = "appointment_details_done_button"
  const val DATE = "appointment_details_date"
  const val TIME = "appointment_details_time"
  const val DIVIDER = "appointment_details_divider"
  const val LOCATION = "appointment_details_location"
  const val NOTES = "appointment_details_notes"
  const val REMINDERS = "appointment_details_reminders"
}

/**
 * A popup showing all the information of [appointment]: its title at the top, then the date and the
 * time, a line, then the location, the note and the reminders. Each information starts with an
 * icon.
 *
 * The date and the times follow the app language. A blank title is replaced by "Event". A missing
 * date, time, location, note or reminder is said in a muted color, so that it isn't read as real
 * information. The attendees aren't shown yet.
 *
 * @param appointment the appointment to show, for example the one picked in the list of a day.
 * @param onDismiss called by the close button, the bottom button and the system dismissal.
 * @param viewModel the ViewModel turning [appointment] into what is shown.
 */
@Composable
// The @NonRestartableComposable will be removed once the logic is here.
// It's impossible to obtains 95% on only UI otherwise.
@NonRestartableComposable
fun AppointmentDetailsPopup(
    appointment: Appointment = Appointment(),
    onDismiss: () -> Unit = {},
    viewModel: AppointmentDetailsViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  // The app language decides how the date and the times are written.
  val locale = LocalConfiguration.current.locales[0]
  val resources = LocalResources.current

  // Shown again when another appointment is given to the same popup.
  LaunchedEffect(viewModel, appointment) { viewModel.showAppointment(appointment) }

  PopupDialog(
      // A blank title would leave the header empty, so a generic one is shown instead.
      title = uiState.title.ifBlank { stringResource(R.string.appointmentDetailsNoTitle) },
      onDismiss = onDismiss,
      actionText = stringResource(R.string.appointmentDetailsDone),
      onAction = onDismiss,
      dialogTestTag = AppointmentDetailsTestTags.DIALOG,
      titleTestTag = AppointmentDetailsTestTags.TITLE,
      dismissTestTag = AppointmentDetailsTestTags.CLOSE_BUTTON,
      actionTestTag = AppointmentDetailsTestTags.DONE_BUTTON,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM)) {
      val start = uiState.start
      val end = uiState.end
      AppointmentDetailsLine(
          icon = Icons.Outlined.CalendarToday,
          contentDescriptionRes = R.string.appointmentDetailsDateIcon,
          sentences =
              listOf(
                  start?.let { appointmentDateText(it, locale) }
                      ?: stringResource(R.string.appointmentDetailsNoDate)
              ),
          style = MaterialTheme.typography.titleMedium,
          isMissing = start == null,
          testTag = AppointmentDetailsTestTags.DATE,
      )
      AppointmentDetailsLine(
          icon = Icons.Outlined.Schedule,
          contentDescriptionRes = R.string.appointmentDetailsTimeIcon,
          sentences =
              listOf(
                  when {
                    start == null -> stringResource(R.string.appointmentDetailsNoTime)
                    // Without an end, only the start time is known.
                    end == null -> appointmentClockText(start, locale)
                    else ->
                        stringResource(
                            R.string.appointmentDetailsTime,
                            appointmentClockText(start, locale),
                            appointmentEndText(start, end, locale),
                        )
                  }
              ),
          isMissing = start == null,
          testTag = AppointmentDetailsTestTags.TIME,
      )
      AppointmentDetailsLine(
          icon = Icons.Outlined.Place,
          contentDescriptionRes = R.string.appointmentDetailsLocationIcon,
          sentences =
              listOf(
                  uiState.location?.asString(resources)
                      ?: stringResource(R.string.appointmentDetailsNoLocation)
              ),
          isMissing = uiState.location == null,
          testTag = AppointmentDetailsTestTags.LOCATION,
      )
      // Sets the time and location apart from the rest of the information.
      HorizontalDivider(
          modifier = Modifier.testTag(AppointmentDetailsTestTags.DIVIDER),
          thickness = DIVIDER_THICKNESS,
          color = MaterialTheme.colorScheme.tertiary,
      )
      AppointmentDetailsLine(
          icon = Icons.AutoMirrored.Outlined.Notes,
          contentDescriptionRes = R.string.appointmentDetailsNotesIcon,
          sentences =
              listOf(
                  uiState.notes?.asString(resources)
                      ?: stringResource(R.string.appointmentDetailsNoNote)
              ),
          isMissing = uiState.notes == null,
          testTag = AppointmentDetailsTestTags.NOTES,
      )
      AppointmentDetailsLine(
          icon = Icons.Outlined.Notifications,
          contentDescriptionRes = R.string.appointmentDetailsRemindersIcon,
          sentences =
              uiState.reminders
                  .map { it.asString(resources) }
                  .ifEmpty { listOf(stringResource(R.string.appointmentDetailsNoReminder)) },
          isMissing = uiState.reminders.isEmpty(),
          testTag = AppointmentDetailsTestTags.REMINDERS,
      )
    }
  }
}

/**
 * One line of the popup, drawn with [DisplayInformation]: an icon, then one or more sentences under
 * each other. A missing information keeps the muted color of [DisplayInformation], so it isn't read
 * as real information.
 *
 * @param icon the icon telling what the line is about.
 * @param contentDescriptionRes the description of [icon], for accessibility.
 * @param sentences the sentences of the line.
 * @param style the text style of the line.
 * @param isMissing whether the line says that the information is missing.
 * @param testTag the test tag of the line.
 */
@Composable
@NonRestartableComposable
internal fun AppointmentDetailsLine(
    icon: ImageVector = Icons.Outlined.CalendarToday,
    @StringRes contentDescriptionRes: Int = R.string.appointmentDetailsDateIcon,
    sentences: List<String> = emptyList(),
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    isMissing: Boolean = false,
    testTag: String = "",
) {
  DisplayInformation(
      modifier = Modifier.fillMaxWidth().testTag(testTag),
      icon = icon,
      contentDescription = stringResource(contentDescriptionRes),
      sentences = sentences,
      style = style,
      color =
          if (isMissing) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
  )
}

/** Preview of the popup with every information filled in. */
@Preview(showBackground = true)
@Composable
internal fun AppointmentDetailsPopupPreview() {
  val start = LocalDateTime.now()
  val viewModel = remember {
    AppointmentDetailsViewModel(
        initialState =
            AppointmentDetailsUIState(
                title = "Dentist",
                start = start,
                end = start.plusMinutes(45),
                location = UiText.Dynamic("Rue du Lac 3, Lausanne"),
                notes = UiText.Dynamic("Bring the X-rays"),
                reminders =
                    listOf(
                        UiText.Plural(R.plurals.appointmentDetailsReminderDays, 1),
                        UiText.Plural(R.plurals.appointmentDetailsReminderHours, 1),
                    ),
            )
    )
  }
  AmberAppTheme { AppointmentDetailsPopup(viewModel = viewModel) }
}
