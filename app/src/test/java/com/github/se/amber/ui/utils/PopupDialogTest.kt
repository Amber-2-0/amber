// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests [PopupDialog] for both roles: its frame, title, close button, content and action button are
 * displayed, its buttons call the caller's callbacks, and its action button can be locked. Each
 * role is also checked on what really differs between them: the title text size, the close icon
 * size and the helper drawing the action button.
 */
@RunWith(RobolectricTestRunner::class)
class PopupDialogTest {

  @get:Rule val composeTestRule = createComposeRule()

  private var dismissCount = 0
  private var actionCount = 0

  // Read from the theme while the popup is shown, so the tests follow the typography of the app.
  private var patientTitleSize = TextUnit.Unspecified
  private var caregiverTitleSize = TextUnit.Unspecified

  @Before
  fun setUp() {
    dismissCount = 0
    actionCount = 0
  }

  /**
   * Shows the popup. The patient popup is shown through the default value of `isPatient`, so the
   * default is covered too.
   */
  private fun setPopup(isPatient: Boolean = true, actionEnabled: Boolean = true) {
    composeTestRule.setContent {
      AmberAppTheme {
        patientTitleSize = MaterialTheme.typography.headlineLarge.fontSize
        caregiverTitleSize = MaterialTheme.typography.headlineSmall.fontSize
        val content: @Composable () -> Unit = {
          Text(text = CONTENT_TEXT, modifier = Modifier.testTag(CONTENT_TAG))
        }
        if (isPatient) {
          PopupDialog(
              title = TITLE_TEXT,
              onDismiss = { dismissCount++ },
              actionText = ACTION_TEXT,
              onAction = { actionCount++ },
              actionEnabled = actionEnabled,
              dialogTestTag = DIALOG_TAG,
              titleTestTag = TITLE_TAG,
              dismissTestTag = DISMISS_TAG,
              actionTestTag = ACTION_TAG,
              content = content,
          )
        } else {
          PopupDialog(
              isPatient = false,
              title = TITLE_TEXT,
              onDismiss = { dismissCount++ },
              actionText = ACTION_TEXT,
              onAction = { actionCount++ },
              actionEnabled = actionEnabled,
              dialogTestTag = DIALOG_TAG,
              titleTestTag = TITLE_TAG,
              dismissTestTag = DISMISS_TAG,
              actionTestTag = ACTION_TAG,
              content = content,
          )
        }
      }
    }
  }

  /** Checks everything the popup shows, then that its two buttons call the caller's callbacks. */
  private fun assertPopupIsDisplayedAndItsButtonsWork() {
    composeTestRule.onNodeWithTag(DIALOG_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TITLE_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DISMISS_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CONTENT_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsDisplayed()

    composeTestRule.onNodeWithTag(DISMISS_TAG).performClick()
    assertEquals(1, dismissCount)

    composeTestRule.onNodeWithTag(ACTION_TAG).performClick()
    assertEquals(1, actionCount)
  }

  /** Font size of the title, read from its text layout. */
  private fun titleFontSize(): TextUnit {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(TITLE_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(layouts)
    return layouts.first().layoutInput.style.fontSize
  }

  /** The close icon, inside the close button. */
  private fun closeIcon() =
      composeTestRule.onNode(hasParent(hasTestTag(DISMISS_TAG)), useUnmergedTree = true)

  /** Text drawn only by [com.github.se.amber.ui.caregiver.DisplayCaregiverButton]. */
  private fun caregiverButtonText() =
      composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)

  @Test
  fun patientPopupIsDisplayedAndItsButtonsWork() {
    setPopup(isPatient = true)
    assertPopupIsDisplayedAndItsButtonsWork()

    assertEquals(patientTitleSize, titleFontSize())
    closeIcon().assertWidthIsEqualTo(PATIENT_ICON_SIZE)
    caregiverButtonText().assertDoesNotExist()
  }

  @Test
  fun caregiverPopupIsDisplayedAndItsButtonsWork() {
    setPopup(isPatient = false)
    assertPopupIsDisplayedAndItsButtonsWork()

    assertEquals(caregiverTitleSize, titleFontSize())
    closeIcon().assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
    caregiverButtonText().assertExists()
  }

  @Test
  fun patientActionIsLockedWhenNotEnabled() {
    setPopup(isPatient = true, actionEnabled = false)
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsNotEnabled()
  }

  @Test
  fun caregiverActionIsLockedWhenNotEnabled() {
    setPopup(isPatient = false, actionEnabled = false)
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsNotEnabled()
  }

  private companion object {
    const val DIALOG_TAG = "popup_dialog_test_dialog"
    const val TITLE_TAG = "popup_dialog_test_title"
    const val DISMISS_TAG = "popup_dialog_test_dismiss"
    const val CONTENT_TAG = "popup_dialog_test_content"
    const val ACTION_TAG = "popup_dialog_test_action"
    const val TITLE_TEXT = "Title"
    const val CONTENT_TEXT = "Content"
    const val ACTION_TEXT = "Action"
  }
}
