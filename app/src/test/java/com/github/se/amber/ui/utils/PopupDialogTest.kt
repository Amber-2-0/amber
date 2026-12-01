// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests [PopupDialog] for both roles: its frame, title, close button, content and action button are
 * displayed, its buttons call the caller's callbacks, and its action button can be locked.
 */
@RunWith(RobolectricTestRunner::class)
class PopupDialogTest {

  @get:Rule val composeTestRule = createComposeRule()

  private var dismissCount = 0
  private var actionCount = 0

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

  @Test
  fun patientPopupIsDisplayedAndItsButtonsWork() {
    setPopup(isPatient = true)
    assertPopupIsDisplayedAndItsButtonsWork()
  }

  @Test
  fun caregiverPopupIsDisplayedAndItsButtonsWork() {
    setPopup(isPatient = false)
    assertPopupIsDisplayedAndItsButtonsWork()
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
