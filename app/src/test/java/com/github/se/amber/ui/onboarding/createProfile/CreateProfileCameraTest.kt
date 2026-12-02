// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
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
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateProfileCameraTest {
  @get:Rule val composeTestRule = createComposeRule()
  @get:Rule val folder = TemporaryFolder()

  private val camera = FakeCapturedPictureSource()

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun theCircleOffersTakeAndChooseInAMenu() {
    show(viewModel(), CameraResults())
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
    show(viewModel, results)
    takePhoto()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
    assertEquals(file.path, viewModel.photoState.value.previewPath)
    assertTrue(camera.discarded.isEmpty())

    results.saved = false
    takePhoto()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
    assertEquals(listOf("content://capture/2"), camera.discarded)
    assertEquals(file.path, viewModel.photoState.value.previewPath)
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
  }

  @Test
  fun aMissingOrBlockedCameraShowsTheCameraMessageEachTime() {
    val viewModel = viewModel()
    val results = CameraResults(error = ActivityNotFoundException())
    show(viewModel, results)
    takePhoto()
    assertEquals(1, ShadowToast.shownToastCount())
    assertEquals(string(R.string.createProfileErrorCamera), ShadowToast.getTextOfLatestToast())
    assertNull(viewModel.photoState.value.errorRes)
    assertFalse(viewModel.photoState.value.busy)
    results.error = SecurityException("blocked")
    takePhoto()
    assertEquals(2, ShadowToast.shownToastCount())
    assertEquals(string(R.string.createProfileErrorCamera), ShadowToast.getTextOfLatestToast())
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
  }

  @Test
  fun signOutWaitsWhileTheCaptureIsPreparedAndACancelledShotIsDiscarded() {
    val gate = CompletableDeferred<Unit>()
    camera.createGate = gate
    var signedOut = 0
    val photos = FakePersonPhotoRepository()
    val viewModel = viewModel(photos)
    show(viewModel, CameraResults(saved = false), signOut { signedOut++ })
    viewModel.onTakePhoto()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(0, signedOut)

    gate.complete(Unit)
    composeTestRule.waitForIdle()
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(viewModel.photoState.value.busy)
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

  private fun show(
      viewModel: CreateProfileViewModel,
      registry: CameraResults,
      signOutViewModel: SignOutViewModel = signOut {},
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

  private fun viewModel(photos: FakePersonPhotoRepository = FakePersonPhotoRepository()) =
      createProfileViewModel(
          profileRepository = idleProfiles(),
          photoRepository = photos,
          capturedPictureSource = camera,
      )

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)
}

private class CameraResults(var saved: Boolean = false, var error: Exception? = null) :
    ActivityResultRegistry() {
  override fun <I, O> onLaunch(
      requestCode: Int,
      contract: ActivityResultContract<I, O>,
      input: I,
      options: ActivityOptionsCompat?,
  ) {
    error?.let { throw it }
    val result: Any = if (contract is ActivityResultContracts.TakePicture) saved else Uri.EMPTY
    @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, result as O)
  }
}

private fun idleProfiles() =
    object : ProfileRepository {
      override suspend fun createProfile(person: Person, role: Role) = Result.success(Unit)

      override suspend fun updateOnboardingProfile(person: Person, role: Role) =
          Result.success(Unit)

      override suspend fun getCurrentProfile() = Result.success<UserProfile?>(null)

      override suspend fun getProfile(uid: String) = Result.success<UserProfile?>(null)
    }

private fun signOut(onSignOut: () -> Unit): SignOutViewModel {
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
