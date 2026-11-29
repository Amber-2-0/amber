// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.media

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.takeOrElse
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import com.github.se.amber.ui.theme.PICTURE_DOUBLE_TAP_ZOOM
import com.github.se.amber.ui.theme.PICTURE_MAX_ZOOM
import com.github.se.amber.ui.theme.PICTURE_NO_ZOOM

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
