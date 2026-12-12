// Written by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createProfile

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.session.SessionRepository
import com.github.se.amber.data.session.SessionRepositoryProvider
import com.github.se.amber.model.user.Role
import com.github.se.amber.ui.authentication.signOut.PreviewActiveCircleRepository
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import java.io.File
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateProfileGalleryTest {
  @get:Rule val composeTestRule = createComposeRule()
  @get:Rule val folder = TemporaryFolder()

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun theCircleStartsEmptyShowsTheInitialAndKeepsAChosenPicture() {
    val file = folder.newFile("chosen.jpg")
    val registry = HeldGallery(Uri.parse("content://gallery/ada"))
    val viewModel = viewModel(file)
    composeTestRule.showCreateProfile(viewModel, registry)
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(string(R.string.createProfilePhotoEmpty))
    composeTestRule
        .onNodeWithText(string(R.string.createProfileAddPhotoOptional))
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()

    chooseFromGallery()
    registry.deliver()
    composeTestRule.waitForIdle()

    assertEquals(1, registry.launched)
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
    assertEquals(file.path, viewModel.uiState.value.photoPreviewPath)
  }

  @Test
  fun dismissingTheGalleryKeepsTheCircleEmpty() {
    var signedOut = 0
    val registry = HeldGallery(null)
    val viewModel = viewModel(File("missing"))
    composeTestRule.showCreateProfile(viewModel, registry, createProfileSignOut { signedOut++ })
    chooseFromGallery()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(0, signedOut)

    registry.deliver()
    composeTestRule.waitForIdle()
    assertNull(viewModel.uiState.value.photoPreviewPath)
    assertFalse(viewModel.uiState.value.isPhotoBusy)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
  }

  @Test
  fun aFailedSaveShowsAnErrorPopupAndClosingItClearsTheError() {
    val file = folder.newFile("failed.jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val viewModel = viewModel(file, photos)
    composeTestRule.showCreateProfile(viewModel, HeldGallery(null))
    viewModel.onGalleryResult("content://gallery/failed")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.createProfileErrorPhoto))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    assertNull(viewModel.uiState.value.photoErrorMsgRes)
  }

  @Test
  fun signOutWaitsWhileAPhotoIsSaving() {
    val gate = CompletableDeferred<PickedImage>()
    var signedOut = 0
    val viewModel =
        createProfileViewModel(
            profileRepository = idleProfiles(),
            pictureReader = SelectedPictureReader { gate.await() },
        )
    composeTestRule.showCreateProfile(
        viewModel,
        HeldGallery(null),
        createProfileSignOut { signedOut++ },
    )
    viewModel.onGalleryResult("content://gallery/pending")
    composeTestRule.waitForIdle()

    assertTrue(viewModel.uiState.value.isPhotoBusy)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertEquals(0, signedOut)
    gate.cancel()
  }

  @Test
  fun roleButtonsStayDisabledWhileAPhotoIsSaving() {
    val gate = CompletableDeferred<PickedImage>()
    val viewModel =
        createProfileViewModel(
            profileRepository = idleProfiles(),
            pictureReader = SelectedPictureReader { gate.await() },
        )
    composeTestRule.showCreateProfile(viewModel, HeldGallery(null))
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput("Lovelace")
    viewModel.onGalleryResult("content://gallery/pending")
    composeTestRule.waitForIdle()

    assertTrue(viewModel.uiState.value.isPhotoBusy)
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON)
        .performScrollTo()
        .assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
        .performScrollTo()
        .assertIsNotEnabled()
    gate.cancel()
  }

  @Test
  fun thePhotoCircleStaysDisabledWhileAProfileIsSaving() {
    val gate = CompletableDeferred<Unit>()
    val photos = FakePersonPhotoRepository()
    val registry = HeldGallery(Uri.parse("content://gallery/late"))
    val viewModel =
        createProfileViewModel(
            profileRepository =
                idleProfiles {
                  gate.await()
                  Result.success(Unit)
                },
            photoRepository = photos,
        )
    composeTestRule.showCreateProfile(viewModel, registry)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput("Lovelace")
    viewModel.onRoleSelected(Role.PATIENT) {}
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).assertDoesNotExist()
    assertEquals(0, registry.launched)
    assertTrue(photos.calls.isEmpty())
    gate.cancel()
  }

  @Test
  fun thePhotoCircleStaysDisabledWhileSigningOut() {
    val gate = CompletableDeferred<Unit>()
    val photos = FakePersonPhotoRepository()
    val registry = HeldGallery(Uri.parse("content://gallery/during-sign-out"))
    val auth =
        object : AuthRepository {
          override val currentUser = AuthUser("uid")

          override suspend fun signInWithGoogle(credential: androidx.credentials.Credential) =
              error("unused")

          override suspend fun reauthenticateWithGoogle(
              credential: androidx.credentials.Credential
          ) = error("unused")

          override suspend fun signOut(): Result<Unit> {
            gate.await()
            return Result.success(Unit)
          }
        }
    composeTestRule.showCreateProfile(
        viewModel(File("unused"), photos),
        registry,
        SignOutViewModel(
            auth,
            SessionRepositoryProvider { SessionRepository { auth.signOut() } },
            PreviewActiveCircleRepository,
        ),
    )
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).assertDoesNotExist()
    assertEquals(0, registry.launched)
    assertTrue(photos.calls.isEmpty())
    gate.cancel()
  }

  @Test
  fun aPendingPhotoFromBeforeARelaunchIsShownInTheCircle() {
    val pendingFile = folder.newFile("pending.jpg")
    val photos = FakePersonPhotoRepository().apply { pendingPhoto = pendingFile }
    val viewModel = viewModel(File("unused"), photos)

    composeTestRule.showCreateProfile(viewModel, HeldGallery(null))

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
    assertEquals(pendingFile.path, viewModel.uiState.value.photoPreviewPath)
  }

  @Test
  fun removingThePendingPhotoShowsTheInitialAgain() {
    val pendingFile = folder.newFile("pending.jpg")
    val photos = FakePersonPhotoRepository().apply { pendingPhoto = pendingFile }
    val viewModel = viewModel(File("unused"), photos)
    composeTestRule.showCreateProfile(viewModel, HeldGallery(null))
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")

    viewModel.onRemovePhoto()
    composeTestRule.waitUntil { !viewModel.uiState.value.isPhotoBusy }

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhotoEmpty))
    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()
    assertNull(photos.pendingPhoto)
  }

  /** Opens the photo menu and picks Choose a photo, which launches the gallery. */
  private fun chooseFromGallery() {
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).performClick()
    composeTestRule.waitForIdle()
  }

  /** A create-profile ViewModel whose gallery reader returns [file]. */
  private fun viewModel(
      file: File,
      photos: FakePersonPhotoRepository = FakePersonPhotoRepository(),
  ) =
      createProfileViewModel(
          profileRepository = idleProfiles(),
          photoRepository = photos,
          pictureReader = SelectedPictureReader { pickedImage(file) },
          // The picked file is deleted on this dispatcher before the photo is shown
          ioDispatcher = UnconfinedTestDispatcher(),
      )

  /** The string [id] in the app's default language. */
  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
}
