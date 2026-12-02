// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.media

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.github.se.amber.ui.theme.PICTURE_DOUBLE_TAP_ZOOM
import com.github.se.amber.ui.theme.PICTURE_MAX_ZOOM
import com.github.se.amber.ui.theme.PICTURE_NO_ZOOM
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests [PictureZoomState] and [pinchToZoom]. */
@RunWith(RobolectricTestRunner::class)
class PictureZoomTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val card = IntSize(STATE_CARD_PX, STATE_CARD_PX)

  @Test
  fun zoom_staysBetweenTheNormalSizeAndTheLimit_andNeverMovesPastTheCard() {
    val state = PictureZoomState()

    state.transform(zoom = PICTURE_MAX_ZOOM * 2, size = card)
    assertEquals(PICTURE_MAX_ZOOM, state.scale)

    // Zoomed 4 times, the picture goes 1.5 cards past each edge, so it moves at most that far
    state.transform(pan = Offset(STATE_CARD_PX * 10f, -STATE_CARD_PX * 10f), size = card)
    val maxOffset = STATE_CARD_PX * (PICTURE_MAX_ZOOM - PICTURE_NO_ZOOM) / 2
    assertEquals(Offset(maxOffset, -maxOffset), state.offset)

    // Back to the normal size, it isn't moved any more
    state.transform(zoom = PICTURE_NO_ZOOM / (PICTURE_MAX_ZOOM * 2), size = card)
    assertEquals(PICTURE_NO_ZOOM, state.scale)
    assertEquals(Offset.Zero, state.offset)
    assertFalse(state.isZoomed)
  }

  @Test
  fun zoomingOut_bringsAMovedPictureBackInsideTheCard() {
    val state = PictureZoomState()
    state.transform(zoom = PICTURE_MAX_ZOOM, pan = Offset(STATE_CARD_PX * 10f, 0f), size = card)

    state.transform(zoom = PICTURE_DOUBLE_TAP_ZOOM / PICTURE_MAX_ZOOM, size = card)

    assertEquals(PICTURE_DOUBLE_TAP_ZOOM, state.scale)
    assertEquals(
        Offset(STATE_CARD_PX * (PICTURE_DOUBLE_TAP_ZOOM - PICTURE_NO_ZOOM) / 2, 0f),
        state.offset,
    )
  }

  @Test
  fun zoom_keepsThePointUnderTheFingersUnderThem() {
    val state = PictureZoomState()
    val middle = Offset(STATE_CARD_PX / 2f, STATE_CARD_PX / 2f)
    // Between the fingers: halfway from the middle of the card to its bottom right corner
    val fingers = middle * (PICTURE_DOUBLE_TAP_ZOOM - PICTURE_NO_ZOOM / 2)

    state.transform(zoom = PICTURE_DOUBLE_TAP_ZOOM, size = card, centroid = fingers)

    // The point of the picture that was under the fingers is drawn there still
    assertEquals(fingers, middle + (fingers - middle) * state.scale + state.offset)
  }

  @Test
  fun toggle_zoomsIn_thenBackToTheNormalSize() {
    val state = PictureZoomState()

    state.toggle()
    assertEquals(PICTURE_DOUBLE_TAP_ZOOM, state.scale)

    state.transform(pan = Offset(STATE_CARD_PX.toFloat(), 0f), size = card)
    state.toggle()
    assertEquals(PICTURE_NO_ZOOM, state.scale)
    assertEquals(Offset.Zero, state.offset)
  }

  @Test
  fun gestures_pinchZoomsTowardTheFingers_oneFingerScrollsTheListUnlessZoomed_andDoubleTapZoomsInAndOut() {
    val state = PictureZoomState()
    val scroll = ScrollState(0)
    composeTestRule.setContent {
      Column(Modifier.size(CARD_DP).verticalScroll(scroll)) {
        Box(Modifier.size(CARD_DP).pinchToZoom(state).testTag(PICTURE))
        Box(Modifier.size(CARD_DP))
      }
    }

    // At the normal size, one finger scrolls the list
    composeTestRule.onNodeWithTag(PICTURE).performTouchInput { swipeUp() }
    assertTrue(scroll.value > 0)
    assertFalse(state.isZoomed)
    composeTestRule.runOnIdle { runBlocking { scroll.scrollTo(0) } }

    composeTestRule.onNodeWithTag(PICTURE).performTouchInput {
      pinch(
          start0 = center - Offset(FINGER_GAP_PX, 0f),
          end0 = centerLeft,
          start1 = center + Offset(FINGER_GAP_PX, 0f),
          end1 = centerRight,
      )
    }
    assertTrue(state.isZoomed)

    // Zoomed, one finger moves the picture, not the list
    composeTestRule.onNodeWithTag(PICTURE).performTouchInput { swipeUp() }
    assertTrue(state.offset.y < 0f)
    assertEquals(0, scroll.value)

    composeTestRule.onNodeWithTag(PICTURE).performTouchInput { doubleClick() }
    assertFalse(state.isZoomed)
    composeTestRule.onNodeWithTag(PICTURE).performTouchInput { doubleClick() }
    assertEquals(PICTURE_DOUBLE_TAP_ZOOM, state.scale)

    // A pinch in the bottom right quarter zooms toward it: the picture moves up and left
    composeTestRule.onNodeWithTag(PICTURE).performTouchInput {
      val corner = center + (bottomRight - center) / 2f
      pinch(
          start0 = corner - Offset(FINGER_GAP_PX, 0f),
          end0 = corner - Offset(FINGER_GAP_PX * 2, 0f),
          start1 = corner + Offset(FINGER_GAP_PX, 0f),
          end1 = corner + Offset(FINGER_GAP_PX * 2, 0f),
      )
    }
    assertTrue(state.offset.x < 0f && state.offset.y < 0f)
  }

  private companion object {
    const val PICTURE = "test_picture"
    const val STATE_CARD_PX = 100
    const val FINGER_GAP_PX = 10f
    val CARD_DP = 200.dp
  }
}
