// Written by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.navigation

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class TopNavigationMenuRobolectricTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  @Test
  fun defaultActionIsCancelWhenOmitted() {
    composeTestRule.setContent { AmberAppTheme { TopNavigationMenu() } }

    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.navigationCancel))
  }

  @Test
  fun signOutHasItsOwnIconAndTheOtherActionsAnArrow() {
    assertEquals(Icons.AutoMirrored.Outlined.Logout, TopNavigationAction.SIGN_OUT.icon)
    assertEquals(Icons.AutoMirrored.Outlined.ArrowBack, TopNavigationAction.CANCEL.icon)
    assertEquals(Icons.AutoMirrored.Outlined.ArrowBack, TopNavigationAction.GO_BACK.icon)
  }

  @Test
  fun defaultOnBackClickIsNoOp() {
    composeTestRule.setContent { AmberAppTheme { TopNavigationMenu() } }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
  }

  @Test
  fun signOutActionIsDisplayedWhenProvided() {
    var backClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        TopNavigationMenu(
            action = TopNavigationAction.SIGN_OUT,
            onBackClick = { backClicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals(string(R.string.navigationSignOut))
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backClicks)
  }

  @Test
  fun previewRendersWithoutCrashing() {
    composeTestRule.setContent { TopNavigationMenuPreview() }

    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.navigationCancel))
  }

  @Test
  fun topBarWithoutAnActionShowsOnlyTheTitle() {
    composeTestRule.setContent {
      AmberAppTheme { AmberTopBar { Text("Screen", Modifier.testTag(SCREEN_TITLE)) } }
    }

    composeTestRule.onNodeWithTag(AmberTopBarTestTags.TOP_BAR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SCREEN_TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU)
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertDoesNotExist()
  }

  @Test
  fun topBarWithAnActionShowsTheBackArrowBesideTheTitle() {
    var backClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        AmberTopBar(action = TopNavigationAction.CANCEL, onBackClick = { backClicks++ }) {
          Text("Screen", Modifier.testTag(SCREEN_TITLE))
        }
      }
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    val backBounds =
        composeTestRule
            .onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON)
            .getUnclippedBoundsInRoot()
    val titleBounds = composeTestRule.onNodeWithTag(SCREEN_TITLE).getUnclippedBoundsInRoot()
    assertTrue(
        "The back arrow is on the same row as the title",
        backBounds.top < titleBounds.bottom && backBounds.bottom > titleBounds.top,
    )
    assertTrue(
        "The back arrow is to the left of the title center",
        backBounds.left < titleBounds.left + (titleBounds.right - titleBounds.left) / 2,
    )

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backClicks)
  }

  @Test
  fun topBarPreviewRendersWithoutCrashing() {
    composeTestRule.setContent { AmberTopBarPreview() }

    composeTestRule.onNodeWithTag(AmberTopBarTestTags.TOP_BAR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun labelsAreInFrenchWhenThePhoneIsInFrench() {
    composeTestRule.setContent { AmberAppTheme { TopNavigationMenu() } }

    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals("Annuler")
  }

  @Test
  @Config(qualifiers = "fr")
  fun goBackLabelIsInFrenchWhenThePhoneIsInFrench() {
    composeTestRule.setContent {
      AmberAppTheme { TopNavigationMenu(action = TopNavigationAction.GO_BACK) }
    }

    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals("Retour")
  }

  @Test
  @Config(qualifiers = "de")
  fun labelsFallBackToEnglishForAnUnsupportedLanguage() {
    composeTestRule.setContent { AmberAppTheme { TopNavigationMenu() } }

    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals("Cancel")
  }

  // ---------- CancelTopBar ----------

  @Test
  fun cancelTopBar_showsBackArrowAndCaregiverTitle_andInvokesOnBackClick() {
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
  fun cancelTopBar_showCancelFalse_hidesBackArrow_andKeepsTitle() {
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
  fun cancelTopBar_showTitleFalse_hidesTitle_andKeepsBackArrow() {
    composeTestRule.setContent {
      AmberAppTheme { CancelTopBar(title = "Guiding", titleTestTag = TITLE_TAG, showTitle = false) }
    }

    composeTestRule.onNodeWithTag(TITLE_TAG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
  }

  @Test
  fun cancelTopBar_defaultActionShowsBackArrow() {
    composeTestRule.setContent { AmberAppTheme { CancelTopBar() } }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TITLE).assertDoesNotExist()
  }

  @Test
  fun cancelTopBar_goBackActionShowsBackArrow_andInvokesOnBackClick() {
    var backClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        CancelTopBar(action = TopNavigationAction.GO_BACK, onBackClick = { backClicks++ })
      }
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backClicks)
  }

  @Test
  fun cancelTopBar_previewRendersWithoutCrashing() {
    composeTestRule.setContent { CancelTopBarPreview() }

    composeTestRule
        .onNodeWithTag(CancelTopBarTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals("Title")
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
  }

  private companion object {
    const val SCREEN_TITLE = "screen_title"
    const val TITLE_TAG = "cancel_top_bar_test_title"
  }
}
