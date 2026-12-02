// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class TextStoryTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun preview_showsShortAndLongTexts() {
    composeTestRule.setContent { TextStoryPreview() }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(TextStoryTestTags.storyTitle("short")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.storyBody("short")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.storyTitle("long")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TextStoryTestTags.storyBody("long")).assertIsDisplayed()
  }
}
