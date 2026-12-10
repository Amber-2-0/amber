// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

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
import com.github.se.amber.ui.authentication.signOut.SignOutUIState
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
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
 * Tests the camera permission popups of [CreateProfileScreen]: consent before Android asks, the
 * settings popup after two refusals, and forwarding the system answer to the ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
class CreateProfileCameraPermissionTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var viewModel: CreateProfileViewModel
  private lateinit var signOutViewModel: SignOutViewModel
  private val state = MutableStateFlow(CreateProfileUIState())

  @Before
  fun setUp() {
    viewModel = mockk(relaxed = true)
    signOutViewModel = mockk(relaxed = true)
    state.value = CreateProfileUIState()
    every { viewModel.uiState } returns state
    every { viewModel.captureRequests } returns emptyFlow()
    every { signOutViewModel.uiState } returns MutableStateFlow(SignOutUIState())
    ApplicationProvider.getApplicationContext<Application>().clearCameraAsked()
  }

  @After
  fun tearDown() {
    unmockkAll()
    ApplicationProvider.getApplicationContext<Application>().clearCameraAsked()
  }

  private fun launchScreen() {
    composeTestRule.setContent {
      CreateProfileScreen(viewModel = viewModel, signOutViewModel = signOutViewModel)
    }
    composeTestRule.waitForIdle()
  }

  private fun openTakePhoto() {
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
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
    state.value = CreateProfileUIState(isCameraConsentOpen = true)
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
  fun clickingTakePhoto_whenNeverAsked_tellsTheViewModelAndroidWillAsk() {
    launchScreen()
    openTakePhoto()
    verify(exactly = 1) { viewModel.onTakePhotoClick(granted = false, androidWillAsk = true) }
    assertNull(lastRequest())
  }

  @Test
  fun clickingTakePhoto_whenGranted_tellsTheViewModelAndDoesNotAskAndroid() {
    grantCamera()
    launchScreen()
    openTakePhoto()
    verify(exactly = 1) { viewModel.onTakePhotoClick(granted = true, any()) }
    assertNull(lastRequest())
  }

  @Test
  fun clickingTakePhoto_afterTwoRefusals_tellsTheViewModelAndroidWillNotAsk() {
    composeTestRule.activity.markCameraAsked()
    launchScreen()
    openTakePhoto()
    verify(exactly = 1) { viewModel.onTakePhotoClick(granted = false, androidWillAsk = false) }
  }

  @Test
  fun consentPopupUnderstood_asksAndroidForTheCamera() {
    launchScreen()
    understandConsent()
    verify(exactly = 1) { viewModel.dismissCameraConsent() }
    assertEquals(Manifest.permission.CAMERA, lastRequest().requestedPermissions.single())
  }

  @Test
  fun androidGrant_forwardsGrantedResultToTheViewModel() {
    launchScreen()
    understandConsent()
    answerPopup(PackageManager.PERMISSION_GRANTED)
    verify { viewModel.onCameraPermissionResult(granted = true, any()) }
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
  fun settingsPopupOpenSettings_dismissesAndOpensAppSettings() {
    state.value = CreateProfileUIState(isCameraSettingsOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_ACTION).performClick()
    verify(exactly = 1) { viewModel.dismissCameraSettings() }
    assertEquals(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        shadowOf(composeTestRule.activity).nextStartedActivity.action,
    )
  }

  @Test
  fun settingsPopupClose_dismissesWithoutOpeningSettings() {
    state.value = CreateProfileUIState(isCameraSettingsOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_CLOSE).performClick()
    verify(exactly = 1) { viewModel.dismissCameraSettings() }
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivity)
  }
}
