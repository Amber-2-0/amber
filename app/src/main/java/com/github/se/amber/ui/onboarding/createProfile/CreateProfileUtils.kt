// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createProfile

import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.model.circle.CareCircle
import java.io.File

/** Photo store for [CreateProfilePreview] that keeps nothing, so no Firebase is needed. */
internal object PreviewPersonPhotoRepository : PersonPhotoRepository {
  override suspend fun setPhoto(circle: CareCircle, personId: String, file: File) =
      Result.success(Unit)

  override suspend fun getPhotoFile(circle: CareCircle, storagePath: String) =
      Result.failure<File>(UnsupportedOperationException("Preview"))

  override suspend fun savePendingPhoto(file: File) = Result.success(Unit)

  override suspend fun uploadPendingPhoto(circle: CareCircle) = Result.success(Unit)

  override suspend fun pendingPhoto(): File? = null

  override suspend fun removePendingPhoto() = Result.success(Unit)

  override suspend fun clearLocalPhotos() = Unit
}

/** Gallery reader for [CreateProfilePreview]; the preview never picks a picture. */
internal val PreviewPictureReader = SelectedPictureReader {
  throw UnsupportedOperationException("Preview")
}

/** Camera files for [CreateProfilePreview]; the preview never opens the camera. */
internal object PreviewCapturedPictureSource : CapturedPictureSource {
  override suspend fun newCaptureUri(keeping: String?): String =
      throw UnsupportedOperationException("Preview")

  override suspend fun read(uri: String): PickedImage =
      throw UnsupportedOperationException("Preview")

  override suspend fun discard(uri: String) = Unit
}
