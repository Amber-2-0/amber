// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.media

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.takeOrElse
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PICTURE_DOUBLE_TAP_ZOOM
import com.github.se.amber.ui.theme.PICTURE_MAX_ZOOM
import com.github.se.amber.ui.theme.PICTURE_NO_ZOOM
import com.github.se.amber.ui.theme.ROUND_CORNER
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
 * Displays a box with visible orange outlines around its content.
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
      shape = RoundedCornerShape(ROUND_CORNER),
      border = BorderStroke(BORDER_THICKNESS, MaterialTheme.colorScheme.outline),
  ) {
    Box(Modifier.padding(PADDING_MINI)) { content() }
  }
}

/**
 * Displays a clickable button for a person related to a media.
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
  // the column is already placed here in advance for when the profile picture will be implemented
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    DisplayPatientButton(
        modifier = modifier.padding(PADDING_MINI),
        buttonHeight = PATIENT_BUTTON_HEIGHT_SMALL,
        outlined = true,
        fillWidth = false,
        text = nameToUse,
        textStyle = MaterialTheme.typography.titleMedium,
        onClick = { onClick(person.id) },
        testTag = testTag,
    )
  }
}

@Preview(showBackground = true)
@Composable
internal fun DisplayRelatedPersonButtonPreview() {
  AmberAppTheme { DisplayRelatedPersonButton(person = Person(id = "1", firstName = "Alice")) }
}

/**
 * How far a picture is zoomed in its card, and how far it's moved. At its normal size it isn't
 * moved, and when zoomed it never moves past the card's edges.
 */
@Stable
class PictureZoomState {
  var scale by mutableFloatStateOf(PICTURE_NO_ZOOM)
    private set

  var offset by mutableStateOf(Offset.Zero)
    private set

  val isZoomed: Boolean
    get() = scale > PICTURE_NO_ZOOM

  /**
   * Zooms by [zoom] toward [centroid] and moves by [pan], within [PICTURE_MAX_ZOOM] and the card.
   * The point under the fingers stays under them, so pinching on a face in a corner zooms into the
   * face, not into the middle of the card.
   *
   * @param zoom how much to zoom: above 1 zooms in, below 1 zooms out.
   * @param pan how far the fingers moved, in pixels.
   * @param size the size of the card, in pixels. Without it, the picture can't move: the limits of
   *   a card of size zero are zero.
   * @param centroid the point between the fingers, in the card, in pixels. When it is unspecified,
   *   as when a finger goes down or up, the zoom goes toward the middle of the card.
   */
  fun transform(
      zoom: Float = PICTURE_NO_ZOOM,
      pan: Offset = Offset.Zero,
      size: IntSize = IntSize.Zero,
      centroid: Offset = Offset.Unspecified,
  ) {
    val newScale = (scale * zoom).coerceIn(PICTURE_NO_ZOOM, PICTURE_MAX_ZOOM)
    // The zoom really applied, once the limits are reached
    val applied = newScale / scale
    scale = newScale
    val center = size.center.toOffset()
    val focus = centroid.takeOrElse { center }
    // Keeps the point under the fingers where it is: the picture zooms around the card's middle
    val moved = offset * applied + (focus - center) * (PICTURE_NO_ZOOM - applied) + pan
    // How far the zoomed picture goes past each edge of the card
    val overflow = size.toSize().toOffset() * ((scale - PICTURE_NO_ZOOM) / 2)
    offset = if (isZoomed) moved.coerceWithin(overflow) else Offset.Zero
  }

  /** Zooms in to [PICTURE_DOUBLE_TAP_ZOOM], or back to the normal size when already zoomed. */
  fun toggle() {
    scale = if (isZoomed) PICTURE_NO_ZOOM else PICTURE_DOUBLE_TAP_ZOOM
    offset = Offset.Zero
  }
}

/** A [PictureZoomState] kept while the picture is shown. */
@Composable fun rememberPictureZoomState(): PictureZoomState = remember { PictureZoomState() }

/**
 * Lets the user zoom into the picture inside its card: two fingers zoom, one finger moves the
 * zoomed picture, and a double tap zooms in or back out. At the normal size, one finger is left to
 * the list, so it still scrolls.
 *
 * @param state how far the picture is zoomed; tests pass their own.
 */
fun Modifier.pinchToZoom(state: PictureZoomState): Modifier =
    clipToBounds()
        .pointerInput(state) { detectZoomAndMove(state) }
        .pointerInput(state) { detectTapGestures(onDoubleTap = { state.toggle() }) }
        .graphicsLayer {
          scaleX = state.scale
          scaleY = state.scale
          translationX = state.offset.x
          translationY = state.offset.y
        }

/**
 * Two fingers zoom toward the point between them. One finger moves the picture once it is zoomed;
 * at the normal size it is left to the list, so the list still scrolls.
 */
private suspend fun PointerInputScope.detectZoomAndMove(state: PictureZoomState) =
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false)
      do {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1 || state.isZoomed) {
          state.transform(
              event.calculateZoom(),
              event.calculatePan(),
              size,
              event.calculateCentroid(),
          )
          event.changes.forEach { if (it.positionChanged()) it.consume() }
        }
      } while (event.changes.any { it.pressed })
    }

/** @return this point moved back within [max] of the middle, on each axis. */
private fun Offset.coerceWithin(max: Offset) =
    Offset(x.coerceIn(-max.x, max.x), y.coerceIn(-max.y, max.y))

/** @return the width and the height of this size, as a point. */
private fun Size.toOffset() = Offset(width, height)
