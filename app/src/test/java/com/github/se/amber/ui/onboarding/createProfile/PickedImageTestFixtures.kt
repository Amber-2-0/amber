// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PendingPhotoUploadScope
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.profile.ProfileRepository
import kotlinx.coroutines.CoroutineScope

/** Dummy pixel size for [com.github.se.amber.data.media.picture.PickedImage] test fixtures. */
internal const val TEST_PICKED_IMAGE_SIDE = 2

/**
 * A [CreateProfileViewModel] that never touches Firebase: every photo dependency is a fake unless a
 * test passes its own.
 *
 * @param profileRepository the profile source of the ViewModel.
 * @param photoRepository the pending-photo store.
 * @param pictureReader the gallery reader. It fails if a test picks without passing one.
 * @param capturedPictureSource the camera files.
 * @param cleanupScope the scope that outlives the ViewModel.
 */
internal fun createProfileViewModel(
    profileRepository: ProfileRepository,
    photoRepository: PersonPhotoRepository = FakePersonPhotoRepository(),
    pictureReader: SelectedPictureReader = SelectedPictureReader { error("No gallery picture") },
    capturedPictureSource: CapturedPictureSource = FakeCapturedPictureSource(),
    cleanupScope: CoroutineScope = PendingPhotoUploadScope.default,
) =
    CreateProfileViewModel(
        profileRepository = profileRepository,
        photoRepository = photoRepository,
        pictureReader = pictureReader,
        capturedPictureSource = capturedPictureSource,
        cleanupScope = cleanupScope,
    )
