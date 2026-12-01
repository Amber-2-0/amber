// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import coil3.compose.rememberAsyncImagePainter
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.ui.theme.SURFACE_BIG
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Saves a gallery picture as the pending profile photo and keeps a local preview. [photos] and
 * [pictures] are read on the first [select]. Leaving the screen deletes the preview only.
 */
class ProfilePhotoGallery(
    private val photos: () -> PersonPhotoRepository,
    private val pictures: () -> SelectedPictureReader,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
  /** [previewPath] is the local file in the circle, or null. */
  data class State(
      val previewPath: String? = null,
      val busy: Boolean = false,
      @param:StringRes val errorRes: Int? = null,
  )

  private val _state = MutableStateFlow(State())
  val state: StateFlow<State> = _state.asStateFlow()

  /** Copies the picture at [uri]. Ignored while a copy is already running. */
  fun select(uri: String) {
    if (_state.value.busy) return
    _state.update { it.copy(busy = true, errorRes = null) }
    scope.launch { save(uri) }
  }

  fun clearError() {
    _state.update { it.copy(errorRes = null) }
  }

  /** Deletes the preview after the screen is gone. [cleanup] outlives this screen's scope. */
  fun release(cleanup: CoroutineScope) {
    val path = _state.value.previewPath ?: return
    cleanup.launch { delete(path) }
  }

  private suspend fun save(uri: String) {
    try {
      val file = pictures().read(uri).file
      photos()
          .savePendingPhoto(file)
          .fold(
              onSuccess = { keep(file) },
              onFailure = { error ->
                if (file.path != _state.value.previewPath) delete(file.path)
                show(error)
              },
          )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      show(e)
    } finally {
      _state.update { it.copy(busy = false) }
    }
  }

  private suspend fun keep(file: File) {
    val previous = _state.value.previewPath
    _state.update { it.copy(previewPath = file.path, errorRes = null) }
    if (previous != null && previous != file.path) delete(previous)
  }

  private fun show(error: Throwable) {
    val message =
        if (error is PersonPhotoError.CannotPreparePhoto) {
          R.string.createProfileErrorCannotPreparePhoto
        } else {
          R.string.createProfileErrorPhoto
        }
    _state.update { it.copy(errorRes = message) }
  }

  private suspend fun delete(path: String) {
    withContext(ioDispatcher) { File(path).delete() }
  }
}

/** Circle for an optional gallery photo: the initial of [name], or the picked file. */
@Composable
fun ProfilePhotoGalleryPicker(
    name: String,
    state: ProfilePhotoGallery.State,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onChoose: () -> Unit,
) {
  val description =
      stringResource(
          if (state.previewPath != null) R.string.createProfilePhoto
          else R.string.createProfilePhotoEmpty
      )
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(contentAlignment = Alignment.Center) {
      Box(
          Modifier.size(SURFACE_BIG)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.tertiary)
              .clickable(
                  enabled = enabled && !state.busy,
                  onClickLabel = stringResource(R.string.createProfileAddPhoto),
                  role = Role.Button,
                  onClick = onChoose,
              )
              .testTag(CreateProfileTestTags.PHOTO_PREVIEW)
              .semantics { contentDescription = description },
          contentAlignment = Alignment.Center,
      ) {
        val preview = state.previewPath
        if (preview != null) {
          Image(
              rememberAsyncImagePainter(File(preview)),
              contentDescription = null,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
          )
        } else if (name.isBlank()) {
          Icon(
              Icons.Outlined.Person,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onTertiary,
          )
        } else {
          Text(
              name.trim().take(1).uppercase(LocalConfiguration.current.locales[0]),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onTertiary,
          )
        }
      }
      if (state.busy) {
        CircularProgressIndicator(Modifier.testTag(CreateProfileTestTags.PHOTO_BUSY))
      }
    }
    Text(
        stringResource(R.string.createProfileAddPhotoOptional),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.outline,
    )
  }
}
