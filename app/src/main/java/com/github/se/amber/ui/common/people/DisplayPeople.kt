// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Moved by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Moved by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.selectableChipColors

/** Tags owned by the people picker. */
object DisplayWhoIsInvolvedTestTags {
  const val SELECT_PERSON_INVOLVED = "display_who_is_involved_selected_person_involved"
  const val ADD_PERSON = "display_who_is_involved_add_person"
  const val NO_PERSON_INVOLVED = "display_who_is_involved_no_person_involved"
  private const val PERSON_INVOLVED = "display_who_is_involved_person_involved"

  fun personInvolved(id: String): String = "${PERSON_INVOLVED}_$id"
}

/**
 * Displays selectable chips for people (e.g. who is involved in a media, or who is coming to an
 * appointment). When [onAddPerson] is non-null, shows a "+" chip that opens the add-person flow.
 *
 * @param options The available person IDs and labels.
 * @param selectedIds The IDs of the people currently selected.
 * @param onToggle The callback used to select or deselect a person.
 * @param onAddPerson The callback invoked when the caregiver wants to add a new person; null hides
 *   the "+" chip (e.g. on the appointment screen).
 * @param title The section title above the chips.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplayPeoplePicker(
    options: Map<String, String> = emptyMap(),
    selectedIds: Set<String> = emptySet(),
    onToggle: (String) -> Unit = {},
    onAddPerson: (() -> Unit)? = null,
    title: String = stringResource(R.string.personInvolvedTitle),
) {
  Column {
    Text(
        title,
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
    )
    if (options.isEmpty()) {
      Row(
          modifier =
              Modifier.fillMaxWidth()
                  .height(IntrinsicSize.Min) // Takes the height of its tallest child
                  .testTag(DisplayWhoIsInvolvedTestTags.SELECT_PERSON_INVOLVED),
          horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
            modifier =
                Modifier.weight(WEIGHT_ONE)
                    .testTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
                    .border(
                        width = BORDER_THICKNESS,
                        color = MaterialTheme.colorScheme.tertiary,
                        shape = RoundedCornerShape(ROUND_CORNER),
                    )
                    .clip(RoundedCornerShape(ROUND_CORNER))
                    .padding(CAREGIVER_PADDING_MEDIUM),
            contentAlignment = Alignment.Center,
        ) {
          Text(
              text = stringResource(R.string.personInvolvedEmpty),
              color = MaterialTheme.colorScheme.onBackground,
              style = MaterialTheme.typography.bodyMedium,
          )
        }
        if (onAddPerson != null) {
          DisplayAddPersonChip(modifier = Modifier.fillMaxHeight(), onAddPerson = onAddPerson)
        }
      }
    } else {
      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
          modifier =
              Modifier.fillMaxWidth().testTag(DisplayWhoIsInvolvedTestTags.SELECT_PERSON_INVOLVED),
      ) {
        options.forEach { (id, label) ->
          FilterChip(
              selected = id in selectedIds,
              onClick = { onToggle(id) },
              label = { Text(label, style = MaterialTheme.typography.labelMedium) },
              modifier = Modifier.testTag(DisplayWhoIsInvolvedTestTags.personInvolved(id)),
              colors = selectableChipColors(),
          )
        }
        if (onAddPerson != null) {
          DisplayAddPersonChip(
              // Extra space on top of the one between the chips, to set the "+" apart from them
              modifier = Modifier.padding(start = CAREGIVER_PADDING_SMALL),
              onAddPerson = onAddPerson,
          )
        }
      }
    }
  }
}

/**
 * Upload-oriented name for [DisplayPeoplePicker]: same look, with the "+" chip when [onAddPerson]
 * is provided.
 */
@Composable
fun DisplayWhoIsInvolved(
    options: Map<String, String> = emptyMap(),
    shownIds: Set<String> = emptySet(),
    toggleShownId: (String) -> Unit = {},
    onAddPerson: () -> Unit = {},
) {
  DisplayPeoplePicker(
      options = options,
      selectedIds = shownIds,
      onToggle = toggleShownId,
      onAddPerson = onAddPerson,
  )
}

/**
 * The "+" chip that lets the caregiver add a person to the care circle.
 *
 * @param modifier The modifier applied to the chip.
 * @param onAddPerson The callback invoked when the chip is clicked.
 */
@Composable
private fun DisplayAddPersonChip(
    modifier: Modifier = Modifier,
    onAddPerson: () -> Unit = {},
) {
  AssistChip(
      onClick = onAddPerson,
      label = { Text("+", style = MaterialTheme.typography.labelMedium) },
      modifier = modifier.testTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON),
      colors =
          AssistChipDefaults.assistChipColors(
              containerColor = MaterialTheme.colorScheme.tertiary,
              labelColor = MaterialTheme.colorScheme.onTertiary,
          ),
      border =
          AssistChipDefaults.assistChipBorder(
              enabled = true,
              borderColor = MaterialTheme.colorScheme.tertiary,
          ),
  )
}

/** Preview of [DisplayWhoIsInvolved] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayWhoIsInvolvedPreview() {
  AmberAppTheme(dynamicColor = false) { DisplayWhoIsInvolved() }
}
