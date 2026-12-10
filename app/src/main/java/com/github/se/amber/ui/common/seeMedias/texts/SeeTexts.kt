// Written by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common.seeMedias.texts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMedias
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasConfig
import com.github.se.amber.ui.media.DisplayTextStory
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme

/** Test tags for the title, messages, and text cards on [SeeTextsScreen]. */
object SeeTextsTestTags {
  const val NO_TEXTS = "see_texts_no_texts"
  const val ERROR = "see_texts_error"
  const val TITLE = "see_texts_title"
  const val LOADING = "see_texts_loading"

  /** Test tag of the media card under a text. */
  fun textCard(id: String = "") = "see_texts_text_card_$id"
}

/** Texts and test tags of the texts screen, given to [SeeGeneralMedias]. */
private val textsScreenConfig =
    SeeGeneralMediasConfig(
        titleRes = R.string.seeTextsTitle,
        retryRes = R.string.seeTextsRetry,
        emptyRes = R.string.seeTextsEmpty,
        titleTag = SeeTextsTestTags.TITLE,
        errorTag = SeeTextsTestTags.ERROR,
        emptyTag = SeeTextsTestTags.NO_TEXTS,
        loadingTag = SeeTextsTestTags.LOADING,
        cardTag = { id -> SeeTextsTestTags.textCard(id) },
    )

/**
 * Displays approved texts in a scrollable list. Each item shows [DisplayTextStory], then the shared
 * [com.github.se.amber.ui.media.MediaCard] for people, date and place.
 *
 * @param textViewModel provides list states for text media only.
 * @param onBackClick called when the top navigation action is selected.
 * @param onTabSelected called when a bottom navigation tab is selected.
 * @param onPersonClick navigation function called with the id of a related person when its button
 *   is clicked.
 */
@Composable
fun SeeTextsScreen(
    textViewModel: SeeTextsViewModel = viewModel(),
    onBackClick: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
    onPersonClick: (String) -> Unit = {},
) {
  val uiState by textViewModel.uiState.collectAsStateWithLifecycle()

  SeeGeneralMedias(
      uiState = uiState,
      config = textsScreenConfig,
      onRetry = textViewModel::retry,
      onErrorDismissed = textViewModel::clearErrorMsg,
      onBackClick = onBackClick,
      onTabSelected = onTabSelected,
      onPersonClick = onPersonClick,
  ) { text, _, modifier ->
    DisplayTextStory(modifier = modifier, text = text)
  }
}

/** Preview of [SeeTextsScreen] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
fun SeeTextsScreenPreview() {
  AmberAppTheme { SeeTextsScreen(onBackClick = {}, onTabSelected = {}) }
}
