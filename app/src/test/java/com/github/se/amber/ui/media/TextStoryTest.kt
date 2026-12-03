// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.TEXT_STORY_COLLAPSED_MAX_LINES
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Narrow width that makes the long story wrap past the collapsed line count. */
private val LONG_STORY_WIDTH = 280.dp

/** Viewport height so the expanded story scrolls and Show less can be brought on screen. */
private val LONG_STORY_VIEWPORT_HEIGHT = 640.dp

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TextStoryTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val longBody =
      List(TEXT_STORY_COLLAPSED_MAX_LINES + 1) {
            "This is a long line of the story so that Show more appears on screen."
          }
          .joinToString("\n")

  private fun setLongStoryContent() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        Box(
            Modifier.width(LONG_STORY_WIDTH)
                .height(LONG_STORY_VIEWPORT_HEIGHT)
                .verticalScroll(rememberScrollState()),
        ) {
          DisplayTextStory(
              text = MediaItem.Text(id = "long", title = "Long story", text = longBody),
          )
        }
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun preview_showsShortAndLongTexts() {
    composeTestRule.setContent { TextStoryPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(TextStoryTestTags.title("short")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.body("short")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.title("long")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.body("long")).assertIsDisplayed()
  }

  @Test
  fun displayTextStory_withTitle_showsExactTitleAndBody() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayTextStory(
            text =
                MediaItem.Text(
                    id = "titled",
                    title = "Sunday walk",
                    text = "We went to the park.",
                ),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(TextStoryTestTags.title("titled"))
        .assertIsDisplayed()
        .assertTextEquals("Sunday walk")
    composeTestRule
        .onNodeWithTag(TextStoryTestTags.body("titled"))
        .assertIsDisplayed()
        .assertTextEquals("We went to the park.")
  }

  @Test
  fun displayTextStory_blankAndWhitespaceTitles_hideTitleKeepBody() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayTextStory(text = MediaItem.Text(id = "empty", title = "", text = "Just the body."))
        DisplayTextStory(
            text =
                MediaItem.Text(
                    id = "spaces",
                    title = "   ",
                    text = "Whitespace title should hide.",
                ),
        )
      }
    }

    composeTestRule.onAllNodesWithTag(TextStoryTestTags.title("empty")).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(TextStoryTestTags.title("spaces")).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(TextStoryTestTags.body("empty"))
        .assertIsDisplayed()
        .assertTextEquals("Just the body.")
    composeTestRule
        .onNodeWithTag(TextStoryTestTags.body("spaces"))
        .assertIsDisplayed()
        .assertTextEquals("Whitespace title should hide.")
  }

  @Test
  fun displayTextStory_modifier_isAppliedToTheRoot() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayTextStory(
            text = MediaItem.Text(id = "mod", title = "Tagged", text = "Root modifier."),
            modifier = Modifier.fillMaxWidth().testTag("text_story_root"),
        )
      }
    }

    composeTestRule.onNodeWithTag("text_story_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.title("mod")).assertTextEquals("Tagged")
    composeTestRule
        .onNodeWithTag(TextStoryTestTags.body("mod"))
        .assertTextEquals("Root modifier.")
  }

  @Test
  fun showMoreAndShowLess_toggleTheLongStoryBody() {
    setLongStoryContent()

    composeTestRule.onNodeWithTag(TextStoryTestTags.title("long")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.showMore("long")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.showLess("long")).assertDoesNotExist()

    composeTestRule.onNodeWithTag(TextStoryTestTags.showMore("long")).performClick()
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(TextStoryTestTags.showLess("long"))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.showMore("long")).assertDoesNotExist()

    composeTestRule.onNodeWithTag(TextStoryTestTags.showLess("long")).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(TextStoryTestTags.showMore("long")).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun showMoreAndShowLess_labelsAreFrench() {
    setLongStoryContent()

    composeTestRule
        .onNodeWithTag(TextStoryTestTags.showMore("long"))
        .assertIsDisplayed()
        .assertTextEquals("Voir plus")

    composeTestRule.onNodeWithTag(TextStoryTestTags.showMore("long")).performClick()
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(TextStoryTestTags.showLess("long"))
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals("Voir moins")
  }
}
