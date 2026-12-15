// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderPopup
import com.github.se.amber.ui.calendar.reminder.DisplayAppointmentReminders
import com.github.se.amber.ui.calendar.reminder.openNotificationSettings
import com.github.se.amber.ui.calendar.reminder.rememberReminderNotificationsAllowed
import com.github.se.amber.ui.calendar.repeat.DisplayAppointmentRepeat
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayTextField
import com.github.se.amber.ui.common.location.DisplayLocation
import com.github.se.amber.ui.common.people.DisplayPeoplePicker
import com.github.se.amber.ui.navigation.CancelTopBar
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.MAX_CHAR_DESCRIPTION
import com.github.se.amber.ui.theme.MAX_CHAR_NAME
import com.github.se.amber.ui.theme.MAX_LINE_DESCRIPTION
import com.github.se.amber.ui.theme.TEXT_FIELD_BIG
import com.github.se.amber.ui.theme.TEXT_FIELD_DEFAULT
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.PopupDialogForErrors
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.picker.DisplayScrollableHourMinutePicker
import com.github.se.amber.ui.utils.picker.HourMinutePickerMode
import java.time.LocalDate

/** Test tags used by the Add appointment screen. */
object AddAppointmentTestTags {
  const val TITLE = "add_appointment_title"
  const val TITLE_FIELD = "add_appointment_title_field"
  const val TIME_FIELD = "add_appointment_time_field"
  const val DURATION_FIELD = "add_appointment_duration_field"
  const val NOTE_FIELD = "add_appointment_note_field"
  const val ATTENDEES = "add_appointment_attendees"
  const val ADD_BUTTON = "add_appointment_add_button"
}

