// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.R
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.CLOSE_BUTTON
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DATE
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DIALOG
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DIVIDER
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.DONE_BUTTON
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.LOCATION
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.NOTES
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.REMINDERS
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.TIME
import com.github.se.amber.ui.calendar.AppointmentDetailsTestTags.TITLE
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.UiText
import java.time.LocalDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [AppointmentDetailsPopup]: the lines it shows, the texts used when an information is
 * missing, the buttons that close it, and the French version.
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
          reminders =
              listOf(
                  UiText.Plural(R.plurals.appointmentDetailsReminderDays, 1),
                  UiText.Plural(R.plurals.appointmentDetailsReminderHours, 1),
              ),
      )

  private val resources
    get() = composeTestRule.activity.resources

  private fun setPopup(state: AppointmentDetailsUIState = filledState, onDismiss: () -> Unit = {}) {
    // Built outside the composable: lint forbids constructing a ViewModel inside one.
    val viewModel = AppointmentDetailsViewModel(initialState = state)
    composeTestRule.setContent {
      AmberAppTheme { AppointmentDetailsPopup(onDismiss = onDismiss, viewModel = viewModel) }
    }
  }

  /** The text [text] inside the line tagged [lineTag]. */
  private fun textInLine(lineTag: String, text: String): SemanticsNodeInteraction =
      composeTestRule.onNode(
          hasText(text) and hasAnyAncestor(hasTestTag(lineTag)),
          useUnmergedTree = true,
      )

  // ---------- Display ----------

  // The display checks of the popup are grouped in one test.
  @Test
  fun everyPartOfThePopupIsDisplayed() {
    setPopup()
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
            DONE_BUTTON,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }
  }

  @Test
  fun everyReminderHasItsOwnText() {
    setPopup()
    listOf(
            resources.getQuantityString(R.plurals.appointmentDetailsReminderDays, 1, 1),
            resources.getQuantityString(R.plurals.appointmentDetailsReminderHours, 1, 1),
        )
        .forEach { textInLine(REMINDERS, it).assertIsDisplayed() }
  }

  // ---------- Missing information ----------

  @Test
  fun titleIsEventWhenTheTitleIsBlank() {
    setPopup(filledState.copy(title = " "))
    composeTestRule
        .onNodeWithTag(TITLE)
        .assertTextEquals(resources.getString(R.string.appointmentDetailsNoTitle))
  }

  @Test
  fun dateLineSaysThereIsNoDate() {
    setPopup(filledState.copy(start = null, end = null))
    textInLine(DATE, resources.getString(R.string.appointmentDetailsNoDate)).assertIsDisplayed()
  }

  @Test
  fun timeLineSaysThereIsNoTime() {
    setPopup(filledState.copy(start = null, end = null))
    textInLine(TIME, resources.getString(R.string.appointmentDetailsNoTime)).assertIsDisplayed()
  }

  @Test
  fun timeLineShowsTheStartAloneWhenTheEndIsUnknown() {
    setPopup(filledState.copy(end = null))
    textInLine(TIME, appointmentClockText(start, resources.configuration.locales[0]))
        .assertIsDisplayed()
  }

  @Test
  fun locationLineSaysThereIsNoLocation() {
    setPopup(filledState.copy(location = null))
    textInLine(LOCATION, resources.getString(R.string.appointmentDetailsNoLocation))
        .assertIsDisplayed()
  }

  @Test
  fun notesLineSaysThereIsNoNote() {
    setPopup(filledState.copy(notes = null))
    textInLine(NOTES, resources.getString(R.string.appointmentDetailsNoNote)).assertIsDisplayed()
  }

  @Test
  fun remindersLineSaysThereIsNoReminder() {
    setPopup(filledState.copy(reminders = emptyList()))
    textInLine(REMINDERS, resources.getString(R.string.appointmentDetailsNoReminder))
        .assertIsDisplayed()
  }

  // ---------- Closing ----------

  @Test
  fun closeButtonDismissesThePopup() {
    var dismissed = 0
    setPopup(onDismiss = { dismissed++ })
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    assertEquals(1, dismissed)
  }

  @Test
  fun doneButtonDismissesThePopup() {
    var dismissed = 0
    setPopup(onDismiss = { dismissed++ })
    composeTestRule.onNodeWithTag(DONE_BUTTON).performClick()
    assertEquals(1, dismissed)
  }

  // ---------- French ----------

  @Test
  @Config(qualifiers = "fr")
  fun dateIsWrittenInFrench() {
    setPopup()
    textInLine(DATE, appointmentDateText(start, Locale.FRENCH)).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun missingLocationIsSaidInFrench() {
    setPopup(filledState.copy(location = null))
    textInLine(LOCATION, "Aucun lieu indiqué").assertIsDisplayed()
  }
}
