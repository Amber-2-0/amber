// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.PermissionInfoDialog
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the shared camera permission consent and settings popups. */
@RunWith(RobolectricTestRunner::class)
class CameraPermissionDialogsTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun consentAndSettingsDialogsShowCopyAndInvokeCallbacks() {
    var showConsent by mutableStateOf(true)
    var showSettings by mutableStateOf(false)
    var consentAction = 0
    var openSettings = 0

    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        CameraConsentDialog(
            isOpen = showConsent,
            onAction = {
              consentAction++
              showConsent = false
              showSettings = true
            },
        )
        CameraSettingsDialog(
            isOpen = showSettings,
            onOpenSettings = { openSettings++ },
        )
      }
    }

    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.cameraPermissionConsentTextFirst)
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.cameraPermissionConsentTextSecond)
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    assertEquals(1, consentAction)

    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.cameraPermissionSettingsTextFirst)
        )
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_ACTION).performClick()
    assertEquals(1, openSettings)

    showSettings = false
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertDoesNotExist()
  }

  @Test
  fun permissionInfoDialog_defaultParametersCoverUnusedBranches() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        // Closed by default: early return, still exercises the default-parameter bridges.
        PermissionInfoDialog()
        PermissionInfoDialog(
            isOpen = true,
            firstTextRes = R.string.cameraPermissionConsentTextFirst,
            secondTextRes = R.string.cameraPermissionConsentTextSecond,
        )
      }
    }
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.cameraPermissionConsentTextFirst)
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(
            composeTestRule.activity.getString(R.string.cameraPermissionConsentTextSecond)
        )
        .assertIsDisplayed()
  }

  @Test
  fun consentDialogPreview_displaysTheConsentPopup() {
    composeTestRule.setContent { CameraConsentDialogPreview() }
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_DIALOG).assertIsDisplayed()
  }

  @Test
  fun settingsDialogPreview_displaysTheSettingsPopup() {
    composeTestRule.setContent { CameraSettingsDialogPreview() }
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertIsDisplayed()
  }
}
