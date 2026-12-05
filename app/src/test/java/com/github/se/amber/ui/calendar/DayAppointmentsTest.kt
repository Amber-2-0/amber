// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.ADD_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.BOTTOM_CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DATE
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DIALOG
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.TITLE
import com.github.se.amber.ui.theme.AmberAppTheme
import java.time.LocalDate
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

  /**
   * Where the text of the node tagged [tag] is drawn, without the padding around it: the inner
   * coordinates of its layout, as opposed to the bounds of its test tag, which include the padding.
   */
  private fun textBoundsOf(tag: String): Rect =
      composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().layoutInfo.coordinates.boundsInRoot()

  // The date is moved up into the padding under the title. If PopupDialog or the title helper
  // changed their spacing, it could end up on the title: this test then fails.
  @Test
  fun dateIsDrawnUnderTheTitleText() {
    launch()
    val titleBottom = textBoundsOf(TITLE).bottom
    val dateTop = textBoundsOf(DATE).top
    assertTrue(
        "The date (top at $dateTop px) overlaps the title (bottom at $titleBottom px)",
        dateTop >= titleBottom,
    )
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
