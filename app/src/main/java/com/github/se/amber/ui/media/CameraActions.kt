// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.net.toUri

/**
 * Opens the camera app on a capture URI.
 *
 * The pending URI is remembered by the composition, so it survives Android killing the app while
 * the camera is in front. The camera's result only says whether it succeeded, not which file it was
 * for, so every callback receives that URI.
 *
 * @property openCamera Opens the camera app, which saves its picture to the given URI.
 */
internal class CameraActions(val openCamera: (String) -> Unit)

/**
 * Connects the camera app to the three callbacks. Callers must request the CAMERA permission before
 * [CameraActions.openCamera]: once CAMERA is declared, Android refuses the intent until it is
 * granted.
 *
 * @param onPictureCaptured the camera wrote the picture at this URI.
 * @param onCaptureCancelled the user left the camera without a picture, at this URI.
 * @param onCameraUnavailable no camera app could be opened for this URI.
 */
@Composable
internal fun rememberCameraActions(
    onPictureCaptured: (String) -> Unit,
    onCaptureCancelled: (String) -> Unit,
    onCameraUnavailable: (String) -> Unit,
): CameraActions {
  // Saved because the system can kill the app while the camera is in front, and the camera's
  // result only says whether it succeeded, not which file it was for
  var pendingCaptureUri by rememberSaveable { mutableStateOf<String?>(null) }
  val onCaptured by rememberUpdatedState(onPictureCaptured)
  val onCancelled by rememberUpdatedState(onCaptureCancelled)
  val onUnavailable by rememberUpdatedState(onCameraUnavailable)

  val cameraLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCaptureUri ?: return@rememberLauncherForActivityResult
        pendingCaptureUri = null
        if (saved) onCaptured(uri) else onCancelled(uri)
      }

  return remember(cameraLauncher) {
    CameraActions(
        openCamera = { uri ->
          fun cameraUnavailable() {
            pendingCaptureUri = null
            onUnavailable(uri)
          }
          pendingCaptureUri = uri
          try {
            cameraLauncher.launch(uri.toUri())
          } catch (_: ActivityNotFoundException) {
            cameraUnavailable()
          } catch (_: SecurityException) {
            // CAMERA declared but not granted, or a dependency also declares CAMERA
            cameraUnavailable()
          }
        }
    )
  }
}
