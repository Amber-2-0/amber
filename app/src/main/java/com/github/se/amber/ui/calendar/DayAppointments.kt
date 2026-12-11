// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentWindow
import com.github.se.amber.data.appointment.UserAppointmentsObserver
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialog
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal object DayAppointmentsTestTags {
  const val DIALOG = "day_appointments_dialog"
  const val TITLE = "day_appointments_title"
  const val DATE = "day_appointments_date"
  const val CLOSE_BUTTON = "day_appointments_close_button"
  const val ADD_BUTTON = "day_appointments_add_button"
  const val LOADING = "day_appointments_loading"
  const val EMPTY_MESSAGE = "day_appointments_empty_message"
  const val ADD_HINT = "day_appointments_add_hint"
  const val ERROR_MESSAGE = "day_appointments_error_message"
  const val RETRY_BUTTON = "day_appointments_retry_button"

  fun appointment(index: Int = 0) = "day_appointments_appointment_$index"

  /** The divider above the appointment at [index]: the first appointment has none. */
  fun divider(index: Int = 1) = "day_appointments_divider_$index"
}

/**
 * A popup for one day of the calendar: a small "Event on" at the top left, the day, month and year
 * under it in larger text, then every appointment of that day, one under the other with a thin line
 * between them, sorted by start. Each appointment shows its title and its start and end times. A
 * caregiver gets a button to add an appointment on that day, as wide as the popup, at its bottom. A
 * patient can't add an appointment, so the patient's popup has no button.
 *
 * The appointments are watched while the popup is shown, so a change made by another member shows
 * up live. A small spinner is shown while they load. A day without appointments says so, and a
 * caregiver is told that the button adds one. A loading error replaces the list, with a button to
 * load the day again.
 *
 * @param viewModel the ViewModel watching the appointments of [date].
 * @param date the day clicked on the calendar.
 * @param onDismiss called by the close icon and the system dismissal.
 * @param onAddAppointmentClick called by the add button, to add an appointment on [date].
 * @param onAppointmentClick called with the appointment that is clicked.
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. A patient can't
 *   add an appointment, so the add button is hidden, and the texts are larger.
 */
@Composable
fun DayAppointmentsPopup(
    viewModel: DayAppointmentsViewModel = viewModel(),
    date: LocalDate = LocalDate.now(),
    onDismiss: () -> Unit = {},
    onAddAppointmentClick: () -> Unit = {},
    onAppointmentClick: (Appointment) -> Unit = {},
    isPatient: Boolean = true,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  // The app language decides how the day and the times are written.
  val locale = LocalConfiguration.current.locales[0]

  // Watched while the popup is shown, and watched again when it shows another day.
  DisposableEffect(viewModel, date, isPatient) {
    viewModel.loadAppointments(date, isPatient)
    onDispose { viewModel.stopLoading() }
  }

  PopupDialog(
      isPatient = isPatient,
      onDismiss = onDismiss,
      // A patient can't add an appointment: a blank text hides the bottom button.
      actionText = if (isPatient) "" else stringResource(R.string.dayAppointmentsAdd),
      onAction = onAddAppointmentClick,
      actionWidthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
      dialogTestTag = DayAppointmentsTestTags.DIALOG,
      dismissTestTag = DayAppointmentsTestTags.CLOSE_BUTTON,
      actionTestTag = DayAppointmentsTestTags.ADD_BUTTON,
      header = {
        Column {
          Text(
              text = stringResource(R.string.dayAppointmentsTitle),
              modifier = Modifier.testTag(DayAppointmentsTestTags.TITLE),
              color = MaterialTheme.colorScheme.primary,
              style = calendarBodyTextStyle(isPatient),
          )
          Text(
              text = dayMonthYearText(date, locale),
              modifier = Modifier.testTag(DayAppointmentsTestTags.DATE),
              color = MaterialTheme.colorScheme.primary,
              // Larger for a patient, like the month title of the calendar.
              style = calendarTitleTextStyle(isPatient),
          )
        }
      },
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM)) {
      val errorMsgRes = uiState.errorMsgRes
      when {
        // A small spinner: a day still loading must not be read as a day without appointments.
        uiState.isLoading ->
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
              CircularProgressIndicator(
                  modifier =
                      Modifier.size(calendarIconSize(isPatient))
                          .testTag(DayAppointmentsTestTags.LOADING),
                  color = MaterialTheme.colorScheme.primary,
              )
            }
        errorMsgRes != null -> {
          DayAppointmentsMessage(
              text = stringResource(errorMsgRes),
              color = MaterialTheme.colorScheme.error,
              isPatient = isPatient,
              testTag = DayAppointmentsTestTags.ERROR_MESSAGE,
          )
          // Loads the day again, as when the popup opens, without having to close it.
          val retryText = stringResource(R.string.dayAppointmentsRetry)
          val retry = { viewModel.loadAppointments(date, isPatient) }
          val retryModifier = Modifier.align(Alignment.CenterHorizontally)
          if (isPatient) {
            DisplayPatientButton(
                modifier = retryModifier,
                text = retryText,
                onClick = retry,
                testTag = DayAppointmentsTestTags.RETRY_BUTTON,
            )
          } else {
            DisplayCaregiverButton(
                modifier = retryModifier,
                text = retryText,
                onClick = retry,
                buttonTestTag = DayAppointmentsTestTags.RETRY_BUTTON,
            )
          }
        }
        uiState.appointments.isEmpty() -> {
          DayAppointmentsMessage(
              text = stringResource(R.string.dayAppointmentsEmpty),
              color = MaterialTheme.colorScheme.onSurface,
              isPatient = isPatient,
              testTag = DayAppointmentsTestTags.EMPTY_MESSAGE,
          )
          // Only a caregiver has the add button that the hint is about.
          if (!isPatient) {
            DisplayInformation(
                modifier = Modifier.testTag(DayAppointmentsTestTags.ADD_HINT),
                sentences = listOf(stringResource(R.string.dayAppointmentsAddHint)),
                style = calendarBodyTextStyle(isPatient),
            )
          }
        }
        else ->
            Column {
              uiState.appointments.forEachIndexed { index, item ->
                // A thin line between two appointments, none above the first one.
                if (index > 0) {
                  HorizontalDivider(
                      modifier = Modifier.testTag(DayAppointmentsTestTags.divider(index)),
                      thickness = DIVIDER_THICKNESS,
                      color = MaterialTheme.colorScheme.outlineVariant,
                  )
                }
                DayAppointmentLine(
                    item = item,
                    day = date,
                    locale = locale,
                    onClick = { onAppointmentClick(item.appointment) },
                    isPatient = isPatient,
                    testTag = DayAppointmentsTestTags.appointment(index),
                )
              }
            }
      }
    }
  }
}

