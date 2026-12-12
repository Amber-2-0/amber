// Written by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createProfile

import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.core.app.ActivityOptionsCompat
import androidx.credentials.Credential
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PendingPhotoUploadScope
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.session.SessionRepository
import com.github.se.amber.data.session.SessionRepositoryProvider
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.authentication.signOut.PreviewActiveCircleRepository
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Dummy pixel size for [PickedImage] test fixtures. */
internal const val TEST_PICKED_IMAGE_SIDE = 2

/** A [PickedImage] of [file] with [TEST_PICKED_IMAGE_SIDE] for both dimensions. */
internal fun pickedImage(file: File) =
    PickedImage(file, TEST_PICKED_IMAGE_SIDE, TEST_PICKED_IMAGE_SIDE)

/**
 * A [CreateProfileViewModel] that never touches Firebase: every photo dependency is a fake unless a
 * test passes its own.
 *
 * @param profileRepository the profile source of the ViewModel.
 * @param photoRepository the pending-photo store.
 * @param pictureReader the gallery reader. It fails if a test picks without passing one.
 * @param capturedPictureSource the camera files.
 * @param cleanupScope the scope that outlives the ViewModel.
 * @param ioDispatcher the dispatcher on which a gallery preview file is deleted.
 */
internal fun createProfileViewModel(
    profileRepository: ProfileRepository,
    photoRepository: PersonPhotoRepository = FakePersonPhotoRepository(),
    pictureReader: SelectedPictureReader = SelectedPictureReader { error("No gallery picture") },
    capturedPictureSource: CapturedPictureSource = FakeCapturedPictureSource(),
    cleanupScope: CoroutineScope = PendingPhotoUploadScope.default,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) =
    CreateProfileViewModel(
        profileRepository = profileRepository,
        photoRepository = photoRepository,
        pictureReader = pictureReader,
        capturedPictureSource = capturedPictureSource,
        cleanupScope = cleanupScope,
        ioDispatcher = ioDispatcher,
    )

/**
 * A profile repository whose reads find no profile. [onCreate] is the body of [createProfile].
 *
 * @param onCreate what creating a profile does. Defaults to success.
 */
internal fun idleProfiles(onCreate: suspend () -> Result<Unit> = { Result.success(Unit) }) =
    object : ProfileRepository {
      override suspend fun createProfile(person: Person, role: Role) = onCreate()

      override suspend fun updateOnboardingProfile(person: Person, role: Role) =
          Result.success(Unit)

      override suspend fun getCurrentProfile() = Result.success<UserProfile?>(null)

      override suspend fun getProfile(uid: String) = Result.success<UserProfile?>(null)
    }

/**
 * A sign-out ViewModel whose [signOut] succeeds and then runs [onSignOut].
 *
 * @param onSignOut called once the session has ended.
 */
internal fun createProfileSignOut(onSignOut: () -> Unit): SignOutViewModel {
  val auth =
      object : AuthRepository {
        override val currentUser = AuthUser("uid")

        override suspend fun signInWithGoogle(credential: Credential) = error("unused")

        override suspend fun reauthenticateWithGoogle(credential: Credential) = error("unused")

        override suspend fun signOut() = Result.success(Unit).also { onSignOut() }
      }
  return SignOutViewModel(
      auth,
      SessionRepositoryProvider { SessionRepository { auth.signOut() } },
      PreviewActiveCircleRepository,
  )
}

/**
 * Shows [CreateProfileScreen] with [registry] answering the camera and the gallery.
 *
 * @param viewModel the create-profile ViewModel under test.
 * @param registry the activity results the screen's launchers receive.
 * @param signOutViewModel the sign-out action in the top bar.
 */
internal fun ComposeContentTestRule.showCreateProfile(
    viewModel: CreateProfileViewModel,
    registry: ActivityResultRegistry,
    signOutViewModel: SignOutViewModel = createProfileSignOut {},
) {
  setContent {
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

/**
 * Camera results for [showCreateProfile]. A launch throws [error] when it is set, and otherwise
 * returns [saved] for the camera.
 *
 * @param saved whether the camera wrote a picture.
 * @param error thrown from the launch when the camera cannot be opened.
 */
internal class CameraResults(var saved: Boolean = false, var error: Exception? = null) :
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

/**
 * A gallery picker that stays open until [deliver]. Each [onLaunch] counts in [launched].
 *
 * @param uri the picture delivered, or null when the user dismisses the picker.
 */
internal class HeldGallery(private val uri: Uri?) : ActivityResultRegistry() {
  /** How many times the picker was launched. */
  var launched = 0
  private var deliverResult: (() -> Unit)? = null

  /** Delivers [uri] for the launch that is still open. */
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
