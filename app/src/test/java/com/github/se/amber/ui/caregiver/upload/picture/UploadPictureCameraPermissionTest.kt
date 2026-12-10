// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.picture

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityCompat
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreen
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureUIState
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.media.CameraPermissionTestTags
import com.github.se.amber.ui.media.clearCameraAsked
import com.github.se.amber.ui.media.markCameraAsked
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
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
    ApplicationProvider.getApplicationContext<Application>().clearCameraAsked()
  }

  @After
  fun tearDown() {
    unmockkAll()
    ApplicationProvider.getApplicationContext<Application>().clearCameraAsked()
  }

  private fun launchScreen() {
    composeTestRule.setContent { UploadPictureScreen(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  private fun clickTakePicture() {
    composeTestRule.onNodeWithTag(UploadPictureScreenTestTags.TAKE_PICTURE).performClick()
    composeTestRule.waitForIdle()
  }

  private fun grantCamera() {
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.CAMERA)
  }

  private fun rationaleAvailable() {
    mockkStatic(ActivityCompat::class)
    every {
      ActivityCompat.shouldShowRequestPermissionRationale(any(), Manifest.permission.CAMERA)
    } returns true
  }

  private fun lastRequest() = shadowOf(composeTestRule.activity).lastRequestedPermission

  private fun understandConsent() {
    state.value = UploadPictureUIState(isCameraConsentOpen = true)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    composeTestRule.waitForIdle()
  }

  @Suppress("DEPRECATION")
  private fun answerPopup(result: Int) {
    val request = lastRequest()
    composeTestRule.runOnUiThread {
      composeTestRule.activity.onRequestPermissionsResult(
          request.requestCode,
          request.requestedPermissions,
          intArrayOf(result),
      )
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun byDefault_noCameraPopupIsShownAndAndroidIsNotAsked() {
    launchScreen()
    assertNull(lastRequest())
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertDoesNotExist()
  }

  @Test
  fun clickingTakePicture_whenNeverAsked_tellsTheViewModelAndroidWillAsk() {
    launchScreen()
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = false, androidWillAsk = true) }
    assertNull(lastRequest())
  }

  @Test
  fun clickingTakePicture_whenARationaleIsAvailable_tellsTheViewModelAndroidWillAsk() {
    composeTestRule.activity.markCameraAsked()
    rationaleAvailable()
    launchScreen()
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = false, androidWillAsk = true) }
  }

  @Test
  fun clickingTakePicture_afterTwoRefusals_tellsTheViewModelAndroidWillNotAsk() {
    composeTestRule.activity.markCameraAsked()
    launchScreen()
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = false, androidWillAsk = false) }
  }

  @Test
  fun clickingTakePicture_whenTheCameraIsGranted_tellsTheViewModelAndDoesNotAskAndroid() {
    grantCamera()
    launchScreen()
    clickTakePicture()
    verify(exactly = 1) { viewModel.onTakePictureClick(granted = true, any()) }
    assertNull(lastRequest())
  }

  @Test
  fun consentPopup_whenOpen_displaysItsCopyAndUnderstoodAsksAndroid() {
    state.value = UploadPictureUIState(isCameraConsentOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_TEXT_FIRST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_TEXT_SECOND).assertIsDisplayed()
    understandConsent()
    verify(exactly = 1) { viewModel.dismissCameraConsent() }
    assertEquals(Manifest.permission.CAMERA, lastRequest().requestedPermissions.single())
  }

  @Test
  fun consentPopupClose_dismissesWithoutAskingAndroid() {
    state.value = UploadPictureUIState(isCameraConsentOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_CLOSE).performClick()
    verify(exactly = 1) { viewModel.dismissCameraConsent() }
    assertNull(lastRequest())
  }

  @Test
  fun androidGrant_forwardsGrantedResultToTheViewModel() {
    launchScreen()
    understandConsent()
    answerPopup(PackageManager.PERMISSION_GRANTED)
    verify { viewModel.onCameraPermissionResult(granted = true, any()) }
  }

  @Test
  fun androidRefusalThatCanAskAgain_forwardsDeniedResult() {
    launchScreen()
    understandConsent()
    rationaleAvailable()
    answerPopup(PackageManager.PERMISSION_DENIED)
    verify { viewModel.onCameraPermissionResult(granted = false, canAskAgain = true) }
  }

  @Test
  fun androidRefusalThatCannotAskAgain_forwardsDeniedResult() {
    composeTestRule.activity.markCameraAsked()
    launchScreen()
    understandConsent()
    answerPopup(PackageManager.PERMISSION_DENIED)
    verify { viewModel.onCameraPermissionResult(granted = false, canAskAgain = false) }
  }

  @Test
  fun settingsPopup_whenOpen_displaysCopyAndOpenSettingsDismisses() {
    state.value = UploadPictureUIState(isCameraSettingsOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_TEXT_FIRST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_ACTION).performClick()
    verify(exactly = 1) { viewModel.dismissCameraSettings() }
    assertEquals(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        shadowOf(composeTestRule.activity).nextStartedActivity.action,
    )
  }

  @Test
  fun settingsPopupClose_dismissesWithoutOpeningSettings() {
    state.value = UploadPictureUIState(isCameraSettingsOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_CLOSE).performClick()
    verify(exactly = 1) { viewModel.dismissCameraSettings() }
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivity)
  }
}
