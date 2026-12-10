// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.authentication.signOut.SignOutUIState
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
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
    clearCameraAsked()
  }

  @After
  fun tearDown() {
    unmockkAll()
    clearCameraAsked()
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

  private fun understandConsent() {
    state.value = CreateProfileUIState(isCameraConsentOpen = true)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    composeTestRule.waitForIdle()
  }

  private fun lastRequest() = composeTestRule.activity.lastRequest()

  private fun answerPopup(result: Int) =
      composeTestRule.answerPopup(composeTestRule.activity, result)

  @Test
  fun clickingTakePhoto_forwardsWhetherAndroidWillAsk() {
    launchScreen()
    openTakePhoto()
    verify(exactly = 1) { viewModel.onTakePhotoClick(granted = false, androidWillAsk = true) }
    assertNull(lastRequest())

    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    openTakePhoto()
    verify(exactly = 1) { viewModel.onTakePhotoClick(granted = false, androidWillAsk = false) }
  }

  @Test
  fun clickingTakePhoto_whenGranted_tellsTheViewModelAndClearsAsked() {
    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    grantCamera()
    launchScreen()
    openTakePhoto()
    verify(exactly = 1) { viewModel.onTakePhotoClick(granted = true, any()) }
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    assertNull(lastRequest())
  }

  @Test
  fun consentUnderstood_thenGrantThenRefuse_forwardsResultsAndUpdatesAsked() {
    launchScreen()
    understandConsent()
    verify(exactly = 1) { viewModel.dismissCameraConsent() }
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    assertEquals(Manifest.permission.CAMERA, lastRequest().requestedPermissions.single())

    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    answerPopup(PackageManager.PERMISSION_GRANTED)
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    verify { viewModel.onCameraPermissionResult(granted = true, any()) }

    denyCamera()
    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    understandConsent()
    answerPopup(PackageManager.PERMISSION_DENIED)
    verify { viewModel.onCameraPermissionResult(granted = false, canAskAgain = false) }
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
    state.value = CreateProfileUIState(isCameraSettingsOpen = true)
    launchScreen()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertIsDisplayed()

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
