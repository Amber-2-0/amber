// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.ui.calendar.reminder.reminderSentence
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.caregiver.CaregiverButtonStyle
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.POPUP_DIALOG_FIT_CONTENT
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialog
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.asString
import java.time.LocalDateTime

internal object AppointmentDetailsTestTags {
  const val DIALOG = "appointment_details_dialog"
  const val TITLE = "appointment_details_title"
  const val CLOSE_BUTTON = "appointment_details_close_button"
  const val DATE = "appointment_details_date"
  const val TIME = "appointment_details_time"
  const val DIVIDER = "appointment_details_divider"
  const val LOCATION = "appointment_details_location"
  const val ATTENDEES = "appointment_details_attendees"
  const val NOTES = "appointment_details_notes"
  const val REMINDERS = "appointment_details_reminders"
  const val REPEATS = "appointment_details_repeats"
  const val DELETE_BUTTON = "appointment_details_delete_button"
}

/**
 * A popup showing all the information of an appointment, as held by [viewModel]: its title at the
 * top, then the date, the time, the location and who is coming, a line, then the note, the
 * reminders and how it repeats. Each information starts with an icon.
 *
 * The date and the times follow the app language. A blank title is replaced by "Event". A missing
 * date, time, location, attendee, note or reminder is said in a muted color, so that it isn't read
 * as real information. The repeat line is only shown for a repeating appointment.
 *
 * A caregiver also gets a Delete button. It asks first ([AppointmentDeletePopup]): for a series, it
 * offers to cancel only the occurrence shown, or to delete the whole series. The popup closes once
 * it is done.
 *
 * The popup shows what [viewModel] holds, so whoever opens it calls
 * [AppointmentDetailsViewModel.showAppointment] first, before showing the popup.
 *
 * There is no button at the bottom to close it: the close icon is enough, for the patient and the
 * caregiver.
 *
 * A patient gets the patient popup frame, larger text, larger icons, more space between the lines
 * and a thicker divider. The patient/caregiver choices come from the helpers of `CalendarUtils.kt`.
 *
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. A patient can't
 *   delete an appointment yet, so the Delete button is hidden.
 * @param onDismiss called by the close button, the system dismissal, and once the appointment is
 *   cancelled or deleted.
 * @param viewModel the ViewModel holding what is shown.
 */
@Composable
fun AppointmentDetailsPopup(
    isPatient: Boolean = true,
    onDismiss: () -> Unit = {},
    viewModel: AppointmentDetailsViewModel = viewModel(),
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  // The app language decides how the date and the times are written.
  val locale = LocalConfiguration.current.locales[0]
  val resources = LocalResources.current
  // Whether the popup that asks what to delete is shown.
  var isDeleteShown by rememberSaveable { mutableStateOf(false) }

  val currentOnDismiss by rememberUpdatedState(onDismiss)
  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        AppointmentDetailsEvent.Deleted -> {
          isDeleteShown = false
          currentOnDismiss()
        }
      }
    }
  }

  PopupDialog(
      isPatient = isPatient,
      // A blank title would leave the header empty, so a generic one is shown instead.
      title = uiState.title.ifBlank { stringResource(R.string.appointmentDetailsNoTitle) },
      minHeightFraction = POPUP_DIALOG_FIT_CONTENT,
      onDismiss = onDismiss,
      dialogTestTag = AppointmentDetailsTestTags.DIALOG,
      titleTestTag = AppointmentDetailsTestTags.TITLE,
      dismissTestTag = AppointmentDetailsTestTags.CLOSE_BUTTON,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(appointmentDetailsSpacing(isPatient))) {
      val start = uiState.start
      val end = uiState.end
      AppointmentDetailsLine(
          isPatient = isPatient,
          icon = Icons.Outlined.CalendarToday,
          contentDescriptionRes = R.string.appointmentDetailsDateIcon,
          sentences =
              listOf(
                  start?.let { appointmentDateText(it, locale) }
                      ?: stringResource(R.string.appointmentDetailsNoDate)
              ),
          style = appointmentDetailsDateTextStyle(isPatient),
          isMissing = start == null,
          testTag = AppointmentDetailsTestTags.DATE,
      )
      AppointmentDetailsLine(
          isPatient = isPatient,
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
          isPatient = isPatient,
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
      AppointmentDetailsLine(
          isPatient = isPatient,
          icon = Icons.Outlined.Person,
          contentDescriptionRes = R.string.appointmentDetailsAttendeesIcon,
          sentences =
              when {
                uiState.attendeeNames.isNotEmpty() ->
                    uiState.attendeeNames.map { it.asString(resources) }
                // Names still loading; failures fill unknownMember labels in the ViewModel.
                uiState.hasAttendees -> emptyList()
                else -> listOf(stringResource(R.string.appointmentDetailsNoAttendee))
              },
          isMissing = !uiState.hasAttendees,
          testTag = AppointmentDetailsTestTags.ATTENDEES,
      )
      // Sets the time, location and attendees apart from the rest of the information.
      HorizontalDivider(
          modifier = Modifier.testTag(AppointmentDetailsTestTags.DIVIDER),
          thickness = appointmentDetailsDividerThickness(isPatient),
          color = MaterialTheme.colorScheme.tertiary,
      )
      AppointmentDetailsLine(
          isPatient = isPatient,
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
          isPatient = isPatient,
          icon = Icons.Outlined.Notifications,
          contentDescriptionRes = R.string.appointmentDetailsRemindersIcon,
          sentences =
              uiState.reminderMinutesBefore
                  .map { reminderSentence(it) }
                  .ifEmpty { listOf(stringResource(R.string.appointmentDetailsNoReminder)) },
          isMissing = uiState.reminderMinutesBefore.isEmpty(),
          testTag = AppointmentDetailsTestTags.REMINDERS,
      )
      uiState.repeatRhythm?.let { rhythm ->
        val until = uiState.repeatUntil
        AppointmentDetailsLine(
            icon = Icons.Outlined.Repeat,
            contentDescriptionRes = R.string.appointmentDetailsRepeatIcon,
            sentences =
                listOf(
                    if (until == null) {
                      stringResource(R.string.appointmentDetailsRepeats, rhythm.asString(resources))
                    } else {
                      stringResource(
                          R.string.appointmentDetailsRepeatsUntil,
                          rhythm.asString(resources),
                          dayMonthYearText(until, locale),
                      )
                    }
                ),
            testTag = AppointmentDetailsTestTags.REPEATS,
        )
      }

      // Only a caregiver can delete an appointment.
      if (!isPatient) {
        DisplayCaregiverButton(
            onClick = { isDeleteShown = true },
            icon = Icons.Outlined.Delete,
            description = stringResource(R.string.appointmentDetailsDelete),
            text = stringResource(R.string.appointmentDetailsDelete),
            widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
            buttonTestTag = AppointmentDetailsTestTags.DELETE_BUTTON,
            iconBeforeText = true,
            buttonStyle = CaregiverButtonStyle.DESTRUCTIVE,
        )
      }
    }
  }

  if (isDeleteShown) {
    val start = uiState.start
    AppointmentDeletePopup(
        title = uiState.title.ifBlank { stringResource(R.string.appointmentDetailsNoTitle) },
        repeatRhythm = uiState.repeatRhythm?.asString(resources),
        occurrence =
            start?.let {
              stringResource(
                  R.string.appointmentDeleteOnlyThisOne,
                  appointmentDateText(it, locale),
                  appointmentClockText(it, locale),
              )
            },
        isDeleting = uiState.isDeleting,
        errorMsgRes = uiState.errorMsgRes,
        onCancelOccurrence = viewModel::cancelOccurrence,
        onDeleteAll = viewModel::deleteAppointment,
        onDismiss = {
          isDeleteShown = false
          viewModel.clearErrorMsg()
        },
    )
  }
}