/**
 * One appointment of the popup, clickable on the whole width of the popup: its title in bold, then
 * its start and end times. A time that isn't on [day] is written with its day, for an appointment
 * starting the day before or ending the day after.
 *
 * @param item the appointment to show.
 * @param day the day of the popup.
 * @param locale the app language.
 * @param onClick called when the appointment is clicked.
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. A patient gets
 *   larger texts and more space around them.
 * @param testTag the test tag of the appointment.
 */
@Composable
// Like the other helpers of the calendar: without it, the coverage of its parameters is too low.
@NonRestartableComposable
internal fun DayAppointmentLine(
    item: DayAppointmentItem = DayAppointmentItem(),
    day: LocalDate = item.start.toLocalDate(),
    locale: Locale = Locale.getDefault(),
    onClick: () -> Unit = {},
    isPatient: Boolean = true,
    testTag: String = "",
) {
  Column(
      modifier =
          Modifier.testTag(testTag)
              .fillMaxWidth()
              .clickable(role = Role.Button, onClick = onClick)
              .padding(vertical = if (isPatient) PATIENT_PADDING_SMALL else CAREGIVER_PADDING_SMALL)
  ) {
    Text(
        text = item.appointment.title,
        // Bold, so that the title stands out from the times under it.
        style = calendarBodyTextStyle(isPatient).copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text =
            stringResource(
                R.string.dayAppointmentsTime,
                appointmentTimeOnDayText(item.start, day, locale),
                appointmentTimeOnDayText(item.end, day, locale),
            ),
        style = calendarBodyTextStyle(isPatient),
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

/**
 * A centered sentence in place of the list: the day has no appointment, or they can't be loaded.
 *
 * @param text the sentence.
 * @param color the color of the sentence.
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient. A patient gets a
 *   larger text.
 * @param testTag the test tag of the sentence.
 */
@Composable
// Like the other helpers of the calendar: without it, the coverage of its parameters is too low.
@NonRestartableComposable
internal fun DayAppointmentsMessage(
    text: String = "",
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    isPatient: Boolean = true,
    testTag: String = "",
) {
  Text(
      text = text,
      style = calendarBodyTextStyle(isPatient),
      color = color,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().testTag(testTag),
  )
}

/** Two appointments of today for the preview, at 10:00 and 14:30, in the phone's time zone. */
private fun previewAppointments(): List<Appointment> {
  val today = LocalDate.now().atStartOfDay(ZoneId.systemDefault())
  return listOf(
      Appointment(
          id = "dentist",
          title = "Dentist",
          startAt = today.plusHours(10).toInstant().toEpochMilli(),
          durationMinutes = 45,
      ),
      Appointment(
          id = "physio",
          title = "Physio",
          startAt = today.plusHours(14).plusMinutes(30).toInstant().toEpochMilli(),
      ),
  )
}

/** Gives the preview appointments without any repository, so the preview never uses Firebase. */
private object PreviewAppointmentsObserver : UserAppointmentsObserver() {
  override fun observeUserAppointments(
      isPatient: Boolean,
      windows: Flow<AppointmentWindow>,
  ): Flow<Result<List<Appointment>>> = flowOf(Result.success(previewAppointments()))
}

private val previewDayAppointmentsViewModel =
    DayAppointmentsViewModel(
        appointmentsObserver = PreviewAppointmentsObserver,
        initialState =
            DayAppointmentsUIState(
                appointments = previewAppointments().map { dayAppointmentItem(it) },
                isLoading = false,
            ),
    )

/** Preview of the popup of a caregiver on today, with two appointments. */
@Preview(showBackground = true)
@Composable
internal fun DayAppointmentsPopupPreview() {
  AmberAppTheme {
    DayAppointmentsPopup(viewModel = previewDayAppointmentsViewModel, isPatient = false)
  }
}
