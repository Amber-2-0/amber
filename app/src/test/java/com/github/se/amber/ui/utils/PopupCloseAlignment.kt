// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals

/** How far apart, in dp, the middle of the X and the middle of the title may be. */
private const val ALIGNMENT_TOLERANCE_DP = 0.5f

/**
 * Checks that the close X of a popup is vertically centered on its title. A title that wraps has
 * the X in the middle of its lines.
 *
 * @param closeTag test tag of the close button.
 * @param titleTag test tag of the title, or of the custom header.
 */
fun SemanticsNodeInteractionsProvider.assertCloseIsCenteredOnTitle(
    closeTag: String,
    titleTag: String,
) {
  val title = onNodeWithTag(titleTag).getUnclippedBoundsInRoot()
  val close = onNodeWithTag(closeTag).getUnclippedBoundsInRoot()
  assertEquals(
      "The close X must be centered on the title",
      ((title.top + title.bottom) / 2).value,
      ((close.top + close.bottom) / 2).value,
      ALIGNMENT_TOLERANCE_DP,
  )
}
