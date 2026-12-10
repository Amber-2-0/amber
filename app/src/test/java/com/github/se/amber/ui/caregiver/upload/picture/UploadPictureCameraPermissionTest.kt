// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.picture

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreen
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureUIState
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.media.CameraPermissionTestTags
import com.github.se.amber.ui.media.answerPopup
import com.github.se.amber.ui.media.clearCameraAsked
import com.github.se.amber.ui.media.denyCamera
import com.github.se.amber.ui.media.grantCamera
import com.github.se.amber.ui.media.lastRequest
import com.github.se.amber.ui.utils.hasAskedPermission
import com.github.se.amber.ui.utils.markPermissionAsked
import io.mockk.every
import io.mockk.mockk
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Tests the camera permission popups of [UploadPictureScreen]: consent before Android asks, the
 * settings popup after two refusals, and forwarding the system answer to the ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
class UploadPictureCameraPermissionTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var viewModel: UploadPictureViewModel
  private val state = MutableStateFlow(UploadPictureUIState())

  @Before
  fun setUp() {
    viewModel = mockk(relaxed = true)
    state.value = UploadPictureUIState()
    every { viewModel.uiState } returns state
    every { viewModel.involvedOptions } returns MutableStateFlow(emptyMap())
    every { viewModel.placeOptions } returns MutableStateFlow(emptyMap())
    every { viewModel.events } returns emptyFlow()
    every { viewModel.cameraRequests } returns emptyFlow()
    clearCameraAsked()
  }

  @After
  fun tearDown() {
    unmockkAll()
    clearCameraAsked()
  }

  private fun launchScreen() {
    composeTestRule.setContent { UploadPictureScreen(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  private fun clickTakePicture() {
    composeTestRule.onNodeWithTag(UploadPictureScreenTestTags.TAKE_PICTURE).performClick()
    composeTestRule.waitForIdle()
  }

  private fun understandConsent() {
    state.value = UploadPictureUIState(isCameraConsentOpen = true)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    composeTestRule.waitForIdle()
  }

  private fun lastRequest() = composeTestRule.activity.lastRequest()

  private fun answerPopup(result: Int) =
      composeTestRule.answerPopup(composeTestRule.activity, result)

  @Test
  fun clickingTakePicture_forwardsWhetherAndroidWillAsk() {
    launchScreen()
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = false, androidWillAsk = true) }
    assertNull(lastRequest())

    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = false, androidWillAsk = false) }
  }

  @Test
  fun clickingTakePicture_whenTheCameraIsGranted_tellsTheViewModelAndDoesNotAskAndroid() {
    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    grantCamera()
    launchScreen()
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = true, any()) }
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    assertNull(lastRequest())
  }

  @Test
  fun consentPopup_closeThenUnderstoodAsksAndroid() {
    state.value = UploadPictureUIState(isCameraConsentOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_TEXT_FIRST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_TEXT_SECOND).assertIsDisplayed()

    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_CLOSE).performClick()
    verify(exactly = 1) { viewModel.dismissCameraConsent() }
    assertNull(lastRequest())

    // Mock state keeps the popup open, so Got it can run without launching again.
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    composeTestRule.waitForIdle()
    verify(exactly = 2) { viewModel.dismissCameraConsent() }
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    assertEquals(Manifest.permission.CAMERA, lastRequest().requestedPermissions.single())
  }

  @Test
  fun androidPopup_grantThenRefuse_forwardsResultsAndClearsAskedOnGrant() {
    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    launchScreen()
    understandConsent()
    answerPopup(PackageManager.PERMISSION_GRANTED)
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    verify(exactly = 1) { viewModel.onCameraPermissionResult(granted = true, any()) }

    // Granting in the fake popup also grants CAMERA; take it back so a second ask can refuse.
    denyCamera()
    understandConsent()
    answerPopup(PackageManager.PERMISSION_DENIED)
    verify(exactly = 1) { viewModel.onCameraPermissionResult(granted = false, any()) }
  }

  @Test
  fun dismissingAndroidPopupWithoutRationale_doesNotMarkAsked() {
    launchScreen()
    understandConsent()
    answerPopup(PackageManager.PERMISSION_DENIED)
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    verify { viewModel.onCameraPermissionResult(granted = false, canAskAgain = true) }
  }

  @Test
  fun settingsPopup_closeThenOpenSettings() {
    state.value = UploadPictureUIState(isCameraSettingsOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_TEXT_FIRST).assertIsDisplayed()

    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_CLOSE).performClick()
    verify(exactly = 1) { viewModel.dismissCameraSettings() }
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivity)

    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_ACTION).performClick()
    verify(exactly = 2) { viewModel.dismissCameraSettings() }
    assertEquals(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        shadowOf(composeTestRule.activity).nextStartedActivity.action,
    )
  }
}
