// Written by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Grok Build.

package com.github.se.amber.ui.navigation

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.amber.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TopNavigationMenuTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun string(id: Int) =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  /** Fake callback: counts how many times the back action was triggered. */
  private class FakeBackHandler {
    var clickCount = 0
      private set

    fun onBackClick() {
      clickCount++
    }
  }

  private fun setMenu(
      action: TopNavigationAction = TopNavigationAction.CANCEL,
      handler: FakeBackHandler = FakeBackHandler(),
  ) {
    composeTestRule.setContent {
      TopNavigationMenu(action = action, onBackClick = handler::onBackClick)
    }
  }

  // ---------- Display ----------

  @Test
  fun rootIsDisplayed() {
    setMenu()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
  }

  @Test
  fun titleIsDisplayed() {
    setMenu()
    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun backButtonIsDisplayed() {
    setMenu()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
  }

  @Test
  fun dividerIsDisplayed() {
    setMenu()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.DIVIDER).assertIsDisplayed()
  }

  // ---------- Title text mapping ----------
  @Test
  fun cancelActionDisplaysCancelText() {
    setMenu(action = TopNavigationAction.CANCEL)
    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals(string(R.string.navigationCancel))
  }

  @Test
  fun signOutActionDisplaysSignOutText() {
    setMenu(action = TopNavigationAction.SIGN_OUT)
    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE, useUnmergedTree = true)
        .assertTextEquals(string(R.string.navigationSignOut))
  }

  // ---------- Back button state ----------
  @Test
  fun backButtonHasClickAction() {
    setMenu()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertHasClickAction()
  }

  // ---------- Callback behaviour ----------

  @Test
  fun backClickIsNotTriggeredWithoutInteraction() {
    val handler = FakeBackHandler()
    setMenu(handler = handler)

    assertEquals(0, handler.clickCount)
  }

  @Test
  fun clickingBackWithCancelActionInvokesCallbackOnce() {
    val handler = FakeBackHandler()
    setMenu(handler = handler)

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, handler.clickCount)
  }

  @Test
  fun clickingBackWithSignOutActionInvokesCallbackOnce() {
    val handler = FakeBackHandler()
    setMenu(action = TopNavigationAction.SIGN_OUT, handler = handler)

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, handler.clickCount)
  }
}
