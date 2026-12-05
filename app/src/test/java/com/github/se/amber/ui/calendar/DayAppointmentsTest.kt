// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import com.github.se.amber.R
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.ADD_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.BOTTOM_CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DATE
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DIALOG
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.TITLE
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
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

  // The font size the date should have, read inside the composition from calendarTitleTextStyle.
  private var expectedDateFontSize: TextUnit = TextUnit.Unspecified

  private fun launch(
      isPatient: Boolean = true,
      onDismiss: () -> Unit = {},
      onAddAppointmentClick: () -> Unit = {},
  ) {
    // Created here, not in setContent: a ViewModel must not be constructed in a composable.
    val viewModel = DayAppointmentsViewModel()
    composeTestRule.setContent {
      AmberAppTheme {
        expectedDateFontSize = calendarTitleTextStyle(isPatient).fontSize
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

  /**
   * Checks what both roles see: the popup, the close button, the title "Event on" and the date of
   * the popup. The day given to the popup (4 December 2026) is not today, so a popup stuck on today
   * fails. The texts come from the string resource and from [dayMonthYearText] in the language of
   * the configuration, so that nothing depends on English.
   */
  private fun assertTheCommonPartsAreShown() {
    val locale = composeTestRule.activity.resources.configuration.locales[0]
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TITLE)
        .assertIsDisplayed()
        .assertTextEquals(composeTestRule.activity.getString(R.string.dayAppointmentsTitle))
    composeTestRule
        .onNodeWithTag(DATE)
        .assertIsDisplayed()
        .assertTextEquals(dayMonthYearText(day, locale))
  }

  // The display checks of one configuration are grouped in one test, to launch the popup once.
  // The size of the close icon shows whether isPatient reaches PopupDialog.
  @Test
  fun displaysThePopupOfACaregiver() {
    launch(isPatient = false)
    assertTheCommonPartsAreShown()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).assertDoesNotExist()
    assertEquals(expectedDateFontSize, dateFontSize())
    composeTestRule
        .onNodeWithTag(CLOSE_BUTTON, useUnmergedTree = true)
        .onChild()
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
  }

  @Test
  fun displaysThePopupOfAPatient() {
    launch(isPatient = true)
    assertTheCommonPartsAreShown()
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertDoesNotExist()
    assertEquals(expectedDateFontSize, dateFontSize())
    composeTestRule
        .onNodeWithTag(CLOSE_BUTTON, useUnmergedTree = true)
        .onChild()
        .assertWidthIsEqualTo(PATIENT_ICON_SIZE)
  }

  // ---------- buttons: each click needs a popup of its own ----------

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
  fun displaysThePopupWithTheDefaultParametersAndKeepsItOnClose() {
    // No ViewModel given: the popup gets it from the activity. Patient by default: no add button,
    // but the bottom close button.
    composeTestRule.setContent { AmberAppTheme { DayAppointmentsPopup() } }
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BOTTOM_CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertDoesNotExist()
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
