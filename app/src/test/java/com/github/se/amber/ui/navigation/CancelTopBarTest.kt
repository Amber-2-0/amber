// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.navigation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Covers [CancelTopBar] caregiver/patient titles, cancel visibility, and back clicks. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CancelTopBarTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun showsCancelMenuAndCaregiverTitle_andInvokesOnBackClick() {
    var backClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        CancelTopBar(
            title = "Upload",
            titleTestTag = TITLE_TAG,
            onBackClick = { backClicks++ },
        )
      }
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TITLE_TAG).assertIsDisplayed().assertTextEquals("Upload")
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backClicks)
  }

  @Test
  fun patientTitleIsUsed_andCancelCanBeHidden() {
    composeTestRule.setContent {
      AmberAppTheme {
        CancelTopBar(
            title = "Delete",
            titleTestTag = TITLE_TAG,
            isPatient = true,
            showCancel = false,
        )
      }
    }

    composeTestRule.onNodeWithTag(TITLE_TAG).assertIsDisplayed().assertTextEquals("Delete")
    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU)
        .assertDoesNotExist()
  }

  @Test
  fun previewRendersWithoutCrashing() {
    composeTestRule.setContent { CancelTopBarPreview() }

    composeTestRule
        .onNodeWithTag(CancelTopBarTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Title")
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
  }

  private companion object {
    const val TITLE_TAG = "cancel_top_bar_test_title"
  }
}
