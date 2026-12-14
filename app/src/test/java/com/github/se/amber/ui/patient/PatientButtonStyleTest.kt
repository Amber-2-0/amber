// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.patient

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Checks the styles of [DisplayPatientButton]: the color of each [PatientButtonStyle], and the
 * outline of [PatientButtonStyle.OUTLINED].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PatientButtonStyleTest {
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
            PatientButtonStyle.entries.forEach {
              DisplayPatientButton(text = "Go", testTag = it.name, buttonStyle = it)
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
  private fun colorAt(style: PatientButtonStyle, x: Int): Color {
    val pixels = composeTestRule.onNodeWithTag(style.name).captureToImage().toPixelMap()
    return pixels[x, pixels.height / 2]
  }

  @Test
  fun eachStyleHasItsColors() {
    showEachStyle()
    // Everyday actions use peach (`tertiaryContainer`); red is only for DESTRUCTIVE.
    assertEquals(colors.tertiaryContainer, colorAt(PatientButtonStyle.MAIN, CONTAINER_X))
    assertEquals(colors.primary, colorAt(PatientButtonStyle.DESTRUCTIVE, CONTAINER_X))
    // The outlined style has a primary border and a transparent fill (backdrop shows through).
    assertEquals(colors.primary, colorAt(PatientButtonStyle.OUTLINED, BORDER_X))
    assertEquals(colors.background, colorAt(PatientButtonStyle.OUTLINED, CONTAINER_X))
    assertEquals(colors.secondaryContainer, colorAt(PatientButtonStyle.NEUTRAL, CONTAINER_X))
    assertEquals(colors.tertiaryContainer, colorAt(PatientButtonStyle.PEACH, CONTAINER_X))
  }

  @Test
  fun eachStyleHasItsColorsInDarkTheme() {
    showEachStyle(darkTheme = true)
    assertEquals(colors.primary, colorAt(PatientButtonStyle.DESTRUCTIVE, CONTAINER_X))
    assertEquals(colors.primary, colorAt(PatientButtonStyle.OUTLINED, BORDER_X))
    assertEquals(colors.background, colorAt(PatientButtonStyle.OUTLINED, CONTAINER_X))
    assertEquals(colors.tertiaryContainer, colorAt(PatientButtonStyle.PEACH, CONTAINER_X))
  }

  private companion object {
    /** On the border of an outlined button. */
    const val BORDER_X = 1

    /** Inside the button, past the border and before the text. */
    const val CONTAINER_X = 24
  }
}
