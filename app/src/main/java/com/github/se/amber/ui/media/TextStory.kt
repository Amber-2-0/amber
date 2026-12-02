// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PATIENT_BUTTON_WIDTH_BIG
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.SEE_TEXTS_COLLAPSED_MAX_LINES
import com.github.se.amber.ui.theme.darkGray

/** Test tags owned by [DisplayTextStory]. */
object TextStoryTestTags {
  /** Test tag of the optional title above the body. */
  fun storyTitle(id: String = "") = "see_texts_story_title_$id"

  /** Test tag of the story body text. */
  fun storyBody(id: String = "") = "see_texts_story_body_$id"

  /** Test tag of the Show more button for a long story. */
  fun showMore(id: String = "") = "see_texts_show_more_$id"

  /** Test tag of the Show less button for an expanded story. */
  fun showLess(id: String = "") = "see_texts_show_less_$id"
}

/**
 * Shows one text: optional title, large body, and Show more / Show less when the body is longer
 * than [SEE_TEXTS_COLLAPSED_MAX_LINES] lines.
 *
 * @param text the approved text memory to display.
 * @param modifier width and layout constraints from the caller.
 */
@Composable
fun DisplayTextStory(
    text: MediaItem.Text = MediaItem.Text(),
    modifier: Modifier = Modifier,
) {
  var expanded by rememberSaveable(text.id) { mutableStateOf(false) }
  var canToggle by rememberSaveable(text.id) { mutableStateOf(false) }
  val storyBackground =
      if (isSystemInDarkTheme()) darkGray else MaterialTheme.colorScheme.tertiaryContainer

  Column(
      modifier =
          modifier
              .border(
                  BORDER_THICKNESS,
                  MaterialTheme.colorScheme.outline,
                  RoundedCornerShape(ROUND_CORNER),
              )
              .clip(RoundedCornerShape(ROUND_CORNER))
              .background(storyBackground)
              .padding(PATIENT_PADDING_SMALL),
      verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
  ) {
    if (text.title.isNotBlank()) {
      Text(
          text = text.title,
          color = MaterialTheme.colorScheme.primary,
          style = MaterialTheme.typography.headlineSmall,
          modifier = Modifier.fillMaxWidth().testTag(TextStoryTestTags.storyTitle(text.id)),
      )
    }
    Text(
        text = text.text,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = if (expanded) Int.MAX_VALUE else SEE_TEXTS_COLLAPSED_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout ->
          if (!expanded && layout.hasVisualOverflow) {
            canToggle = true
          }
        },
        modifier = Modifier.fillMaxWidth().testTag(TextStoryTestTags.storyBody(text.id)),
    )
    if (canToggle || expanded) {
      val showMore = !expanded
      DisplayPatientButton(
          modifier = Modifier.padding(start = PATIENT_PADDING_MINI),
          buttonHeight = PATIENT_BUTTON_HEIGHT_SMALL,
          buttonWidth = PATIENT_BUTTON_WIDTH_BIG,
          fillWidth = false,
          text =
              stringResource(
                  if (showMore) R.string.seeTextsShowMore else R.string.seeTextsShowLess,
              ),
          textStyle = MaterialTheme.typography.titleMedium,
          onClick = { expanded = !expanded },
          testTag =
              if (showMore) TextStoryTestTags.showMore(text.id)
              else TextStoryTestTags.showLess(text.id),
      )
    }
  }
}

private const val PREVIEW_LONG_STORY_LINES = 8

private val previewLongBody =
    List(PREVIEW_LONG_STORY_LINES) {
          "This text is long enough for Show more to appear in the preview."
        }
        .joinToString("\n")

/** The short and long texts shown by [TextStoryPreview]. */
@Composable
private fun TextStoryPreviewContent() {
  Column(verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_MEDIUM)) {
    DisplayTextStory(
        text =
            MediaItem.Text(
                id = "short",
                title = "Market day",
                text = "We bought fruit and flowers together.",
            ),
    )
    DisplayTextStory(
        text = MediaItem.Text(id = "long", title = "A long text", text = previewLongBody),
    )
  }
}

/** Preview of [DisplayTextStory] with a short text and a long one. */
@Preview(showBackground = true, name = "Text story")
@Composable
internal fun TextStoryPreview() {
  AmberAppTheme(dynamicColor = false) { TextStoryPreviewContent() }
}
