// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createProfile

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.github.se.amber.R
import com.github.se.amber.ui.theme.SURFACE_BIG
import java.io.File

/**
 * Circle for an optional profile photo: the initial of [name], or the saved preview. Tapping it
 * opens a menu to take a photo or choose one.
 *
 * @param name name typed so far, whose first letter fills an empty circle.
 * @param previewPath local preview file shown in the circle, or null when there is none.
 * @param previewVersion changes when the file at [previewPath] holds a new picture, so the circle
 *   loads it again instead of reusing the picture it already loaded from that path.
 * @param isBusy true while a picture is being chosen, taken or saved. Taps are ignored then.
 * @param enabled false to ignore taps, for example while a profile save or sign-out runs.
 * @param onTake called when the user picks Take a photo.
 * @param onChoose called when the user picks Choose a photo.
 * @param modifier modifier applied to the circle and its caption.
 * @param previewTestTag test tag for the photo circle.
 * @param busyTestTag test tag for the busy indicator.
 * @param takePhotoTestTag test tag for the Take a photo menu item.
 * @param choosePhotoTestTag test tag for the Choose a photo menu item.
 */
@Composable
fun ProfilePhotoPicker(
    name: String,
    previewPath: String?,
    previewVersion: Int,
    isBusy: Boolean,
    enabled: Boolean,
    onTake: () -> Unit,
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
    previewTestTag: String = CreateProfileTestTags.PHOTO_PREVIEW,
    busyTestTag: String = CreateProfileTestTags.PHOTO_BUSY,
    takePhotoTestTag: String = CreateProfileTestTags.TAKE_PHOTO,
    choosePhotoTestTag: String = CreateProfileTestTags.CHOOSE_PHOTO,
) {
  var menuOpen by remember { mutableStateOf(false) }
  val canOpen = enabled && !isBusy
  val description =
      stringResource(
          if (previewPath != null) R.string.createProfilePhoto else R.string.createProfilePhotoEmpty
      )
  Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(contentAlignment = Alignment.Center) {
      Box(
          Modifier.size(SURFACE_BIG)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.secondaryContainer)
              .clickable(
                  enabled = canOpen,
                  onClickLabel = stringResource(R.string.createProfileAddPhoto),
                  role = Role.Button,
                  onClick = { menuOpen = true },
              )
              .testTag(previewTestTag)
              .semantics { contentDescription = description },
          contentAlignment = Alignment.Center,
      ) {
        if (previewPath != null) {
          val context = LocalPlatformContext.current
          val request =
              remember(previewPath, previewVersion) {
                ImageRequest.Builder(context)
                    .data(File(previewPath))
                    .memoryCacheKey("$previewPath#$previewVersion")
                    .build()
              }
          Image(
              rememberAsyncImagePainter(request),
              contentDescription = null,
              modifier = Modifier.fillMaxSize(),
              contentScale = ContentScale.Crop,
          )
        } else if (name.isBlank()) {
          Icon(
              Icons.Outlined.Person,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        } else {
          Text(
              name.trim().take(1).uppercase(LocalConfiguration.current.locales[0]),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
          )
        }
      }
      if (isBusy) {
        CircularProgressIndicator(Modifier.testTag(busyTestTag))
      }
      DropdownMenu(expanded = menuOpen && canOpen, onDismissRequest = { menuOpen = false }) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.createProfileTakePhoto)) },
            onClick = {
              menuOpen = false
              onTake()
            },
            modifier = Modifier.testTag(takePhotoTestTag),
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.createProfileChoosePhoto)) },
            onClick = {
              menuOpen = false
              onChoose()
            },
            modifier = Modifier.testTag(choosePhotoTestTag),
        )
      }
    }
    Text(
        stringResource(R.string.createProfileAddPhotoOptional),
        style = MaterialTheme.typography.bodyMedium,
        // A patient reads this screen too: the text keeps the enhanced contrast
        color = MaterialTheme.colorScheme.onBackground,
    )
  }
}
