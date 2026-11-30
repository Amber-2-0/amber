// Written by Alaabrine, with assistance from Cursor

package com.github.se.amber.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.PersonPhotoFile
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.SURFACE_MEDIUM

object PersonPhotoTestTags {
  const val PHOTO = "person_photo"
}

/** A circle with [model], cropped, or the first letter of [name] when the photo is missing. */
@Composable
fun PersonPhoto(
    model: PersonPhotoFile? = null,
    name: String = "",
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    testTag: String = PersonPhotoTestTags.PHOTO,
) {
  val painter = if (model == null) null else loadedPhoto(model)
  val description =
      contentDescription
          ?: if (name.isBlank()) stringResource(R.string.personPhotoDescriptionUnknown)
          else stringResource(R.string.personPhotoDescription, name)
  Box(
      modifier
          .size(SURFACE_MEDIUM)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer)
          .testTag(testTag)
          .clearAndSetSemantics { this.contentDescription = description },
      contentAlignment = Alignment.Center,
  ) {
    if (painter != null) {
      Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    } else {
      Text(
          name.trim().take(1).uppercase(LocalConfiguration.current.locales[0]),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

@Composable
private fun loadedPhoto(model: PersonPhotoFile = PersonPhotoFile("", "", "")): AsyncImagePainter? {
  val painter = rememberAsyncImagePainter(model, contentScale = ContentScale.Crop)
  val state by painter.state.collectAsStateWithLifecycle()
  return if (state is AsyncImagePainter.State.Success) painter else null
}

@Preview(showBackground = true)
@Composable
private fun PersonPhotoPreview() = AmberAppTheme { PersonPhoto(name = "Alice") }
