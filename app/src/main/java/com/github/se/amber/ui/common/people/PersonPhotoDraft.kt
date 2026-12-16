// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Grok Build.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import android.util.Log
import com.github.se.amber.data.helpers.deleteOrWarn
import com.github.se.amber.data.media.picture.CapturedPictureSource
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Local bookkeeping for the optional add-person photo: the draft file (gallery or capture), the
 * capture URI behind it when it came from the camera, and the in-flight capture handed to the
 * camera app that has not come back yet.
 *
 * Replacing or clearing a draft deletes the previous files on [cleanupScope]. Deletion failures are
 * only logged: the user cannot act on them.
 *
 * @param captures Shared camera source, resolved here only when discarding a capture.
 * @param cleanupScope Where leftover drafts are deleted after they are replaced or cleared. Not the
 *   ViewModel scope, which ends as soon as the screen is left.
 * @param ioDispatcher Dispatcher used to delete a gallery draft file.
 */
class PersonPhotoDraft(
    private val captures: Lazy<CapturedPictureSource>,
    private val cleanupScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  /** Local file kept as the draft until it is uploaded or cleared. */
  var file: File? = null
    private set

  /** Capture URI whose picture is [file], or null when the draft came from the gallery. */
  var captureUri: String? = null
    private set

  /**
   * Capture URI handed to the camera that has not come back yet, so [clear] can discard it if the
   * screen goes away before the result.
   */
  var inFlightCapture: String? = null
    private set

  /** Tracks [uri] until the camera returns a result or the draft is cleared. */
  fun markInFlight(uri: String) {
    inFlightCapture = uri
  }

  /** Clears the pending capture if [uri] matches. Returns false for stale or duplicate results. */
  fun consumeInFlight(uri: String): Boolean {
    if (inFlightCapture != uri) return false
    inFlightCapture = null
    return true
  }

  /**
   * Keeps [file] as the draft, replacing any previous one. The previous draft is deleted on
   * [cleanupScope].
   *
   * @param file the local copy of the picture.
   * @param captureUri the add-person capture behind [file], or null when it came from the gallery.
   */
  fun remember(file: File, captureUri: String?) {
    val previousCapture = this.captureUri
    val previousFile = this.file
    this.captureUri = captureUri
    this.file = file
    cleanupScope.launch {
      if (previousCapture != null && previousCapture != captureUri) {
        discardCapture(previousCapture)
      } else if (previousCapture == null && previousFile != null && previousFile != file) {
        deleteFile(previousFile)
      }
    }
  }

  /** Clears draft references and deletes the local files on [cleanupScope]. */
  fun clear() {
    val inFlight = inFlightCapture
    val capture = captureUri
    val draft = file
    inFlightCapture = null
    captureUri = null
    file = null
    cleanupScope.launch {
      if (inFlight != null && inFlight != capture) discardCapture(inFlight)
      if (capture != null) discardCapture(capture) else if (draft != null) deleteFile(draft)
    }
  }

  /**
   * Deletes an add-person capture. A failure is only logged: the user can't act.
   *
   * @param uri the capture URI returned by [CapturedPictureSource.newCaptureUri].
   */
  suspend fun discardCapture(uri: String) {
    try {
      captures.value.discard(uri)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Couldn't discard the add-person capture", e)
    }
  }

  /**
   * Deletes a gallery draft on [ioDispatcher]. A failure is only logged.
   *
   * @param file the local copy of the gallery picture to delete.
   */
  suspend fun deleteFile(file: File) {
    withContext(ioDispatcher) { file.deleteOrWarn(TAG, "Couldn't delete the add-person draft") }
  }

  private companion object {
    const val TAG = "PersonPhotoDraft"
  }
}
