// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Moved by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Moved by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.compose.runtime.Composable
import com.github.se.amber.ui.common.people.DisplayWhoIsInvolved as SharedDisplayWhoIsInvolved
import com.github.se.amber.ui.common.people.DisplayWhoIsInvolvedPreview as SharedDisplayWhoIsInvolvedPreview
import com.github.se.amber.ui.common.people.DisplayWhoIsInvolvedTestTags as SharedDisplayWhoIsInvolvedTestTags

/** Upload-package alias for the shared people-picker test tags. */
typealias DisplayWhoIsInvolvedTestTags = SharedDisplayWhoIsInvolvedTestTags

/**
 * Upload-package entry point for the shared people picker. Prefer
 * [com.github.se.amber.ui.common.people.DisplayPeoplePicker] for new call sites.
 */
@Composable
fun DisplayWhoIsInvolved(
    options: Map<String, String> = emptyMap(),
    shownIds: Set<String> = emptySet(),
    toggleShownId: (String) -> Unit = {},
    onAddPerson: () -> Unit = {},
) {
  SharedDisplayWhoIsInvolved(
      options = options,
      shownIds = shownIds,
      toggleShownId = toggleShownId,
      onAddPerson = onAddPerson,
  )
}

/** Preview kept under the upload package so existing androidTests keep compiling. */
@Composable
internal fun DisplayWhoIsInvolvedPreview() {
  SharedDisplayWhoIsInvolvedPreview()
}
