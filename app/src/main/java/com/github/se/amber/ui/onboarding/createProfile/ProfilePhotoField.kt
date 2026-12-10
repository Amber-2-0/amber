// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.github.se.amber.ui.media.rememberCameraActions
import kotlinx.coroutines.flow.Flow

/**
 * Profile photo circle wired to the gallery picker and camera.
 *
 * Renders [ProfilePhotoPicker] and owns the PickVisualMedia launcher, [rememberCameraActions], and
 * collection of [captureRequests]. Callers pass state and callbacks only; error toasts stay on the
 * screen.
 *
 * @param name name typed so far, whose first letter fills an empty circle.
 * @param previewPath local preview file shown in the circle, or null when there is none.
 * @param previewVersion changes when the file at [previewPath] holds a new picture.
 * @param isBusy true while a picture is being chosen, taken or saved.
 * @param enabled false to ignore taps, for example while a save or sign-out runs.
 * @param onTake called when the user picks Take a photo.
 * @param onOpenGallery marks the photo busy and returns true when the gallery may open.
 * @param onGalleryResult called with the chosen URI string, or null when the user cancelled.
 * @param onGalleryUnavailable called when no gallery app could be opened.
 * @param onPictureCaptured the camera wrote the picture at this URI.
 * @param onCaptureCancelled the user left the camera without a picture, at this URI.
 * @param onCameraUnavailable no camera app could be opened for this URI.
 * @param captureRequests emits capture URIs that should open the camera.
 * @param modifier modifier applied to the photo picker.
 * @param previewTestTag test tag for the photo circle.
 * @param busyTestTag test tag for the busy indicator.
 * @param takePhotoTestTag test tag for the Take a photo menu item.
 * @param choosePhotoTestTag test tag for the Choose a photo menu item.
 */
@Composable
fun ProfilePhotoField(
    name: String,
    previewPath: String?,
    previewVersion: Int = 0,
    isBusy: Boolean,
    enabled: Boolean,
    onTake: () -> Unit,
    onOpenGallery: () -> Boolean,
    onGalleryResult: (String?) -> Unit,
    onGalleryUnavailable: () -> Unit,
    onPictureCaptured: (String) -> Unit,
    onCaptureCancelled: (String) -> Unit,
    onCameraUnavailable: (String) -> Unit,
    captureRequests: Flow<String>,
    modifier: Modifier = Modifier,
    previewTestTag: String = CreateProfileTestTags.PHOTO_PREVIEW,
    busyTestTag: String = CreateProfileTestTags.PHOTO_BUSY,
    takePhotoTestTag: String = CreateProfileTestTags.TAKE_PHOTO,
    choosePhotoTestTag: String = CreateProfileTestTags.CHOOSE_PHOTO,
) {
  val galleryLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        onGalleryResult(uri?.toString())
      }
  val camera =
      rememberCameraActions(
          onPictureCaptured = onPictureCaptured,
          onCaptureCancelled = onCaptureCancelled,
          onCameraUnavailable = onCameraUnavailable,
      )
  LaunchedEffect(camera) { captureRequests.collect(camera.openCamera) }

  ProfilePhotoPicker(
      name = name,
      previewPath = previewPath,
      previewVersion = previewVersion,
      isBusy = isBusy,
      enabled = enabled,
      onTake = onTake,
      onChoose = {
        if (onOpenGallery()) {
          openGalleryPicker(
              launch = {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              onUnavailable = onGalleryUnavailable,
          )
        }
      },
      modifier = modifier,
      previewTestTag = previewTestTag,
      busyTestTag = busyTestTag,
      takePhotoTestTag = takePhotoTestTag,
      choosePhotoTestTag = choosePhotoTestTag,
  )
}

/**
 * Runs [launch] to open the gallery picker. Calls [onUnavailable] when no gallery app can handle
 * it.
 */
internal fun openGalleryPicker(launch: () -> Unit, onUnavailable: () -> Unit) {
  try {
    launch()
  } catch (_: ActivityNotFoundException) {
    onUnavailable()
  } catch (_: SecurityException) {
    onUnavailable()
  }
}