/**
 * Displays the add appointment screen, with a title, start time, duration, note, an optional place,
 * who is coming (circle members only, via [DisplayPeoplePicker]), the reminders and how the
 * appointment repeats. A reminder is added through a popup ([AppointmentReminderPopup]). There is
 * no "+" chip and no add-person dialog on this screen.
 *
 * What is typed or chosen is sent to [viewModel], and the add button asks it to add the event.
 *
 * @param viewModel the view model that owns the appointment being typed.
 * @param date the day of the appointment, the day clicked on the calendar. Today by default.
 * @param goBack called when the caregiver clicks cancel.
 * @param onAddEvent called once the appointment has been added, right after the success toast;
 *   never when the add fails.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppointmentScreen(
    viewModel: AddAppointmentViewModel = viewModel(),
    date: LocalDate = LocalDate.now(),
    goBack: () -> Unit = {},
    onAddEvent: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val resources = LocalResources.current
  // The reminders of this phone only show once the notifications are allowed
  val notificationsAllowed = rememberReminderNotificationsAllowed()

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = false,
    )
  }

  val currentOnAddEvent by rememberUpdatedState(onAddEvent)
  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        AddAppointmentEvent.Added -> {
          Toast.makeText(
                  context,
                  resources.getString(R.string.addAppointmentSuccess),
                  Toast.LENGTH_SHORT,
              )
              .show()
          currentOnAddEvent()
        }
      }
    }
  }

  Scaffold(
      topBar = {
        CancelTopBar(
            title = stringResource(R.string.addAppointmentTitle),
            titleTestTag = AddAppointmentTestTags.TITLE,
            onBackClick = goBack,
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
                    .padding(CAREGIVER_PADDING_MEDIUM)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL)) {
            Column(Modifier.weight(WEIGHT_ONE).testTag(AddAppointmentTestTags.TIME_FIELD)) {
              AppointmentFieldLabel(stringResource(R.string.addAppointmentTimeLabel))
              DisplayScrollableHourMinutePicker(
                  mode = HourMinutePickerMode.TIME,
                  hour = uiState.startTime.hour,
                  minute = uiState.startTime.minute,
                  onHourMinuteSelected = viewModel::setStartTime,
              )
            }

            Column(Modifier.weight(WEIGHT_ONE).testTag(AddAppointmentTestTags.DURATION_FIELD)) {
              AppointmentFieldLabel(stringResource(R.string.addAppointmentDurationLabel))
              DisplayScrollableHourMinutePicker(
                  mode = HourMinutePickerMode.DURATION,
                  hour = uiState.durationHourPart,
                  minute = uiState.durationMinutePart,
                  onHourMinuteSelected = viewModel::setDuration,
              )
            }
          }

          Column(Modifier.testTag(AddAppointmentTestTags.TITLE_FIELD)) {
            DisplayTextField(
                modifier = Modifier.height(TEXT_FIELD_DEFAULT),
                value = uiState.title,
                onValueChange = viewModel::setTitle,
                label = stringResource(R.string.addAppointmentTitleLabel),
                placeholder = stringResource(R.string.addAppointmentTitlePlaceholder),
                emptyErrorMessage = stringResource(R.string.addAppointmentErrorTitleEmpty),
                maxChar = MAX_CHAR_NAME,
                singleLine = true,
            )
          }

          Column(Modifier.testTag(AddAppointmentTestTags.NOTE_FIELD)) {
            DisplayTextField(
                modifier = Modifier.height(TEXT_FIELD_BIG),
                value = uiState.note,
                onValueChange = viewModel::setNote,
                label = stringResource(R.string.addAppointmentNoteLabel),
                placeholder = stringResource(R.string.addAppointmentNotePlaceholder),
                maxLines = MAX_LINE_DESCRIPTION,
                maxChar = MAX_CHAR_DESCRIPTION,
            )
          }

          DisplayLocation(
              savedPlaceNamesById = uiState.savedPlaceNamesById,
              state = uiState.location,
              onSavedPlaceClick = viewModel::selectPlace,
              onQueryChange = viewModel::setPlaceQuery,
              onSuggestionClick = viewModel::selectPlace,
              onRetrySearch = viewModel::retryPlaceSearch,
              searchFailedText = stringResource(R.string.addAppointmentLocationSearchFailed),
              noPlaceFoundText = stringResource(R.string.addAppointmentLocationNoPlaceFound),
          )

          Column(Modifier.testTag(AddAppointmentTestTags.ATTENDEES)) {
            DisplayPeoplePicker(
                options =
                    uiState.attendeeOptions.mapValues { (_, label) -> label.asString(resources) },
                selectedIds = uiState.selectedAttendeeIds,
                onToggle = viewModel::toggleAttendee,
                onAddPerson = null,
                title = stringResource(R.string.addAppointmentAttendeesTitle),
            )
          }

          DisplayAppointmentReminders(
              reminderMinutesBefore = uiState.reminders.minutesBefore,
              onRemove = viewModel::removeReminder,
              canAdd = uiState.reminders.canAdd,
              onAddClick = viewModel::openReminderDraft,
              notificationsOff = !notificationsAllowed,
              onOpenNotificationSettings = context::openNotificationSettings,
          )

          DisplayAppointmentRepeat(
              isRecurrent = uiState.repeat.isRecurrent,
              onRecurrentChange = { viewModel.setRecurrent(it, date) },
              unit = uiState.repeat.unit,
              onUnitSelected = viewModel::setRecurrenceUnit,
              every = uiState.repeat.every,
              onDecreaseEvery = viewModel::decreaseRecurrenceEvery,
              onIncreaseEvery = viewModel::increaseRecurrenceEvery,
              startDate = date,
              untilDate = uiState.repeat.untilDate,
              onNoEndDateChange = { viewModel.setNoEndDate(it, date) },
              onUntilDateChange = viewModel::setUntilDate,
          )
        }
      },
      bottomBar = {
        DisplayCaregiverButton(
            onClick = { viewModel.addAppointment(date) },
            enabled = uiState.canAdd,
            modifier =
                Modifier.navigationBarsPadding()
                    .padding(CAREGIVER_PADDING_MEDIUM)
                    .testTag(AddAppointmentTestTags.ADD_BUTTON),
            text = stringResource(R.string.addAppointmentAddButton),
            widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
        )
      },
  )
  uiState.reminders.draftMinutes?.let { draftMinutes ->
    AppointmentReminderPopup(
        draftMinutes = draftMinutes,
        isAlreadyAdded = uiState.reminders.isDraftAlreadyAdded,
        onIncrease = viewModel::increaseReminderDraft,
        onDecrease = viewModel::decreaseReminderDraft,
        onConfirm = viewModel::confirmReminderDraft,
        onDismiss = viewModel::dismissReminderDraft,
    )
  }
}

/**
 * The name shown above the time or duration picker.
 *
 * @param label the field name.
 */
@Composable
private fun AppointmentFieldLabel(label: String = "") {
  Text(
      modifier = Modifier.padding(bottom = CAREGIVER_PADDING_SMALL),
      text = label,
      color = MaterialTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.bodyMedium,
  )
}

/** Preview of [AddAppointmentScreen] in light mode. */
// Not restartable: the restart code that Compose generates adds branches the tests can't reach,
// which lowers the coverage. For the preview, this aspect doesn't matter.
@NonRestartableComposable
@Preview(showBackground = true, showSystemUi = true, name = "Add appointment light")
@Composable
internal fun AddAppointmentScreenPreview(
    viewModel: AddAppointmentViewModel = remember { AddAppointmentViewModel() },
) {
  AmberAppTheme(dynamicColor = false, darkTheme = false) {
    AddAppointmentScreen(viewModel = viewModel)
  }
}
