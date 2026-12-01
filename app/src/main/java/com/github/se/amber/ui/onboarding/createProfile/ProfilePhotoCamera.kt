// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import coil3.compose.rememberAsyncImagePainter
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Takes a profile photo with the camera and keeps it as the pending photo. [photos] and [pictures]
 * are read on the first [take]. [requests] emits the capture URI the camera app should write to.
 */
class ProfilePhotoCamera(
    private val photos: () -> PersonPhotoRepository,
    private val pictures: () -> CapturedPictureSource,
    private val scope: CoroutineScope,
) {
  data class State(
      val previewPath: String? = null,
      val busy: Boolean = false,
      @param:StringRes val errorRes: Int? = null,
  )

  private val _state = MutableStateFlow(State())
  val state: StateFlow<State> = _state.asStateFlow()
  private val launches = Channel<String>(Channel.BUFFERED)
  val requests: Flow<String> = launches.receiveAsFlow()
  private var pending: String? = null
  private var saved: String? = null

  /** Prepares a capture file and emits its URI. Ignored while a capture is already open. */
  fun take() {
    if (_state.value.busy) return
    _state.update { it.copy(busy = true, errorRes = null) }
    scope.launch {
      try {
        val uri = pictures().newCaptureUri(keeping = saved)
        pending = uri
        launches.send(uri)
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
   * The camera came back. [savedShot] means it wrote the file. [blocked] means a profile save or
   * sign-out started, so the file is dropped.
   */
  fun onResult(savedShot: Boolean, blocked: Boolean) {
    val uri = pending ?: return
    if (savedShot && !blocked) keepCapture(uri) else drop(uri)
  }

  /** The camera app could not be opened. */
  fun onUnavailable() {
    _state.update { it.copy(errorRes = R.string.createProfileErrorCamera) }
    pending?.let(::drop) ?: _state.update { it.copy(busy = false) }
  }

  fun clearError() {
    _state.update { it.copy(errorRes = null) }
  }

  /** Drops the capture files after the screen is gone. [cleanup] outlives this screen. */
  fun release(cleanup: CoroutineScope) {
    val pendingUri = pending
    val savedUri = saved
    if (pendingUri == null && savedUri == null) return
    cleanup.launch {
      if (savedUri != null) pictures().discard(savedUri)
      if (pendingUri != null && pendingUri != savedUri) pictures().discard(pendingUri)
    }
  }

  private fun keepCapture(uri: String) {
    pending = null
    scope.launch {
      try {
        val file = pictures().read(uri).file
        photos()
            .savePendingPhoto(file)
            .fold(
                onSuccess = { remember(file, uri) },
                onFailure = { error ->
                  pictures().discard(uri)
                  show(error)
                },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        pictures().discard(uri)
        show(e)
      } finally {
        _state.update { it.copy(busy = false) }
      }
    }
  }

  private suspend fun remember(file: File, uri: String) {
    val previous = saved
    saved = uri
    _state.update { it.copy(previewPath = file.path, errorRes = null) }
    if (previous != null && previous != uri) pictures().discard(previous)
  }

  private fun drop(uri: String) {
    if (pending == uri) pending = null
    scope.launch {
      try {
        pictures().discard(uri)
      } finally {
        _state.update { it.copy(busy = false) }
      }
    }
  }

  private fun show(error: Throwable) {
    val message =
        if (error is PersonPhotoError.CannotPreparePhoto)
            R.string.createProfileErrorCannotPreparePhoto
        else R.string.createProfileErrorPhoto
    _state.update { it.copy(errorRes = message) }
  }
}

/** Take-photo control. The preview appears once a capture has been saved. */
@Composable
fun ProfilePhotoCameraControl(
    state: ProfilePhotoCamera.State,
    enabled: Boolean,
    onTake: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    val preview = state.previewPath
    if (preview != null) {
      Image(
          rememberAsyncImagePainter(File(preview)),
          contentDescription = stringResource(R.string.createProfilePhoto),
          modifier = Modifier.size(SURFACE_MEDIUM).testTag(CreateProfileTestTags.PHOTO_PREVIEW),
          contentScale = ContentScale.Crop,
      )
    }
    if (state.busy) {
      CircularProgressIndicator(Modifier.testTag(CreateProfileTestTags.PHOTO_BUSY))
    }
    Button(
        onClick = onTake,
        enabled = enabled && !state.busy,
        modifier = Modifier.fillMaxWidth().testTag(CreateProfileTestTags.TAKE_PHOTO),
    ) {
      Text(stringResource(R.string.createProfileTakePhoto))
    }
  }
}
