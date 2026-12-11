// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.data.media.picture.PersonPhotoRef
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.RELATED_PERSON_BUTTON_MAX_WIDTH
import com.github.se.amber.ui.theme.RELATED_PERSON_BUTTON_MIN_HEIGHT
import java.util.Locale

object MediaUtilsTestTags {
  const val DISPLAY_BOX = "media_utils_display_box"
}

/**
 * Transforms a [MemoryDate] into a displayable string.
 *
 * The format depends on the precision of the date:
 * - year only: "yyyy"
 * - year and month: "MM/yyyy"
 * - full date: "dd/MM/yyyy"
 *
 * A media without a date has no [MemoryDate]: the screen shows its own translated "Unknown date".
 *
 * @param date the date to transform
 * @return the string representation of the date
 */
fun memoryDateIntoString(date: MemoryDate): String {
  val month = date.month?.value ?: return "%04d".format(date.year)
  val day = date.day ?: return "%02d/%04d".format(month, date.year)
  return "%02d/%02d/%04d".format(day, month, date.year)
}

/**
 * Transforms a [GeoLocation] into a displayable string.
 *
 * It uses the place name if there is one, otherwise the coordinates (lat, lng).
 *
 * @param location the location to transform
 * @return the string representation of the location, or null when it has neither a name nor
 *   coordinates. The screen then shows its own translated "Unknown location".
 */
fun geoLocationIntoString(location: GeoLocation): String? {
  val name = location.placeName
  if (!name.isNullOrBlank()) return name

  val lat = location.lat
  val lng = location.lng
  if (lat != null && lng != null) return "%.4f, %.4f".format(Locale.US, lat, lng)

  return null
}

/**
 * Displays its content in a tinted, rounded box, which sets it apart without a border. Its tone is
 * one step above a card, so it also stands out when it is placed inside one.
 *
 * @param modifier modifier to apply to the box
 * @param content content displayed inside the box
 */
@Composable
fun DisplayBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.medium,
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      contentColor = MaterialTheme.colorScheme.onSurface,
  ) {
    Box(Modifier.padding(PATIENT_PADDING_SMALL)) { content() }
  }
}

/**
 * Displays a small icon followed by a text, such as the date or the place of a media.
 *
 * @param icon decorative icon shown before the text
 * @param text text to display
 * @param testTag test tag of the text
 */
@Composable
fun MediaInfoLabel(icon: ImageVector, text: String, testTag: String) {
  Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PADDING_MINI),
  ) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(CAREGIVER_ICON_SIZE))
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.testTag(testTag),
    )
  }
}

/**
 * Displays a clickable chip for a person related to a media: their photo, or initial, then their
 * name.
 *
 * When [Person.id] is set, the photo stored for that person in the signed-in user's active circle
 * is loaded.
 *
 * @param person the person to display
 * @param onClick called with the id of the person when the button is clicked
 * @param modifier modifier to apply to the button
 */
@Composable
fun DisplayRelatedPersonButton(
    modifier: Modifier = Modifier,
    person: Person = Person(),
    onClick: (String) -> Unit = {},
    testTag: String? = null,
) {
  val nameToUse = person.nickname?.takeIf { it.isNotBlank() } ?: person.firstName
  val stored = person.id.takeIf { it.isNotBlank() }?.let(::PersonPhotoRef)
  val colorScheme = MaterialTheme.colorScheme
  Surface(
      onClick = { onClick(person.id) },
      modifier =
          modifier
              .widthIn(max = RELATED_PERSON_BUTTON_MAX_WIDTH)
              .heightIn(min = RELATED_PERSON_BUTTON_MIN_HEIGHT)
              .testTag(testTag ?: PatientUtilsTestTags.BUTTON),
      shape = MaterialTheme.shapes.extraLarge,
      color = colorScheme.surfaceContainerHigh,
      contentColor = colorScheme.onSurface,
      border = BorderStroke(BORDER_THICKNESS, colorScheme.outline),
  ) {
    Row(
        modifier = Modifier.padding(start = PADDING_MINI, end = PATIENT_PADDING_SMALL),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PATIENT_PADDING_MINI),
    ) {
      // Its own semantics node, so its initial is not read as part of the name of the button
      PersonPhoto(
          modifier = Modifier.size(PATIENT_ICON_SIZE).semantics(mergeDescendants = true) {},
          model = stored,
          name = nameToUse,
      )
      Text(
          text = nameToUse,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(vertical = PATIENT_PADDING_MINI),
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
internal fun DisplayRelatedPersonButtonPreview() {
  AmberAppTheme { DisplayRelatedPersonButton(person = Person(id = "1", firstName = "Alice")) }
}
