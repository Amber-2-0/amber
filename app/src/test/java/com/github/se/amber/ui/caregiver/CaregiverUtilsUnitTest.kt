// Written by Yuhan YANG, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.caregiver

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.ERROR_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.MAX_CHAR_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.MAX_LINES_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.TEXT
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Unit tests for caregiver UI helpers: button layout and [DisplayTextField] messages. */
@RunWith(RobolectricTestRunner::class)
class CaregiverUtilsUnitTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun sectionTitlePreviewShowsThePeopleHeading() {
    composeTestRule.setContent { DisplayCaregiverSectionTitlePreview() }

    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule
        .onNodeWithText(context.getString(R.string.caregiverParameterPeopleSection))
        .assertIsDisplayed()
  }

  @Test
  fun sectionTitleWithAStyle_isBiggerThanTheDefaultOne() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayCaregiverSectionTitle(modifier = Modifier.testTag("default_title"), title = "A")
          DisplayCaregiverSectionTitle(
              modifier = Modifier.testTag("styled_title"),
              title = "A",
              titleStyle = MaterialTheme.typography.headlineSmall,
          )
        }
      }
    }

    val defaultHeight =
        composeTestRule.onNodeWithTag("default_title").getUnclippedBoundsInRoot().height
    val styledHeight =
        composeTestRule.onNodeWithTag("styled_title").getUnclippedBoundsInRoot().height
    assertTrue(styledHeight > defaultHeight)
  }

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
  fun displayTextField_showsErrorUnderTheFieldEvenInsideABox() {
    composeTestRule.setContent {
      AmberAppTheme {
        Box(modifier = Modifier.testTag("field_box")) {
          DisplayTextField(value = "", label = "Name", error = "Please fill this out")
        }
      }
    }

    val fieldBottom = composeTestRule.onNodeWithTag(TEXT).getUnclippedBoundsInRoot().bottom
    val errorTop = composeTestRule.onNodeWithTag(ERROR_MESSAGE).getUnclippedBoundsInRoot().top
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertTextEquals("Please fill this out")
    composeTestRule.onNodeWithText("Name", useUnmergedTree = true).assertIsDisplayed()
    assertTrue(
        "error top $errorTop should be under the field bottom $fieldBottom",
        errorTop >= fieldBottom,
    )
  }

  @Test
  fun displayTextField_showsMaxCharAfterFocus() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayTextField(value = "ab", label = "Title", maxChar = 2) }
    }

    composeTestRule.onNodeWithTag(MAX_CHAR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TEXT).performClick()
    composeTestRule.onNodeWithTag(MAX_CHAR_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun displayTextField_showsMaxLinesAfterFocus() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayTextField(
            value = "a\nb",
            label = "Title",
            maxLines = 2,
            singleLine = false,
        )
      }
    }

    composeTestRule.onNodeWithTag(MAX_LINES_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TEXT).performClick()
    composeTestRule.onNodeWithTag(MAX_LINES_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun displayTextField_emptyErrorAppearsOnlyAfterFocusWhileBlank() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayTextField(value = "", label = "Title", emptyErrorMessage = "Required")
      }
    }

    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TEXT).performClick()
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertTextEquals("Required")
  }
}
