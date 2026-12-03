// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.data.media.picture

import android.util.Log
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the one profile photo chosen while creating a profile, and the files behind its preview.
 *
 * Three files are involved, and only the last of them must stay:
 * - The gallery copy is the file a [SelectedPictureReader] returned. This class owns it once it is
 *   the preview: it is deleted when a later photo replaces it, when saving it was refused and it is
 *   not already the preview, and on [release].
 * - A camera capture is owned by [camera]. This class remembers the URI behind the preview and
 *   discards it when another photo replaces it, when that capture could not be saved, and on
 *   [release]. Discarding deletes the capture. The preview path is that same file, so replacing it
 *   or [release] also deletes the path.
 * - The repository's pending copy is written by [PersonPhotoRepository.savePendingPhoto]. It must
 *   stay: [release] does not delete it. The repository uploads it with the profile, or removes it
 *   on sign-out.
 *
 * Discarding the previous capture is only cleanup. A failure there is logged and does not fail the
 * save: the new photo is already pending and already the preview. Cancellation is rethrown.
 *
 * @param photos store that keeps the pending profile photo.
 * @param camera discards a capture that is no longer the preview.
 * @param ioDispatcher dispatcher on which a gallery preview file is deleted.
 */
class PendingProfilePhoto(
    private val photos: PersonPhotoRepository,
    private val camera: CapturedPictureSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  /** Local preview file shown in the circle, or null when there is none. */
  var previewPath: String? = null
    private set

  /** The capture URI whose picture is the current preview, or null when it is not a capture. */
  var savedCaptureUri: String? = null
    private set

  /**
   * Saves the gallery copy [file] as the pending photo and shows it.
   *
   * On success, discards the capture behind the previous preview, if there was one. On failure,
   * deletes [file] when it is not already the preview. A failed [Result] contains the repository
   * failure, or the exception that escaped [PersonPhotoRepository.savePendingPhoto].
   */
  suspend fun saveGalleryFile(file: File): Result<Unit> =
      try {
        photos
            .savePendingPhoto(file)
            .fold(
                onSuccess = {
                  showPreview(file)
                  val previousCapture = savedCaptureUri
                  savedCaptureUri = null
                  if (previousCapture != null) discardCapture(previousCapture)
                  Result.success(Unit)
                },
                onFailure = { error ->
                  deleteIfNotPreview(file)
                  Result.failure(error)
                },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        deleteIfNotPreview(file)
        Result.failure(e)
      }

  /**
   * Saves the camera picture [file] from [uri] as the pending photo and shows it.
   *
   * On success, [uri] becomes [savedCaptureUri] and the previous capture is discarded. On failure,
   * [uri] is discarded and the current preview stays. A failed [Result] contains the repository
   * failure, or the exception that escaped [PersonPhotoRepository.savePendingPhoto].
   */
  suspend fun saveCapture(uri: String, file: File): Result<Unit> =
      try {
        photos
            .savePendingPhoto(file)
            .fold(
                onSuccess = {
                  showPreview(file)
                  rememberSavedCapture(uri)
                  Result.success(Unit)
                },
                onFailure = { error ->
                  discardCapture(uri)
                  Result.failure(error)
                },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        discardCapture(uri)
        Result.failure(e)
      }

  /**
   * Discards the saved capture and deletes the preview file. The repository's pending copy stays.
   * Does nothing when there is no preview.
   */
  suspend fun release() {
    val capture = savedCaptureUri
    val path = previewPath
    savedCaptureUri = null
    previewPath = null
    if (capture != null) discardCapture(capture)
    if (path != null) delete(path)
  }

  /** Makes [file] the preview and deletes the previous preview file when it is another one. */
  private suspend fun showPreview(file: File) {
    val previous = previewPath
    previewPath = file.path
    if (previous != null && previous != file.path) delete(previous)
  }

  /** Remembers [uri] as the capture behind the preview, discarding the previous capture. */
  private suspend fun rememberSavedCapture(uri: String) {
    val previous = savedCaptureUri
    savedCaptureUri = uri
    if (previous != null && previous != uri) discardCapture(previous)
  }

  /**
   * Deletes [file] when it is not the preview. A refused save must not remove the picture shown.
   */
  private suspend fun deleteIfNotPreview(file: File) {
    if (file.path != previewPath) delete(file.path)
  }

  /**
   * Discards the capture [uri]. A failure is logged: this is cleanup, and the caller already has
   * the outcome of the save.
   */
  private suspend fun discardCapture(uri: String) {
    try {
      camera.discard(uri)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Couldn't discard the capture", e)
    }
  }

  /** Deletes the file at [path] on [ioDispatcher]. A file that is already gone is fine. */
  private suspend fun delete(path: String) {
    withContext(ioDispatcher) { File(path).delete() }
  }

  private companion object {
    const val TAG = "PendingProfilePhoto"
  }
}
