// Written by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateProfileCameraTest {
  @get:Rule val composeTestRule = createComposeRule()
  @get:Rule val folder = TemporaryFolder()

  private val camera = FakeCapturedPictureSource()

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    // Camera capture tests assume CAMERA is already allowed; permission popups are covered
    // separately.
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
        .grantPermissions(Manifest.permission.CAMERA)
  }

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun theCircleOffersTakeAndChooseInAMenu() {
    composeTestRule.showCreateProfile(viewModel(), CameraResults())
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.createProfileTakePhoto))
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.createProfileChoosePhoto))
  }

  @Test
  fun takingAPhotoShowsItAndACancelKeepsItAndClearsTheBusyFlag() {
    val file = folder.newFile("saved.jpg")
    camera.files["content://capture/1"] = file
    val viewModel = viewModel()
    val results = CameraResults(saved = true)
    composeTestRule.showCreateProfile(viewModel, results)
    takePhoto()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
    assertEquals(file.path, viewModel.uiState.value.photoPreviewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)

    results.saved = false
    takePhoto()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
    assertEquals(file.path, viewModel.uiState.value.photoPreviewPath)
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
  }

  @Test
  fun aMissingOrBlockedCameraShowsTheCameraPopupEachTime() {
    val viewModel = viewModel()
    val results = CameraResults(error = ActivityNotFoundException())
    composeTestRule.showCreateProfile(viewModel, results)
    takePhoto()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.createProfileErrorCamera))
    assertFalse(viewModel.uiState.value.isPhotoBusy)
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    assertNull(viewModel.uiState.value.photoErrorMsgRes)

    results.error = SecurityException("blocked")
    takePhoto()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.createProfileErrorCamera))
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
  }

  @Test
  fun signOutWaitsWhileTheCaptureIsPreparedAndACancelledShotIsDiscarded() {
    val gate = CompletableDeferred<Unit>()
    camera.createGate = gate
    var signedOut = 0
    val photos = FakePersonPhotoRepository()
    val viewModel = viewModel(photos)
    composeTestRule.showCreateProfile(
        viewModel,
        CameraResults(saved = false),
        createProfileSignOut { signedOut++ },
    )
    viewModel.onTakePhoto()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(0, signedOut)

    gate.complete(Unit)
    composeTestRule.waitForIdle()
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(viewModel.uiState.value.isPhotoBusy)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsEnabled()
    assertTrue(photos.calls.isEmpty())
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, signedOut)
  }

  /** Opens the photo menu and picks Take a photo, which launches the camera. */
  private fun takePhoto() {
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
    composeTestRule.waitForIdle()
  }

  /**
   * A create-profile ViewModel whose camera files are [camera].
   *
   * @param photos the pending-photo store, so a test can see whether a picture was saved.
   */
  private fun viewModel(photos: FakePersonPhotoRepository = FakePersonPhotoRepository()) =
      createProfileViewModel(
          profileRepository = idleProfiles(),
          photoRepository = photos,
          capturedPictureSource = camera,
      )

  /** The string [id] in the app's default language. */
  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
}
