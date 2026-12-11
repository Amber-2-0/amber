// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import android.util.Log
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Keeps the one profile photo chosen while creating a profile.
 *
 * The photo shown in the circle is always the repository's pending copy, the file that is uploaded
 * with the circle. A picked picture is only the input of [PersonPhotoRepository.savePendingPhoto]:
 * a gallery copy is deleted and a camera capture is discarded once that save is over, whether it
 * worked or not. So the photo shown and the photo uploaded can't differ.
 *
 * [version] counts the photo changes made here. It has two jobs. The pending copy always has the
 * same path, so the screen uses [version] to tell a new photo from the previous one. And
 * [showPending] uses it to ignore a read that started before the user changed the photo.
 *
 * Deleting an input file is only cleanup. A failure there is logged and does not fail the save.
 * Cancellation is rethrown.
 *
 * @param photos store that keeps the pending profile photo.
 * @param camera discards a capture once it is saved.
 * @param ioDispatcher dispatcher on which a gallery copy is deleted.
 */
class PendingProfilePhoto(
    private val photos: PersonPhotoRepository,
    private val camera: CapturedPictureSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  /** The pending copy shown in the circle, or null when there is none. */
  var shown: File? = null
    private set

  /** How many times a save or a remove succeeded here. 0 until the user changes the photo. */
  var version = 0
    private set

  /**
   * Shows [file], the pending copy read after a relaunch.
   *
   * @return false, changing nothing, when the user saved or removed a photo since this screen
   *   opened: the read may have started before that, so its result is out of date.
   */
  fun showPending(file: File): Boolean {
    if (version != 0) return false
    shown = file
    return true
  }

  /**
   * Saves the gallery copy [file] as the pending photo and shows it, then deletes [file]. On
   * failure, the current photo stays. A failed [Result] contains the repository failure, or the
   * exception that escaped [PersonPhotoRepository.savePendingPhoto].
   */
  suspend fun saveGalleryFile(file: File): Result<Unit> =
      save(file).also { withContext(ioDispatcher) { deleteQuietly(file) } }

  /**
   * Saves the camera picture [file] from [uri] as the pending photo and shows it, then discards
   * [uri]. On failure, the current photo stays. A failed [Result] contains the repository failure,
   * or the exception that escaped [PersonPhotoRepository.savePendingPhoto].
   */
  suspend fun saveCapture(uri: String, file: File): Result<Unit> = save(file).also { discard(uri) }

  /**
   * Deletes the pending copy, so nothing is uploaded later, and shows no photo. On failure, the
   * photo stays. A failed [Result] contains the repository failure.
   */
  suspend fun removePending(): Result<Unit> =
      photos.removePendingPhoto().onSuccess {
        shown = null
        version++
      }

  /**
   * Discards the capture [uri]. A failure is logged: this is cleanup, and the caller already has
   * the outcome of the save or cancel.
   */
  suspend fun discard(uri: String) {
    try {
      camera.discard(uri)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Couldn't discard the capture", e)
    }
  }

  private suspend fun save(file: File): Result<Unit> =
      try {
        photos.savePendingPhoto(file).map { pending ->
          shown = pending
          version++
          Unit
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }

  /** Deletes [file]. A file that is already gone is fine, and a failure is only logged. */
  private fun deleteQuietly(file: File) {
    if (!file.delete() && file.exists()) Log.w(TAG, "Couldn't delete ${file.name}")
  }

  private companion object {
    const val TAG = "PendingProfilePhoto"
  }
}
