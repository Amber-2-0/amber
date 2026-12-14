// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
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

  /**
   * Shows one button of each style, and keeps the colors of the theme.
   *
   * @param darkTheme whether to use the dark theme instead of the light one.
   */
  private fun showEachStyle(darkTheme: Boolean = false) {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false, darkTheme = darkTheme) {
        colors = MaterialTheme.colorScheme
        // Known backdrop so a transparent OUTLINED fill is measurable in the screenshot.
        Surface(color = colors.background) {
          Column {
            CaregiverButtonStyle.entries.forEach {
              DisplayCaregiverButton(text = "Delete", buttonTestTag = it.name, buttonStyle = it)
            }
          }
        }
      }
    }
  }

  /**
   * The color of the button of [style] at [x] pixels from its left edge, halfway down. Close to the
   * edge, it is the border or the container, away from the text.
   */
  private fun colorAt(style: CaregiverButtonStyle, x: Int): Color {
    val pixels = composeTestRule.onNodeWithTag(style.name).captureToImage().toPixelMap()
    return pixels[x, pixels.height / 2]
  }

  @Test
  fun eachStyleHasItsColors() {
    showEachStyle()
    // Everyday actions use peach (`tertiaryContainer`); red is only for DESTRUCTIVE.
    assertEquals(colors.tertiaryContainer, colorAt(CaregiverButtonStyle.MAIN, CONTAINER_X))
    // An action that deletes is filled with the error color.
    assertEquals(colors.error, colorAt(CaregiverButtonStyle.DESTRUCTIVE, CONTAINER_X))
    // The outlined style has an error border and a transparent fill (backdrop shows through).
    assertEquals(colors.error, colorAt(CaregiverButtonStyle.OUTLINED, BORDER_X))
    assertEquals(colors.background, colorAt(CaregiverButtonStyle.OUTLINED, CONTAINER_X))
    // The neutral style uses the selected-chip tint.
    assertEquals(colors.secondaryContainer, colorAt(CaregiverButtonStyle.NEUTRAL, CONTAINER_X))
  }

  @Test
  fun eachStyleHasItsColorsInDarkTheme() {
    showEachStyle(darkTheme = true)
    // The dark theme keeps its own error color for an action that deletes.
    assertEquals(colors.error, colorAt(CaregiverButtonStyle.DESTRUCTIVE, CONTAINER_X))
    assertEquals(colors.error, colorAt(CaregiverButtonStyle.OUTLINED, BORDER_X))
    assertEquals(colors.background, colorAt(CaregiverButtonStyle.OUTLINED, CONTAINER_X))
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
    assertEquals(
        (icon.left - button.left).value,
        (button.right - text.right).value,
        CENTERING_TOLERANCE_DP,
    )
    // The default gap between the icon and the text.
    assertTrue(text.left - icon.right >= CAREGIVER_PADDING_SMALL)
  }

  private companion object {
    /** On the border of an outlined button, which is 2 dp wide. */
    const val BORDER_X = 1

    /** Inside the button, past the border and before the text. */
    const val CONTAINER_X = 24

    /** How far apart, in dp, the two sides of centered content may be, after rounding. */
    const val CENTERING_TOLERANCE_DP = 1f
  }
}
