// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Moved by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.
package com.github.se.amber.ui.caregiver.upload.media

import androidx.annotation.StringRes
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
import androidx.compose.material3.CircularProgressIndicator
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

/** Tags owned by the person selector helper. */
object DisplayWhoIsInvolvedTestTags {
  const val SELECT_PERSON_INVOLVED = "display_who_is_involved_selected_person_involved"
  const val ADD_PERSON = "display_who_is_involved_add_person"
  const val NO_PERSON_INVOLVED = "display_who_is_involved_no_person_involved"
  const val LOADING = "display_who_is_involved_loading"
  private const val PERSON_INVOLVED = "display_who_is_involved_person_involved"

  fun personInvolved(id: String): String = "${PERSON_INVOLVED}_$id"
}

/**
 * Displays selectable chips for people who are involved in a media or an appointment. Optionally
 * shows a "+" chip that opens the add-person dialog (upload screens only).
 *
 * While the people load, only the title and a loading indicator show: "no one" would be wrong, and
 * a person can only be added to a loaded circle.
 *
 * @param options The available person IDs and labels.
 * @param shownIds The IDs of the people currently selected.
 * @param toggleShownId The callback used to select or deselect a person.
 * @param onAddPerson The callback invoked when the caregiver wants to add a new person.
 * @param allowAddPerson Whether the "+" chip is shown. Appointments pass false.
 * @param titleRes The section title above the chips.
 * @param emptyRes The message when [options] is empty.
 * @param isLoading Whether the people of the care circle are still loading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DisplayWhoIsInvolved(
    // id -> label
    options: Map<String, String> = emptyMap(),
    shownIds: Set<String> = emptySet(),
    toggleShownId: (String) -> Unit = {},
    onAddPerson: () -> Unit = {},
    allowAddPerson: Boolean = true,
    @StringRes titleRes: Int = R.string.personInvolvedTitle,
    @StringRes emptyRes: Int = R.string.personInvolvedEmpty,
    isLoading: Boolean = false,
) {
  Column {
    Text(
        stringResource(titleRes),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
    )
    if (isLoading) {
      CircularProgressIndicator(
          modifier =
              Modifier.align(Alignment.CenterHorizontally)
                  .padding(CAREGIVER_PADDING_SMALL)
                  .testTag(DisplayWhoIsInvolvedTestTags.LOADING)
      )
    } else if (options.isEmpty()) {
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
              text = stringResource(emptyRes),
              color = MaterialTheme.colorScheme.onBackground,
              style = MaterialTheme.typography.bodyMedium,
          )
        }
        if (allowAddPerson) {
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
              selected = id in shownIds,
              onClick = { toggleShownId(id) },
              label = { Text(label, style = MaterialTheme.typography.labelMedium) },
              modifier = Modifier.testTag(DisplayWhoIsInvolvedTestTags.personInvolved(id)),
              colors = selectableChipColors(),
          )
        }
        if (allowAddPerson) {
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
