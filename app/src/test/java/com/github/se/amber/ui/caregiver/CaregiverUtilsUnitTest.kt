// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Unit tests for caregiver UI helpers: button icon-above-text layout and title wrap-content width.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaregiverUtilsUnitTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun iconAboveTextPreviewShowsTheIconAndTheLabel() {
    composeTestRule.setContent { DisplayCaregiverButtonIconAboveTextPreview() }

    composeTestRule
        .onNodeWithTag(DisplayCaregiverButtonTestTags.ICON, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun iconAboveTextIsIgnoredWhenThereIsNoIcon() {
    composeTestRule.setContent { AmberAppTheme { DisplayCaregiverButton(iconAboveText = true) } }

    composeTestRule
        .onAllNodesWithTag(DisplayCaregiverButtonTestTags.ICON, useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun title_wrapsItsContent() {
    composeTestRule.setContent {
      AmberAppTheme {
        Box(Modifier.width(300.dp)) {
          DisplayCaregiverTitle(title = "Home", modifier = Modifier.testTag(TITLE_TAG))
        }
      }
    }

    // CenterAlignedTopAppBar needs wrap-content titles; callers pass fillMaxWidth when needed.
    assertTrue(composeTestRule.onNodeWithTag(TITLE_TAG).getUnclippedBoundsInRoot().width < 300.dp)
  }

  private companion object {
    const val TITLE_TAG = "display_caregiver_title_test"
  }
}
