// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.authentication.signOut.SignOutUIState
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreen
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureUIState
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileScreen
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileTestTags
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileUIState
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileViewModel
import com.github.se.amber.ui.utils.hasAskedPermission
import com.github.se.amber.ui.utils.markPermissionAsked
import io.mockk.MockKMatcherScope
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
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Shared camera-permission popup wiring for Upload Pictures and Create Profile: consent before
 * Android asks, settings after Android will no longer ask, and forwarding the system answer.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class CameraPermissionScreenTest(private val screen: Screen) {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var fixture: Fixture

  @Before
  fun setUp() {
    fixture = screen.fixture(composeTestRule)
    clearCameraAsked()
  }

  @After
  fun tearDown() {
    unmockkAll()
    clearCameraAsked()
  }

  @Test
  fun clickingTake_forwardsWhetherAndroidWillAsk() {
    fixture.launch()
    fixture.clickTake()
    fixture.verifyTake(granted = false, androidWillAsk = true)
    assertNull(lastRequest())

    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    fixture.clickTake()
    fixture.verifyTake(granted = false, androidWillAsk = false)
  }

  @Test
  fun clickingTake_whenGranted_tellsTheViewModelAndClearsAsked() {
    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    grantCamera()
    fixture.launch()
    fixture.clickTake()
    fixture.verifyTakeGranted()
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    assertNull(lastRequest())
  }

  @Test
  fun consentPopup_closeThenUnderstoodAsksAndroid() {
    fixture.showConsent()
    fixture.launch()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_TEXT_FIRST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_TEXT_SECOND).assertIsDisplayed()

    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_CLOSE).performClick()
    fixture.verifyDismissConsent(exactly = 1)
    assertNull(lastRequest())

    // Mock state keeps the popup open, so Got it can run without launching again.
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    composeTestRule.waitForIdle()
    fixture.verifyDismissConsent(exactly = 2)
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    assertEquals(Manifest.permission.CAMERA, lastRequest().requestedPermissions.single())
  }

  @Test
  fun androidPopup_grantThenRefuse_forwardsResultsAndClearsAskedOnGrant() {
    composeTestRule.activity.markPermissionAsked(Manifest.permission.CAMERA)
    fixture.launch()
    fixture.tapUnderstood()
    answerPopup(PackageManager.PERMISSION_GRANTED)
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    fixture.verifyPermissionResult(granted = true)

    denyCamera()
    fixture.tapUnderstood()
    answerPopup(PackageManager.PERMISSION_DENIED)
    fixture.verifyPermissionResult(granted = false)
  }

  @Test
  fun dismissingAndroidPopupWithoutRationale_doesNotMarkAsked() {
    fixture.launch()
    fixture.tapUnderstood()
    answerPopup(PackageManager.PERMISSION_DENIED)
    assertFalse(composeTestRule.activity.hasAskedPermission(Manifest.permission.CAMERA))
    fixture.verifyPermissionResult(granted = false, canAskAgain = true)
  }

  @Test
  fun settingsPopup_closeThenOpenSettings() {
    fixture.showSettings()
    fixture.launch()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_TEXT_FIRST).assertIsDisplayed()

    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_CLOSE).performClick()
    fixture.verifyDismissSettings(exactly = 1)
    assertNull(shadowOf(composeTestRule.activity).nextStartedActivity)

    composeTestRule.onNodeWithTag(CameraPermissionTestTags.SETTINGS_ACTION).performClick()
    fixture.verifyDismissSettings(exactly = 2)
    assertEquals(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        shadowOf(composeTestRule.activity).nextStartedActivity.action,
    )
  }

  private fun lastRequest() = composeTestRule.activity.lastRequest()

  private fun answerPopup(result: Int) =
      composeTestRule.answerPopup(composeTestRule.activity, result)

  enum class Screen {
    UploadPicture,
    CreateProfile,
  }

  private fun Screen.fixture(rule: ComposeContentTestRule): Fixture =
      when (this) {
        Screen.UploadPicture -> uploadFixture(rule)
        Screen.CreateProfile -> createProfileFixture(rule)
      }

  private companion object {
    @JvmStatic
    @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
    fun screens(): List<Array<Any>> = Screen.entries.map { arrayOf(it) }
  }
}

