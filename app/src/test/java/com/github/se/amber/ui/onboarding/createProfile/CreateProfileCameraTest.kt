// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.createProfile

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
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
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
class CreateProfileCameraTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun takingAPhotoShowsItAndACancelClearsTheBusyFlag() {
    val file = File.createTempFile("saved-", ".jpg")
    val viewModel = viewModel(file)
    try {
      val results = CameraResults(saved = true)
      show(viewModel, results)
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO)
          .performScrollTo()
          .performClick()
      composeTestRule.waitForIdle()
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
          .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
      assertEquals(file.path, viewModel.camera.state.value.previewPath)
      results.saved = false
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO)
          .performScrollTo()
          .performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
    } finally {
      file.delete()
    }
  }

  @Test
  fun aMissingOrBlockedCameraShowsTheCameraMessage() {
    val viewModel = viewModel(File("unused"))
    val results = CameraResults(error = ActivityNotFoundException())
    show(viewModel, results)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(string(R.string.createProfileErrorCamera), ShadowToast.getTextOfLatestToast())
    assertNull(viewModel.camera.state.value.errorRes)
    results.error = SecurityException("blocked")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(string(R.string.createProfileErrorCamera), ShadowToast.getTextOfLatestToast())
  }

  @Test
  fun signOutWaitsAndAResultDuringASaveIsDropped() {
    val gate = CompletableDeferred<String>()
    var signedOut = 0
    val photos = FakePersonPhotoRepository()
    val viewModel =
        CreateProfileViewModel(
            profileRepository =
                object : ProfileRepository {
                  override suspend fun createProfile(person: Person, role: Role): Result<Unit> {
                    CompletableDeferred<Unit>().await()
                    return Result.success(Unit)
                  }

                  override suspend fun updateOnboardingProfile(person: Person, role: Role) =
                      Result.success(Unit)

                  override suspend fun getCurrentProfile() = Result.success(null)

                  override suspend fun getProfile(uid: String) = Result.success(null)
                },
            photoRepository = photos,
            capturedPictureSource =
                object : CapturedPictureSource {
                  override suspend fun newCaptureUri(keeping: String?) = gate.await()

                  override suspend fun read(uri: String) = PickedImage(File("unused"), 2, 2)

                  override suspend fun discard(uri: String) = Unit
                },
        )
    show(viewModel, CameraResults(saved = true), signOut { signedOut++ })
    viewModel.camera.take()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(0, signedOut)
    viewModel.onNameChange("Ada")
    viewModel.onSurnameChange("Lovelace")
    viewModel.onRoleSelected(Role.PATIENT) {}
    gate.complete("content://capture/late")
    composeTestRule.waitForIdle()
    assertTrue(photos.calls.isEmpty())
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

  private fun viewModel(file: File) =
      CreateProfileViewModel(
          profileRepository = idleProfiles(),
          photoRepository = FakePersonPhotoRepository(),
          capturedPictureSource =
              object : CapturedPictureSource {
                override suspend fun newCaptureUri(keeping: String?) = "content://capture/ui"

                override suspend fun read(uri: String) = PickedImage(file, 2, 2)

                override suspend fun discard(uri: String) = Unit
              },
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
