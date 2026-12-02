// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.SelectedPictureReader
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saves a camera or gallery picture as the pending profile photo and keeps its preview.
 *
 * The last picture wins: there is a single preview, and each new photo that is saved deletes the
 * file of the previous one. A picture the repository refuses never replaces the preview.
 *
 * @param photos store that keeps the pending profile photo.
 * @param gallery reads a picture chosen in the gallery.
 * @param camera creates, reads and discards the files the camera app writes to.
 * @param scope scope of the save work; it ends with the screen.
 * @param ioDispatcher dispatcher on which preview files are deleted.
 */
class ProfilePhoto(
    private val photos: PersonPhotoRepository,
    private val gallery: SelectedPictureReader,
    private val camera: CapturedPictureSource,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  /**
   * What the photo circle shows.
   *
   * @param previewPath local preview file path shown in the circle, or null when there is none.
   * @param busy true while a picture is being prepared or saved.
   * @param errorRes toast string resource for the last failure, or null when there is none.
   */
  data class State(
      val previewPath: String? = null,
      val busy: Boolean = false,
      @param:StringRes val errorRes: Int? = null,
  )

  private val _state = MutableStateFlow(State())

  /** The preview, busy flag and last error of the photo. */
  val state: StateFlow<State> = _state.asStateFlow()

  private val requests = Channel<String>(Channel.BUFFERED)

  /** Capture URIs the camera app should write to, one per [take]. */
  val captureRequests: Flow<String> = requests.receiveAsFlow()

  /** The capture URI handed to the camera app that has not come back yet, or null. */
  private var pendingCapture: String? = null

  /** The capture URI whose picture is the current preview, or null when it isn't a capture. */
  private var savedCapture: String? = null

  /** Saves the gallery picture at [uri]. Ignored while a picture is already being prepared. */
  fun choose(uri: String) {
    if (!startBusy()) return
    save(
        read = { gallery.read(uri).file },
        afterSuccess = {
          savedCapture?.let { camera.discard(it) }
          savedCapture = null
        },
        afterFailure = { file ->
          if (file != null && file.path != _state.value.previewPath) delete(file.path)
        },
    )
  }

  /**
   * Prepares a capture file and emits its URI on [captureRequests]. Ignored while a picture is
   * already being prepared.
   */
  fun take() {
    if (!startBusy()) return
    scope.launch {
      try {
        val uri = camera.newCaptureUri(keeping = savedCapture)
        pendingCapture = uri
        requests.send(uri)
      } catch (e: CancellationException) {
        _state.update { it.copy(busy = false) }
        throw e
      } catch (e: Exception) {
        show(e)
        _state.update { it.copy(busy = false) }
      }
    }
  }

  /**
   * The camera app came back.
   *
   * @param saved true when the camera wrote the picture, false when the user cancelled. A cancelled
   *   capture is discarded and the current preview stays.
   */
  fun onCaptureResult(saved: Boolean) {
    val uri = pendingCapture ?: return
    if (saved) {
      pendingCapture = null
      save(
          read = { camera.read(uri).file },
          afterSuccess = { keepPreview(uri) },
          afterFailure = { camera.discard(uri) },
      )
    } else {
      drop(uri)
    }
  }

  /** The camera app could not be opened: shows the camera message and drops the capture file. */
  fun onCameraUnavailable() {
    _state.update { it.copy(errorRes = R.string.createProfileErrorCamera) }
    val uri = pendingCapture
    if (uri != null) {
      drop(uri)
    } else {
      _state.update { it.copy(busy = false) }
    }
  }

  /** Clears [State.errorRes] once the message was shown. */
  fun clearError() {
    _state.update { it.copy(errorRes = null) }
  }

  /**
   * Discards the capture files and deletes the preview file after the screen is gone. The pending
   * copy kept by the repository stays.
   *
   * @param cleanup scope that outlives this screen.
   */
  fun release(cleanup: CoroutineScope) {
    val pendingUri = pendingCapture
    val savedUri = savedCapture
    val path = _state.value.previewPath
    if (pendingUri == null && savedUri == null && path == null) return
    cleanup.launch {
      if (savedUri != null) camera.discard(savedUri)
      if (pendingUri != null && pendingUri != savedUri) camera.discard(pendingUri)
      if (path != null) delete(path)
    }
  }

  /**
   * Marks the photo busy and clears the last error.
   *
   * @return false, changing nothing, when a picture is already being prepared.
   */
  private fun startBusy(): Boolean {
    if (_state.value.busy) return false
    _state.update { it.copy(busy = true, errorRes = null) }
    return true
  }

  /**
   * Reads a picture and saves it as the pending photo, then clears the busy flag however it ends.
   *
   * @param read reads the picture to save and returns its local file.
   * @param afterSuccess runs once the file is the preview, to release what the previous photo held.
   * @param afterFailure runs when the picture could not be read or saved, with the file that was
   *   read, or null if reading failed.
   */
  private fun save(
      read: suspend () -> File,
      afterSuccess: suspend (File) -> Unit = {},
      afterFailure: suspend (File?) -> Unit = {},
  ) {
    scope.launch {
      var file: File? = null
      var kept = false
      try {
        val picture = read()
        file = picture
        photos
            .savePendingPhoto(picture)
            .fold(
                onSuccess = {
                  keep(picture)
                  kept = true
                  afterSuccess(picture)
                },
                onFailure = { error ->
                  afterFailure(picture)
                  show(error)
                },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (!kept) afterFailure(file)
        show(e)
      } finally {
        _state.update { it.copy(busy = false) }
      }
    }
  }

  /** Makes [file] the preview and deletes the previous preview file if it is another one. */
  private suspend fun keep(file: File) {
    val previous = _state.value.previewPath
    _state.update { it.copy(previewPath = file.path, errorRes = null) }
    if (previous != null && previous != file.path) delete(previous)
  }

  /** Remembers [uri] as the capture behind the preview, discarding the previous capture. */
  private suspend fun keepPreview(uri: String) {
    val previous = savedCapture
    savedCapture = uri
    if (previous != null && previous != uri) camera.discard(previous)
  }

  /** Discards the capture [uri] that won't be used, then clears the busy flag. */
  private fun drop(uri: String) {
    if (pendingCapture == uri) pendingCapture = null
    scope.launch {
      try {
        camera.discard(uri)
      } finally {
        _state.update { it.copy(busy = false) }
      }
    }
  }

  /** Shows the message that matches [error]. */
  private fun show(error: Throwable) {
    val message =
        if (error is PersonPhotoError.CannotPreparePhoto) {
          R.string.createProfileErrorCannotPreparePhoto
        } else {
          R.string.createProfileErrorPhoto
        }
    _state.update { it.copy(errorRes = message) }
  }

  /** Deletes the file at [path] on [ioDispatcher]. */
  private suspend fun delete(path: String) {
    withContext(ioDispatcher) { File(path).delete() }
  }
}