/** Screen-specific launch/click/verify hooks used by [CameraPermissionScreenTest]. */
private class Fixture(
    private val rule: ComposeContentTestRule,
    private val launchContent: () -> Unit,
    private val clickTakeAction: () -> Unit,
    private val showConsentState: () -> Unit,
    private val showSettingsState: () -> Unit,
    private val takeCall: MockKMatcherScope.(granted: Boolean, androidWillAsk: Boolean) -> Unit,
    private val takeGrantedCall: MockKMatcherScope.() -> Unit,
    private val dismissConsentCall: MockKMatcherScope.() -> Unit,
    private val permissionResultCall:
        MockKMatcherScope.(granted: Boolean, canAskAgain: Boolean?) -> Unit,
    private val dismissSettingsCall: MockKMatcherScope.() -> Unit,
) {
  fun launch() {
    launchContent()
    rule.waitForIdle()
  }

  fun clickTake() {
    clickTakeAction()
    rule.waitForIdle()
  }

  fun showConsent() = showConsentState()

  fun showSettings() = showSettingsState()

  fun tapUnderstood() {
    showConsentState()
    rule.waitForIdle()
    rule.onNodeWithTag(CameraPermissionTestTags.CONSENT_ACTION).performClick()
    rule.waitForIdle()
  }

  fun verifyTake(granted: Boolean, androidWillAsk: Boolean) {
    verify(exactly = 1) { takeCall(granted, androidWillAsk) }
  }

  fun verifyTakeGranted() {
    verify(exactly = 1) { takeGrantedCall() }
  }

  fun verifyDismissConsent(exactly: Int) {
    verify(exactly = exactly) { dismissConsentCall() }
  }

  fun verifyPermissionResult(granted: Boolean, canAskAgain: Boolean? = null) {
    verify { permissionResultCall(granted, canAskAgain) }
  }

  fun verifyDismissSettings(exactly: Int) {
    verify(exactly = exactly) { dismissSettingsCall() }
  }
}

private fun uploadFixture(rule: ComposeContentTestRule): Fixture {
  val viewModel = mockk<UploadPictureViewModel>(relaxed = true)
  val state = MutableStateFlow(UploadPictureUIState())
  every { viewModel.uiState } returns state
  every { viewModel.involvedOptions } returns MutableStateFlow(emptyMap())
  every { viewModel.placeOptions } returns MutableStateFlow(emptyMap())
  every { viewModel.careCircle } returns MutableStateFlow(null)
  val addPersonViewModel =
      mockk<com.github.se.amber.ui.common.people.AddPersonViewModel>(relaxed = true)
  every { addPersonViewModel.uiState } returns
      MutableStateFlow(com.github.se.amber.ui.common.people.AddPersonUIState())
  every { addPersonViewModel.personCaptureRequests } returns emptyFlow()
  every { addPersonViewModel.personAdded } returns emptyFlow()
  every { viewModel.events } returns emptyFlow()
  every { viewModel.cameraRequests } returns emptyFlow()
  return Fixture(
      rule = rule,
      launchContent = {
        rule.setContent {
          UploadPictureScreen(viewModel = viewModel, addPersonViewModel = addPersonViewModel)
        }
      },
      clickTakeAction = {
        rule.onNodeWithTag(UploadPictureScreenTestTags.TAKE_PICTURE).performClick()
      },
      showConsentState = { state.value = UploadPictureUIState(isCameraConsentOpen = true) },
      showSettingsState = { state.value = UploadPictureUIState(isCameraSettingsOpen = true) },
      takeCall = { granted, androidWillAsk ->
        viewModel.onTakePictureClick(granted = granted, androidWillAsk = androidWillAsk)
      },
      takeGrantedCall = { viewModel.onTakePictureClick(granted = true, any()) },
      dismissConsentCall = { viewModel.dismissCameraConsent() },
      permissionResultCall = { granted, canAskAgain ->
        if (canAskAgain == null) viewModel.onCameraPermissionResult(granted = granted, any())
        else viewModel.onCameraPermissionResult(granted = granted, canAskAgain = canAskAgain)
      },
      dismissSettingsCall = { viewModel.dismissCameraSettings() },
  )
}

private fun createProfileFixture(rule: ComposeContentTestRule): Fixture {
  val viewModel = mockk<CreateProfileViewModel>(relaxed = true)
  val signOutViewModel = mockk<SignOutViewModel>(relaxed = true)
  val state = MutableStateFlow(CreateProfileUIState())
  every { viewModel.uiState } returns state
  every { viewModel.captureRequests } returns emptyFlow()
  every { signOutViewModel.uiState } returns MutableStateFlow(SignOutUIState())
  return Fixture(
      rule = rule,
      launchContent = {
        rule.setContent {
          CreateProfileScreen(viewModel = viewModel, signOutViewModel = signOutViewModel)
        }
      },
      clickTakeAction = {
        rule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
      },
      showConsentState = { state.value = CreateProfileUIState(isCameraConsentOpen = true) },
      showSettingsState = { state.value = CreateProfileUIState(isCameraSettingsOpen = true) },
      takeCall = { granted, androidWillAsk ->
        viewModel.onTakePhotoClick(granted = granted, androidWillAsk = androidWillAsk)
      },
      takeGrantedCall = { viewModel.onTakePhotoClick(granted = true, any()) },
      dismissConsentCall = { viewModel.dismissCameraConsent() },
      permissionResultCall = { granted, canAskAgain ->
        if (canAskAgain == null) viewModel.onCameraPermissionResult(granted = granted, any())
        else viewModel.onCameraPermissionResult(granted = granted, canAskAgain = canAskAgain)
      },
      dismissSettingsCall = { viewModel.dismissCameraSettings() },
  )
}
