// Written by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor

package com.github.se.amber.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.PersonPhotoModel
import com.github.se.amber.data.media.picture.PersonPhotoRef
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import java.io.File

object PersonPhotoTestTags {
  const val PHOTO = "person_photo"
}

/**
 * A circle with a person's photo, cropped, or the first letter of [name] when there is no photo or
 * it cannot be loaded.
 *
 * [model] is a photo already stored for a circle, or a person id resolved from the active circle.
 * [previewFile] is a local file, used on create profile before that photo is uploaded. The initial
 * is not described as a photo: TalkBack reads the letter, and the name is on the control next to
 * it. A loaded photo is "Photo of {name}".
 *
 * @param modifier applied to the circle.
 * @param model stored photo, a person id, or null when this person has none.
 * @param previewFile local file shown instead of [model], or null.
 * @param name the person's name. The circle shows its first letter when no photo is visible.
 * @param contentDescription replaces the default description when set.
 * @param onClick called when the circle is tapped, or null when it is not a button.
 * @param testTag test tag of the circle.
 */
@Composable
fun PersonPhoto(
    modifier: Modifier = Modifier,
    model: PersonPhotoModel? = null,
    previewFile: File? = null,
    name: String = "",
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    testTag: String = PersonPhotoTestTags.PHOTO,
) {
  val source = previewFile ?: model
  val painter = if (source == null) null else loadedPhoto(source)
  val loadedDescription =
      if (name.isBlank()) stringResource(R.string.personPhotoDescriptionUnknown)
      else stringResource(R.string.personPhotoDescription, name)
  val description = contentDescription ?: if (painter != null) loadedDescription else null
  Box(
      modifier
          .size(SURFACE_MEDIUM)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer)
          .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
          .testTag(testTag)
          .then(
              if (description != null) Modifier.semantics { this.contentDescription = description }
              else Modifier
          ),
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
private fun loadedPhoto(model: Any): AsyncImagePainter? {
  val context = LocalPlatformContext.current
  // A ref has no path in its identity. Coil must not keep the previous bitmap for that person.
  val request =
      remember(context, model) {
        ImageRequest.Builder(context)
            .data(model)
            .apply { if (model is PersonPhotoRef) memoryCachePolicy(CachePolicy.DISABLED) }
            .build()
      }
  val painter = rememberAsyncImagePainter(request, contentScale = ContentScale.Crop)
  val state by painter.state.collectAsStateWithLifecycle()
  return if (state is AsyncImagePainter.State.Success) painter else null
}

@Preview(showBackground = true)
@Composable
private fun PersonPhotoPreview() = AmberAppTheme { PersonPhoto(name = "Alice") }