/**
 * One line of the popup, drawn with [DisplayInformation]: an icon, then one or more sentences under
 * each other. A missing information keeps the muted color of [DisplayInformation], so it isn't read
 * as real information.
 *
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. It decides the
 *   size of the icon and the default text style.
 * @param icon the icon telling what the line is about.
 * @param contentDescriptionRes the description of [icon], for accessibility.
 * @param sentences the sentences of the line.
 * @param style the text style of the line. Defaults to the style of a line for [isPatient].
 * @param isMissing whether the line says that the information is missing.
 * @param testTag the test tag of the line.
 */
@Composable
@NonRestartableComposable
internal fun AppointmentDetailsLine(
    isPatient: Boolean = true,
    icon: ImageVector = Icons.Outlined.CalendarToday,
    @StringRes contentDescriptionRes: Int = R.string.appointmentDetailsDateIcon,
    sentences: List<String> = emptyList(),
    style: TextStyle = appointmentDetailsTextStyle(isPatient),
    isMissing: Boolean = false,
    testTag: String = "",
) {
  DisplayInformation(
      modifier = Modifier.fillMaxWidth().testTag(testTag),
      icon = icon,
      contentDescription = stringResource(contentDescriptionRes),
      sentences = sentences,
      style = style,
      size = calendarIconSize(isPatient),
      color =
          if (isMissing) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
  )
}

/** The ViewModel of the previews, with every information filled in. */
@Composable
private fun rememberPreviewViewModel(): AppointmentDetailsViewModel {
  val start = LocalDateTime.now()
  return remember {
    AppointmentDetailsViewModel(
        initialState =
            AppointmentDetailsUIState(
                title = "Dentist",
                start = start,
                end = start.plusMinutes(45),
                location = UiText.Dynamic("Rue du Lac 3, Lausanne"),
                hasAttendees = true,
                attendeeNames = listOf(UiText.Dynamic("Marie"), UiText.Dynamic("Paul")),
                repeatRhythm = recurrenceRhythm(RecurrenceUnit.WEEK, 2),
                repeatUntil = start.toLocalDate().plusMonths(3),
                notes = UiText.Dynamic("Bring the X-rays"),
                reminderMinutesBefore = listOf(MINUTES_PER_DAY, MINUTES_PER_HOUR),
            )
    )
  }
}

/** Preview of the popup with every information filled in, by default with `isPatient = true`. */
@Preview(showBackground = true)
@Composable
internal fun AppointmentDetailsPopupPreview() {
  val viewModel = rememberPreviewViewModel()
  AmberAppTheme { AppointmentDetailsPopup(isPatient = true, viewModel = viewModel) }
}

/** Preview of the popup as a caregiver sees it, with the Delete button. */
@Preview(showBackground = true)
@Composable
internal fun AppointmentDetailsPopupCaregiverPreview() {
  val viewModel = rememberPreviewViewModel()
  AmberAppTheme { AppointmentDetailsPopup(isPatient = false, viewModel = viewModel) }
}
