// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.patient.seeMedias

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SeeMediasScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var viewModel: SeeMediasViewModel

  @Before
  fun setUp() {
    viewModel = SeeMediasViewModel()
  }

  @Test
  fun screen_displaysTitleButtonsAndBottomNavigation() {
    composeTestRule.setContent { SeeMediasScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.TITLE)
        .assertIsDisplayed() // Title is at the top so we don't scroll

    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.PICTURES_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.AUDIOS_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()

    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.TEXTS_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()

    // Same navigation-row look as PatientHome: full-width buttons with a trailing chevron.
    composeTestRule
        .onAllNodesWithTag(PatientUtilsTestTags.BUTTON_CHEVRON, useUnmergedTree = true)
        .assertCountEquals(3)

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun buttons_areStackedWithTheSameWidth() {
    composeTestRule.setContent { SeeMediasScreen(viewModel = viewModel) }

    val pictures =
        composeTestRule.onNodeWithTag(SeeMediasTestTags.PICTURES_BUTTON).getUnclippedBoundsInRoot()
    val audios =
        composeTestRule.onNodeWithTag(SeeMediasTestTags.AUDIOS_BUTTON).getUnclippedBoundsInRoot()

    // Two choices of the same weight: neither is wider, and they never share a line
    assertEquals(pictures.left, audios.left)
    assertEquals(pictures.right, audios.right)
    assertTrue("audios must be under pictures", pictures.bottom <= audios.top)
  }

  @Test
  fun clickingButtons_triggersTheMatchingCallbackOnly() {
    var pictureClicks = 0
    var audioClicks = 0
    var textClicks = 0

    composeTestRule.setContent {
      SeeMediasScreen(
          viewModel = viewModel,
          onSeePictureClick = { pictureClicks++ },
          onSeeAudioClick = { audioClicks++ },
          onSeeTextClick = { textClicks++ },
      )
    }

    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.PICTURES_BUTTON)
        .performScrollTo()
        .performClick()
    assertEquals(listOf(1, 0, 0), listOf(pictureClicks, audioClicks, textClicks))

    composeTestRule.onNodeWithTag(SeeMediasTestTags.AUDIOS_BUTTON).performScrollTo().performClick()
    assertEquals(listOf(1, 1, 0), listOf(pictureClicks, audioClicks, textClicks))

    composeTestRule.onNodeWithTag(SeeMediasTestTags.TEXTS_BUTTON).performScrollTo().performClick()
    assertEquals(listOf(1, 1, 1), listOf(pictureClicks, audioClicks, textClicks))
  }

  @Test
  fun clickingHomeTab_triggersOnTabSelected() {
    var selectedTab: Tab? = null

    composeTestRule.setContent {
      SeeMediasScreen(
          viewModel = viewModel,
          onTabSelected = { selectedTab = it },
      )
    }

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()

    assertEquals(PatientTab.Home, selectedTab)
  }

  @Test
  fun screen_withDefaultParameters_doesNotCrashOnClick() {
    // Default callbacks are no-ops, and the default viewModel() is provided by the activity.
    composeTestRule.setContent { SeeMediasScreen() }

    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.PICTURES_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(SeeMediasTestTags.AUDIOS_BUTTON).performScrollTo().performClick()
    composeTestRule.onNodeWithTag(SeeMediasTestTags.TEXTS_BUTTON).performScrollTo().performClick()

    composeTestRule.onNodeWithTag(SeeMediasTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench() {
    composeTestRule.setContent { SeeMediasScreen(viewModel = viewModel) }

    val context = ApplicationProvider.getApplicationContext<Context>()
    composeTestRule
        .onNodeWithTag(SeeMediasTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.seeMediasTitle))
    composeTestRule.onNodeWithText(context.getString(R.string.seeMediasPictures)).assertExists()
    composeTestRule.onNodeWithText(context.getString(R.string.seeMediasTexts)).assertExists()
    composeTestRule.onNodeWithText(context.getString(R.string.seeMediasAudios)).assertExists()
  }
}
