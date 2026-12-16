// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.utils

import androidx.activity.ComponentActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.se.amber.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests [DisplayInformation]: its icon and its lines are displayed. */
@RunWith(RobolectricTestRunner::class)
class InformationUtilsTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private fun launch() {
    composeTestRule.setContent {
      DisplayInformation(
          modifier = Modifier.testTag(TAG),
          contentDescription = ICON,
          sentences = listOf(FIRST, SECOND),
      )
    }
  }

  @Test
  fun displaysTheInformation() {
    launch()
    composeTestRule.onNodeWithTag(TAG).assertIsDisplayed()
  }

  @Test
  fun displaysTheIcon() {
    launch()
    composeTestRule.onNodeWithContentDescription(ICON).assertIsDisplayed()
  }

  @Test
  fun displaysTheFirstLine() {
    launch()
    composeTestRule.onNodeWithText(FIRST).assertIsDisplayed()
  }

  @Test
  fun displaysTheSecondLine() {
    launch()
    composeTestRule.onNodeWithText(SECOND).assertIsDisplayed()
  }

  // ---------- layout and parameters ----------

  @Test
  fun displaysTheSecondLineUnderTheFirst() {
    launch()
    val first = composeTestRule.onNodeWithText(FIRST).getUnclippedBoundsInRoot()
    val second = composeTestRule.onNodeWithText(SECOND).getUnclippedBoundsInRoot()
    assertTrue(second.top >= first.bottom)
  }

  @Test
  fun centeredSentencesShareTheSameCenter() {
    composeTestRule.setContent {
      DisplayInformation(
          sentences = listOf(SHORT_SENTENCE, LONG_SENTENCE),
          textAlign = TextAlign.Center,
      )
    }
    val short = composeTestRule.onNodeWithText(SHORT_SENTENCE).getUnclippedBoundsInRoot()
    val long = composeTestRule.onNodeWithText(LONG_SENTENCE).getUnclippedBoundsInRoot()
    val shortCenter = (short.left + short.right) / 2
    val longCenter = (long.left + long.right) / 2
    assertEquals(longCenter.value, shortCenter.value, 1f)
  }

  @Test
  fun theIconHasTheRequestedSize() {
    composeTestRule.setContent {
      DisplayInformation(contentDescription = ICON, sentences = listOf(FIRST), size = ICON_SIZE)
    }
    composeTestRule.onNodeWithContentDescription(ICON).assertWidthIsEqualTo(ICON_SIZE)
  }

  @Test
  fun withACustomIconDisplaysTheIconWithItsDescription() {
    composeTestRule.setContent {
      DisplayInformation(
          icon = Icons.Default.Warning,
          contentDescription = ICON,
          sentences = listOf(FIRST),
      )
    }
    composeTestRule.onNodeWithContentDescription(ICON).assertIsDisplayed()
  }

  @Test
  fun withoutDescriptionDisplaysTheIconWithTheDefaultDescription() {
    composeTestRule.setContent { DisplayInformation() }
    composeTestRule
        .onNodeWithContentDescription(
            composeTestRule.activity.getString(R.string.displayInformationIconDefaultDescription)
        )
        .assertIsDisplayed()
  }

  // ---------- text style and color ----------

  /** The layout of the text [text], which holds the color and the style it was drawn with. */
  private fun textLayoutOf(text: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithText(text)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(layouts)
    return layouts.first()
  }

  @Test
  fun theTextUsesTheMutedColorByDefault() {
    var mutedColor = Color.Unspecified
    composeTestRule.setContent {
      mutedColor = MaterialTheme.colorScheme.outline
      DisplayInformation(sentences = listOf(FIRST))
    }
    assertEquals(mutedColor, textLayoutOf(FIRST).layoutInput.style.color)
  }

  @Test
  fun theTextUsesTheRequestedColor() {
    composeTestRule.setContent {
      DisplayInformation(sentences = listOf(FIRST), color = CUSTOM_COLOR)
    }
    assertEquals(CUSTOM_COLOR, textLayoutOf(FIRST).layoutInput.style.color)
  }

  @Test
  fun theTextUsesTheRequestedStyle() {
    composeTestRule.setContent {
      DisplayInformation(
          sentences = listOf(FIRST),
          style = TextStyle(fontSize = CUSTOM_FONT_SIZE),
      )
    }
    assertEquals(CUSTOM_FONT_SIZE, textLayoutOf(FIRST).layoutInput.style.fontSize)
  }

  // ---------- preview ----------

  @Test
  fun preview_displaysEverything() {
    composeTestRule.setContent { DisplayInformationPreview() }
    val activity = composeTestRule.activity
    composeTestRule
        .onNodeWithContentDescription(
            activity.getString(R.string.displayInformationIconDefaultDescription)
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription(activity.getString(R.string.popupDialogErrorTitle))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(activity.getString(R.string.previewInformationFirstLine))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(activity.getString(R.string.previewInformationSecondLine))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(activity.getString(R.string.previewInformationErrorMessage))
        .assertIsDisplayed()
  }

  private companion object {
    val ICON_SIZE = 30.dp
    val CUSTOM_COLOR = Color.Red
    val CUSTOM_FONT_SIZE = 20.sp

    const val TAG = "information"
    const val ICON = "icon description"
    const val FIRST = "first line"
    const val SECOND = "second line"
    const val SHORT_SENTENCE = "short"
    const val LONG_SENTENCE = "a much longer sentence"
  }
}
