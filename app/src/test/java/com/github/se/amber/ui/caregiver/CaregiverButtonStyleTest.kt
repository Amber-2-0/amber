// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Checks the styles of [DisplayCaregiverButton]: the color of each [CaregiverButtonStyle], the
 * outline of [CaregiverButtonStyle.OUTLINED], and an icon placed before the text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaregiverButtonStyleTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var colors: ColorScheme

  /** Shows a button of [style] in the light theme, and keeps the colors of that theme. */
  private fun showButton(style: CaregiverButtonStyle) {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false, darkTheme = false) {
        colors = MaterialTheme.colorScheme
        DisplayCaregiverButton(text = "Delete", buttonStyle = style)
      }
    }
  }

  /**
   * The color of the button at [x] pixels from its left edge, halfway down. Close to the edge, it
   * is the border or the container, away from the text.
   */
  private fun colorAt(x: Int): Color {
    val pixels =
        composeTestRule
            .onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON)
            .captureToImage()
            .toPixelMap()
    return pixels[x, pixels.height / 2]
  }

  @Test
  fun theMainStyleKeepsTheButtonColor() {
    showButton(CaregiverButtonStyle.MAIN)
    assertEquals(colors.tertiary, colorAt(CONTAINER_X))
  }

  @Test
  fun aDestructiveButtonIsFilledWithTheErrorColor() {
    showButton(CaregiverButtonStyle.DESTRUCTIVE)
    assertEquals(colors.error, colorAt(CONTAINER_X))
  }

  @Test
  fun anOutlinedButtonHasAnErrorBorderAroundTheSurface() {
    showButton(CaregiverButtonStyle.OUTLINED)
    assertEquals(colors.error, colorAt(BORDER_X))
    assertEquals(colors.surface, colorAt(CONTAINER_X))
  }

  @Test
  fun aNeutralButtonIsGray() {
    showButton(CaregiverButtonStyle.NEUTRAL)
    assertEquals(colors.tertiaryContainer, colorAt(CONTAINER_X))
  }

  @Test
  fun iconBeforeTextPutsTheIconLeftOfTheText() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayCaregiverButton(
            icon = Icons.Outlined.Delete,
            description = "Delete",
            text = "Delete",
            iconBeforeText = true,
        )
      }
    }
    val icon =
        composeTestRule
            .onNodeWithTag(DisplayCaregiverButtonTestTags.ICON, useUnmergedTree = true)
            .getBoundsInRoot()
    val text =
        composeTestRule
            .onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)
            .getBoundsInRoot()
    assertTrue(icon.right <= text.left)
    // Both are centered: the space left of the icon equals the space right of the text.
    val button =
        composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).getBoundsInRoot()
    assertEquals((icon.left - button.left).value, (button.right - text.right).value, 1f)
    assertTrue(text.left - icon.right >= 8.dp)
  }

  private companion object {
    /** On the border of an outlined button, which is 2 dp wide. */
    const val BORDER_X = 1

    /** Inside the button, past the border and before the text. */
    const val CONTAINER_X = 24
  }
}
