// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.CLOSE_BUTTON
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DATE
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DIALOG
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DIVIDER
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.LOCATION
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.NOTES
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.REMINDERS
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.REPEATS
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.TIME
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.TITLE
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS_PATIENT
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.asString
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [AppointmentDetailsPopup]: the lines it shows for a patient and for a caregiver, the texts
 * used when an information is missing, the buttons that close it, and the French version.
 *
 * The popup is given a ViewModel that starts from a filled state, so these tests don't depend on
 * how an appointment is turned into that state.
 */
@RunWith(RobolectricTestRunner::class)
class AppointmentDetailsTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // Monday 30 November 2026, 10:00.
  private val start = LocalDateTime.of(2026, 11, 30, 10, 0)

  private val filledState =
      AppointmentDetailsUIState(
          title = "Dentist",
          start = start,
          end = start.plusMinutes(45),
          location = UiText.Dynamic("Rue du Lac 3"),
          notes = UiText.Dynamic("Bring the X-rays"),
          reminderMinutesBefore = listOf(24 * 60, 60),
      )

  private val resources
    get() = composeTestRule.activity.resources

  // Every part of the popup, in the order they are shown.
  private val allParts =
      listOf(
          DIALOG,
          TITLE,
          CLOSE_BUTTON,
          DATE,
          TIME,
          LOCATION,
          DIVIDER,
          NOTES,
          REMINDERS,
      )

  private fun setPopup(
      state: AppointmentDetailsUIState = filledState,
      isPatient: Boolean = true,
      onDismiss: () -> Unit = {},
  ) {
    // Built outside the composable: lint forbids constructing a ViewModel inside one.
    val viewModel = AppointmentDetailsViewModel(initialState = state)
    composeTestRule.setContent {
      AmberAppTheme {
        AppointmentDetailsPopup(isPatient = isPatient, onDismiss = onDismiss, viewModel = viewModel)
      }
    }
  }

  /** The date icon of the popup, whose size tells whether the patient or caregiver one is used. */
  private fun dateIcon(): SemanticsNodeInteraction =
      composeTestRule.onNodeWithContentDescription(
          resources.getString(R.string.appointmentDetailsDateIcon),
          useUnmergedTree = true,
      )

  /** The text [text] inside the line tagged [lineTag]. */
  private fun textInLine(lineTag: String, text: String): SemanticsNodeInteraction =
      composeTestRule.onNode(
          hasText(text) and hasAnyAncestor(hasTestTag(lineTag)),
          useUnmergedTree = true,
      )

  // ---------- Filled popup ----------

  @Test
  fun filledPatientPopupShowsEveryPartWithPatientIconsAndTheCloseButtonDismissesIt() {
    var dismissed = 0
    setPopup(isPatient = true, onDismiss = { dismissed++ })
    allParts.forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }
    // A patient gets the larger icons and the thicker divider.
    dateIcon().assertWidthIsEqualTo(PATIENT_ICON_SIZE)
    composeTestRule.onNodeWithTag(DIVIDER).assertHeightIsEqualTo(DIVIDER_THICKNESS_PATIENT)
    // One text per reminder.
    listOf(
            resources.getString(
                R.string.addAppointmentReminderBefore,
                resources.getQuantityString(R.plurals.addAppointmentReminderDays, 1, 1),
            ),
            resources.getString(
                R.string.addAppointmentReminderBefore,
                resources.getQuantityString(R.plurals.addAppointmentReminderHours, 1, 1),
            ),
        )
        .forEach { textInLine(REMINDERS, it).assertIsDisplayed() }
    // The date and the time are written from the start and the end.
    val locale = resources.configuration.locales[0]
    textInLine(DATE, appointmentDateText(start, locale)).assertIsDisplayed()
    textInLine(
            TIME,
            resources.getString(
                R.string.appointmentDetailsTime,
                appointmentClockText(start, locale),
                appointmentEndText(start, start.plusMinutes(45), locale),
            ),
        )
        .assertIsDisplayed()
    // The location and the note are known, so their lines don't say they are missing.
    textInLine(LOCATION, resources.getString(R.string.appointmentDetailsNoLocation))
        .assertDoesNotExist()
    textInLine(NOTES, resources.getString(R.string.appointmentDetailsNoNote)).assertDoesNotExist()
    // The close button dismisses the popup.
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    assertEquals(1, dismissed)
  }

  @Test
  fun filledCaregiverPopupShowsEveryPartWithCaregiverIconsAndTheCloseButtonDismissesIt() {
    var dismissed = 0
    setPopup(isPatient = false, onDismiss = { dismissed++ })
    allParts.forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }
    dateIcon().assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
    composeTestRule.onNodeWithTag(DIVIDER).assertHeightIsEqualTo(DIVIDER_THICKNESS)
    // The close button dismisses the popup.
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    assertEquals(1, dismissed)
  }

  // ---------- Missing information ----------

  @Test
  fun missingInformationIsSaid() {
    setPopup(
        AppointmentDetailsUIState(
            title = " ",
            start = null,
            end = null,
            location = null,
            notes = null,
            reminderMinutesBefore = emptyList(),
        )
    )
    composeTestRule
        .onNodeWithTag(TITLE)
        .assertTextEquals(resources.getString(R.string.appointmentDetailsNoTitle))
    listOf(
            DATE to R.string.appointmentDetailsNoDate,
            TIME to R.string.appointmentDetailsNoTime,
            LOCATION to R.string.appointmentDetailsNoLocation,
            NOTES to R.string.appointmentDetailsNoNote,
            REMINDERS to R.string.appointmentDetailsNoReminder,
        )
        .forEach { (lineTag, textRes) ->
          textInLine(lineTag, resources.getString(textRes)).assertIsDisplayed()
        }
  }

  @Test
  fun timeLineShowsTheStartAloneWhenTheEndIsUnknown() {
    setPopup(filledState.copy(end = null))
    textInLine(TIME, appointmentClockText(start, resources.configuration.locales[0]))
        .assertIsDisplayed()
  }

  // ---------- Defaults and preview ----------

  @Test
  fun popupAndLineWithoutParametersAreDisplayed() {
    composeTestRule.setContent {
      AmberAppTheme {
        AppointmentDetailsPopup()
        AppointmentDetailsLine()
      }
    }
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    // The date icon of the popup, and the one of the line without parameters.
    composeTestRule
        .onAllNodesWithContentDescription(resources.getString(R.string.appointmentDetailsDateIcon))
        .assertCountEquals(2)
  }

  @Test
  fun patientPreviewIsDisplayed() {
    composeTestRule.setContent { AppointmentDetailsPopupPreview() }
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
  }

  // ---------- Repeat ----------

  @Test
  fun aOneOffHasNoRepeatLine() {
    setPopup()
    composeTestRule.onNodeWithTag(REPEATS).assertDoesNotExist()
  }

  @Test
  fun aSeriesWithNoEndSaysHowOftenItRepeats() {
    val rhythm = recurrenceRhythm(RecurrenceUnit.WEEK, 2)
    setPopup(filledState.copy(repeatRhythm = rhythm))
    textInLine(
            REPEATS,
            resources.getString(R.string.appointmentDetailsRepeats, rhythm.asString(resources)),
        )
        .assertIsDisplayed()
  }

  @Test
  fun aSeriesWithAnEndSaysItsLastDay() {
    val rhythm = recurrenceRhythm(RecurrenceUnit.DAY, 1)
    val until = LocalDate.of(2027, 3, 1)
    setPopup(filledState.copy(repeatRhythm = rhythm, repeatUntil = until))
    textInLine(
            REPEATS,
            resources.getString(
                R.string.appointmentDetailsRepeatsUntil,
                rhythm.asString(resources),
                dayMonthYearText(until, resources.configuration.locales[0]),
            ),
        )
        .assertIsDisplayed()
  }

  // ---------- French ----------

  @Test
  @Config(qualifiers = "fr")
  fun dateAndMissingLocationAreWrittenInFrench() {
    setPopup(filledState.copy(location = null))
    textInLine(DATE, appointmentDateText(start, Locale.FRENCH)).assertIsDisplayed()
    textInLine(LOCATION, resources.getString(R.string.appointmentDetailsNoLocation))
        .assertIsDisplayed()
    // The texts shown differ from the English ones, so they are really translated.
    assertNotEquals(
        appointmentDateText(start, Locale.ENGLISH),
        appointmentDateText(start, resources.configuration.locales[0]),
    )
    assertNotEquals(
        englishResources().getString(R.string.appointmentDetailsNoLocation),
        resources.getString(R.string.appointmentDetailsNoLocation),
    )
  }

  /** The resources of the app in English, whatever the language of the test. */
  private fun englishResources(): Resources {
    val english = Configuration(resources.configuration).apply { setLocale(Locale.ENGLISH) }
    return composeTestRule.activity.createConfigurationContext(english).resources
  }
}
