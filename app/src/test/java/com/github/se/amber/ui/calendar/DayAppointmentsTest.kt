// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.ADD_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.BOTTOM_CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DATE
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DIALOG
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.TITLE
import com.github.se.amber.ui.theme.AmberAppTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests [DayAppointmentsPopup]: what it shows to a caregiver (the add button, no bottom close
 * button) and to a patient (the bottom close button, no add button), and what its buttons call.
 */
@RunWith(RobolectricTestRunner::class)
class DayAppointmentsTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val day = LocalDate.of(2026, 12, 4)

  private fun launch(
      isPatient: Boolean = true,
      onDismiss: () -> Unit = {},
      onAddAppointmentClick: () -> Unit = {},
  ) {
    // Created here, not in setContent: a ViewModel must not be constructed in a composable.
    val viewModel = DayAppointmentsViewModel()
    composeTestRule.setContent {
      AmberAppTheme {
        DayAppointmentsPopup(
            viewModel = viewModel,
            date = day,
            onDismiss = onDismiss,
            onAddAppointmentClick = onAddAppointmentClick,
            isPatient = isPatient,
        )
      }
    }
  }

  // The display checks of one configuration are grouped in one test, to launch the popup once.
  @Test
  fun displaysThePopupWithItsAddButtonForACaregiver() {
    launch(isPatient = false)
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).assertDoesNotExist()
  }

  @Test
  fun displaysThePopupWithItsBottomCloseButtonForAPatient() {
    launch(isPatient = true)
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DATE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertDoesNotExist()
  }

  // ---------- size of the date ----------

  // The font size the date should have, read inside the composition from calendarTitleTextStyle.
  private var expectedDateFontSize: TextUnit = TextUnit.Unspecified

  private fun launchAndReadTheExpectedDateSize(isPatient: Boolean) {
    val viewModel = DayAppointmentsViewModel()
    composeTestRule.setContent {
      AmberAppTheme {
        expectedDateFontSize = calendarTitleTextStyle(isPatient).fontSize
        DayAppointmentsPopup(viewModel = viewModel, date = day, isPatient = isPatient)
      }
    }
  }

  /** The font size the date is drawn with. */
  private fun dateFontSize(): TextUnit {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(DATE)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style.fontSize
  }

  @Test
  fun dateOfAPatientUsesThePatientTitleSize() {
    launchAndReadTheExpectedDateSize(isPatient = true)
    assertEquals(expectedDateFontSize, dateFontSize())
  }

  @Test
  fun dateOfACaregiverUsesTheCaregiverTitleSize() {
    launchAndReadTheExpectedDateSize(isPatient = false)
    assertEquals(expectedDateFontSize, dateFontSize())
  }

  @Test
  fun addButtonCallsOnAddAppointmentClick() {
    var clicked = false
    launch(isPatient = false, onAddAppointmentClick = { clicked = true })
    composeTestRule.onNodeWithTag(ADD_BUTTON).performClick()
    assertTrue(clicked)
  }

  @Test
  fun bottomCloseButtonOfAPatientCallsOnDismiss() {
    var dismissed = false
    launch(isPatient = true, onDismiss = { dismissed = true })
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).performClick()
    assertTrue(dismissed)
  }

  @Test
  fun closeButtonCallsOnDismiss() {
    var dismissed = false
    launch(onDismiss = { dismissed = true })
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    assertTrue(dismissed)
  }

  // ---------- default parameters ----------

  @Test
  fun displaysThePopupWithTheDefaultParameters() {
    // No ViewModel given: the popup gets it from the activity. Patient by default: no add button,
    // but the bottom close button.
    composeTestRule.setContent { AmberAppTheme { DayAppointmentsPopup() } }
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertDoesNotExist()
  }

  @Test
  fun closingThePopupWithTheDefaultOnDismissKeepsItShown() {
    composeTestRule.setContent { AmberAppTheme { DayAppointmentsPopup() } }
    // The default onDismiss does nothing, so the popup stays.
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
  }

  @Test
  fun addButtonWithTheDefaultCallbackKeepsThePopupShown() {
    composeTestRule.setContent { AmberAppTheme { DayAppointmentsPopup(isPatient = false) } }
    // The default onAddAppointmentClick does nothing, so the popup stays.
    composeTestRule.onNodeWithTag(ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
  }

  @Test
  fun previewDisplaysThePopup() {
    composeTestRule.setContent { DayAppointmentsPopupPreview() }
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
  }
}
