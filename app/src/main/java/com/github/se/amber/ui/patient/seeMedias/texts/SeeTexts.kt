// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.patient.seeMedias.texts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.patient.seeMedias.medias.SeeGeneralMedias
import com.github.se.amber.ui.patient.seeMedias.medias.SeeGeneralMediasConfig
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL

/** Test tags for the title, messages, and text cards on [SeeTextsScreen]. */
object SeeTextsTestTags {
  const val NO_TEXTS = "see_texts_no_texts"
  const val ERROR = "see_texts_error"
  const val TITLE = "see_texts_title"
  const val LOADING = "see_texts_loading"

  /** Test tag of the media card under a text story. */
  fun textCard(id: String = "") = "see_texts_text_card_$id"

  /** Test tag of the optional story title above the body. */
  fun storyTitle(id: String = "") = "see_texts_story_title_$id"

  /** Test tag of the story body text. */
  fun storyBody(id: String = "") = "see_texts_story_body_$id"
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
 * Displays approved text stories in a scrollable list. Each item shows the optional story title,
 * the full body in large text via [DisplayTextStory], then the shared
 * [com.github.se.amber.ui.media.MediaCard] for people, date and place.
 *
 * [DisplayTextStory] stays in this file while [SeeTextsScreen] is the only caller; move it under
 * `ui/media` (with its own Preview) when another screen needs the same layout.
 *
 * @param textViewModel provides list states for text media only.
 * @param onBackClick called when the top navigation action is selected.
 * @param onTabSelected called when a bottom navigation tab is selected.
 * @param onPersonClick navigation function called with the id of a related person when its button
 *   is clicked.
 */
@NonRestartableComposable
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
      onErrorShown = textViewModel::clearErrorMsg,
      onBackClick = onBackClick,
      onTabSelected = onTabSelected,
      onPersonClick = onPersonClick,
  ) { text, _, modifier ->
    DisplayTextStory(text = text, modifier = modifier)
  }
}

/**
 * Shows one text story: optional title and the full body.
 *
 * A blank or whitespace-only [MediaItem.Text.title] is omitted so the body stays the first visible
 * line.
 *
 * @param modifier width and layout constraints from [SeeGeneralMedias].
 * @param text the approved text memory to display.
 */
@NonRestartableComposable
@Composable
fun DisplayTextStory(
    modifier: Modifier = Modifier,
    text: MediaItem.Text = MediaItem.Text(),
) {
  Column(
      modifier = modifier,
      verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
  ) {
    if (text.title.isNotBlank()) {
      Text(
          text = text.title,
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.fillMaxWidth().testTag(SeeTextsTestTags.storyTitle(text.id)),
      )
    }
    Text(
        text = text.text,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().testTag(SeeTextsTestTags.storyBody(text.id)),
    )
  }
}

/** Preview of [SeeTextsScreen] using the Amber application theme (like See Pictures). */
@Preview(showBackground = true)
@Composable
fun SeeTextsScreenPreview() {
  AmberAppTheme { SeeTextsScreen(onBackClick = {}, onTabSelected = {}) }
}
