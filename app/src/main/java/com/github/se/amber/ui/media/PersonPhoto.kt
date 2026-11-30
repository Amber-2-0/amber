// Written by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor

package com.github.se.amber.ui.media

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.PersonPhotoFile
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
 * [model] is a photo already stored for a circle. [previewFile] is a local file, used on create
 * profile before that photo is uploaded. The initial is not described as a photo: TalkBack reads
 * the letter, and the name is on the control next to it. A loaded photo is "Photo of {name}". A
 * blank [name] shows a person icon. The circle uses the theme button colors. When [onClick] is set,
 * TalkBack treats the circle as a button and reads [onClickLabel].
 *
 * @param modifier applied to the circle. A size here overrides the default, because this modifier
 *   is outside the circle's own size.
 * @param model stored photo, or null when this person has none.
 * @param previewFile local file shown instead of [model], or null.
 * @param name the person's name. The circle shows its first letter when no photo is visible.
 * @param contentDescription replaces the default description when set.
 * @param onClick called when the circle is tapped, or null when it is not a button.
 * @param onClickLabel what TalkBack says the tap does. Used only when [onClick] is set.
 * @param testTag test tag of the circle.
 */
@Composable
fun PersonPhoto(
    modifier: Modifier = Modifier,
    model: PersonPhotoFile? = null,
    previewFile: File? = null,
    name: String = "",
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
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
          .background(MaterialTheme.colorScheme.tertiary)
          .then(
              if (onClick != null) {
                Modifier.clickable(
                    onClickLabel = onClickLabel,
                    role = Role.Button,
                    onClick = onClick,
                )
              } else {
                Modifier
              }
          )
          .testTag(testTag)
          .then(
              if (description != null) Modifier.semantics { this.contentDescription = description }
              else Modifier
          ),
      contentAlignment = Alignment.Center,
  ) {
    if (painter != null) {
      Image(painter, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
}

@Composable
private fun loadedPhoto(model: Any): AsyncImagePainter? {
  val painter = rememberAsyncImagePainter(model, contentScale = ContentScale.Crop)
  val state by painter.state.collectAsStateWithLifecycle()
  return if (state is AsyncImagePainter.State.Success) painter else null
}

@Preview(showBackground = true)
@Composable
internal fun PersonPhotoPreview() = AmberAppTheme { PersonPhoto(name = "Alice") }
