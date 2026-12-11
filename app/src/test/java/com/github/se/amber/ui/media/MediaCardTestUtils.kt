// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.media

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** Maximum time to wait for [MediaCardViewModel] to load the people of a card. */
const val MEDIA_CARD_LOAD_TIMEOUT_MS = 5_000L

/**
 * Expands the card of [mediaId], waits until its related person number [index] is displayed, then
 * clicks it.
 */
fun ComposeContentTestRule.clickRelatedPerson(mediaId: String, index: Int = 0) {
  onNodeWithTag(MediaCardTestTags.toggleButtonTextShow(mediaId)).performScrollTo().performClick()
  waitUntil(timeoutMillis = MEDIA_CARD_LOAD_TIMEOUT_MS) {
    onAllNodesWithTag(MediaCardTestTags.relatedItem(mediaId, index))
        .fetchSemanticsNodes()
        .isNotEmpty()
  }
  // The picture can cover the button's touch bounds while it is still loading, so the click goes
  // through the button's own action.
  onNodeWithTag(MediaCardTestTags.relatedItem(mediaId, index))
      .performSemanticsAction(SemanticsActions.OnClick)
}

/** Runs every coroutine of `Dispatchers.Main` immediately, so loading never depends on timing. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnconfinedMainDispatcherRule : TestWatcher() {
  override fun starting(description: Description) = Dispatchers.setMain(UnconfinedTestDispatcher())

  override fun finished(description: Description) = Dispatchers.resetMain()
}
