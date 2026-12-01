// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.createProfile

import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.session.SessionRepository
import com.github.se.amber.data.session.SessionRepositoryProvider
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.authentication.signOut.PreviewActiveCircleRepository
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileScreen
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileTestTags
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileViewModel
import com.github.se.amber.ui.onboarding.createProfile.TEST_PICKED_IMAGE_SIDE
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateProfileGalleryTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun theCircleStartsEmptyShowsTheInitialAndKeepsAChosenPicture() {
    val file = File.createTempFile("chosen-", ".jpg")
    val registry = HeldGallery(Uri.parse("content://gallery/ada"))
    val viewModel = viewModel(file)
    try {
      show(viewModel, registry)
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
          .assertIsDisplayed()
          .assertContentDescriptionEquals(string(R.string.createProfilePhotoEmpty))
      composeTestRule
          .onNodeWithText(string(R.string.createProfileAddPhotoOptional))
          .assertIsDisplayed()

      composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
      composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()

      composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
      composeTestRule.waitForIdle()
      registry.deliver()
      composeTestRule.waitForIdle()

      assertEquals(1, registry.launched)
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
          .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
      assertEquals(file.path, viewModel.gallery.state.value.previewPath)
    } finally {
      file.delete()
    }
  }

  @Test
  fun dismissingTheGalleryKeepsTheCircleEmpty() {
    val registry = HeldGallery(null)
    val viewModel = viewModel(File("missing"))
    show(viewModel, registry)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    registry.deliver()
    composeTestRule.waitForIdle()
    assertNull(viewModel.gallery.state.value.previewPath)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
  }

  @Test
  fun aFailedSaveShowsAToastAndClearsTheError() {
    val file = File.createTempFile("failed-", ".jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val viewModel = viewModel(file, photos)
    try {
      show(viewModel, HeldGallery(null))
      viewModel.gallery.select("content://gallery/failed")
      composeTestRule.waitForIdle()
      assertEquals(string(R.string.createProfileErrorPhoto), ShadowToast.getTextOfLatestToast())
      assertNull(viewModel.gallery.state.value.errorRes)
    } finally {
      file.delete()
    }
  }

  @Test
  fun signOutWaitsWhileAPhotoIsSaving() {
    val gate = CompletableDeferred<PickedImage>()
    var signedOut = 0
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profiles(),
            pictureReader = SelectedPictureReader { gate.await() },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    show(viewModel, HeldGallery(null), signOutViewModel { signedOut++ })
    viewModel.gallery.select("content://gallery/pending")
    composeTestRule.waitForIdle()

    assertTrue(viewModel.gallery.state.value.busy)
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
        CreateProfileViewModel(
            profileRepository = profiles(),
            pictureReader = SelectedPictureReader { gate.await() },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    show(viewModel, HeldGallery(null))
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput("Lovelace")
    viewModel.gallery.select("content://gallery/pending")
    composeTestRule.waitForIdle()

    assertTrue(viewModel.gallery.state.value.busy)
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
  fun aGalleryResultDuringAProfileSaveIsDropped() {
    val gate = CompletableDeferred<Unit>()
    val photos = FakePersonPhotoRepository()
    val viewModel =
        CreateProfileViewModel(
            profileRepository =
                profiles {
                  gate.await()
                  Result.success(Unit)
                },
            photoRepository = photos,
            pictureReader =
                SelectedPictureReader {
                  PickedImage(File("unused"), TEST_PICKED_IMAGE_SIDE, TEST_PICKED_IMAGE_SIDE)
                },
            ioDispatcher = UnconfinedTestDispatcher(),
        )
    val registry = HeldGallery(Uri.parse("content://gallery/late"))
    show(viewModel, registry)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput("Lovelace")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    viewModel.onRoleSelected(Role.PATIENT) {}
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    registry.deliver()
    composeTestRule.waitForIdle()
    assertTrue(photos.calls.isEmpty())
    gate.cancel()
  }

  @Test
  fun thePhotoStaysDisabledAndAGalleryResultIsDroppedWhileSigningOut() {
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
    show(
        viewModel(File("unused"), photos),
        registry,
        SignOutViewModel(
            auth,
            SessionRepositoryProvider { SessionRepository { auth.signOut() } },
            PreviewActiveCircleRepository,
        ),
    )
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    registry.deliver()
    composeTestRule.waitForIdle()
    assertTrue(photos.calls.isEmpty())
    gate.cancel()
  }

  private fun show(
      viewModel: CreateProfileViewModel,
      registry: HeldGallery,
      signOutViewModel: SignOutViewModel = signOutViewModel {},
  ) {
    composeTestRule.setContent {
      val owner = remember {
        object : ActivityResultRegistryOwner {
          override val activityResultRegistry: ActivityResultRegistry = registry
        }
      }
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        CreateProfileScreen(viewModel = viewModel, signOutViewModel = signOutViewModel)
      }
    }
  }

  private fun viewModel(
      file: File,
      photos: FakePersonPhotoRepository = FakePersonPhotoRepository(),
  ) =
      CreateProfileViewModel(
          profileRepository = profiles(),
          photoRepository = photos,
          pictureReader =
              SelectedPictureReader {
                PickedImage(file, TEST_PICKED_IMAGE_SIDE, TEST_PICKED_IMAGE_SIDE)
              },
          ioDispatcher = UnconfinedTestDispatcher(),
      )

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
}

private class HeldGallery(private val uri: Uri?) : ActivityResultRegistry() {
  var launched = 0
  private var deliverResult: (() -> Unit)? = null

  fun deliver() = deliverResult?.invoke()

  override fun <I, O> onLaunch(
      requestCode: Int,
      contract: ActivityResultContract<I, O>,
      input: I,
      options: ActivityOptionsCompat?,
  ) {
    launched++
    deliverResult = { @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, uri as O) }
  }
}

private fun profiles(onCreate: suspend () -> Result<Unit> = { Result.success(Unit) }) =
    object : ProfileRepository {
      override suspend fun createProfile(person: Person, role: Role) = onCreate()

      override suspend fun updateOnboardingProfile(person: Person, role: Role) =
          Result.success(Unit)

      override suspend fun getCurrentProfile() = Result.success<UserProfile?>(null)

      override suspend fun getProfile(uid: String) = Result.success<UserProfile?>(null)
    }

private fun signOutViewModel(onSignOut: () -> Unit): SignOutViewModel {
  val auth =
      object : AuthRepository {
        override val currentUser = AuthUser("uid")

        override suspend fun signInWithGoogle(credential: androidx.credentials.Credential) =
            error("unused")

        override suspend fun reauthenticateWithGoogle(credential: androidx.credentials.Credential) =
            error("unused")

        override suspend fun signOut() = Result.success(Unit).also { onSignOut() }
      }
  return SignOutViewModel(
      auth,
      SessionRepositoryProvider { SessionRepository { auth.signOut() } },
      PreviewActiveCircleRepository,
  )
}
