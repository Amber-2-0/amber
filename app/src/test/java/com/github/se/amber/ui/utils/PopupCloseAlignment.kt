// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals

/** How far apart the middle of the X and the middle of the title line may be. */
private val ALIGNMENT_TOLERANCE = 1.dp

/**
 * Checks that the close X of a popup is centered on the first line of its title.
 *
 * The middle of the first line is read from the text layout of the title. It works the same for a
 * title of one line and for a title that wraps.
 *
 * @param closeTag test tag of the close button.
 * @param titleTag test tag of the title text.
 * @param titleTextInset space between the top of the [titleTag] node and the top of its text. It is
 *   not zero when the test tag is set before the top padding of the title.
 * @return the number of lines of the title, so a test can check that its title really wraps.
 */
fun SemanticsNodeInteractionsProvider.assertCloseIsCenteredOnFirstTitleLine(
    closeTag: String,
    titleTag: String,
    titleTextInset: Dp = 0.dp,
): Int {
  val titleNode = onNodeWithTag(titleTag, useUnmergedTree = true)
  val layouts = mutableListOf<TextLayoutResult>()
  titleNode
      .fetchSemanticsNode()
      .config[SemanticsActions.GetTextLayoutResult]
      .action
      ?.invoke(layouts)
  val layout = layouts.first()
  val density = titleNode.fetchSemanticsNode().layoutInfo.density
  val firstLineMiddle =
      with(density) { ((layout.getLineTop(0) + layout.getLineBottom(0)) / 2).toDp() }

  val titleTop = titleNode.getUnclippedBoundsInRoot().top
  val closeBounds = onNodeWithTag(closeTag).getUnclippedBoundsInRoot()
  val closeMiddle = (closeBounds.top + closeBounds.bottom) / 2
  assertEquals(
      "The close X must be centered on the first line of the title",
      (titleTop + titleTextInset + firstLineMiddle).value,
      closeMiddle.value,
      ALIGNMENT_TOLERANCE.value,
  )
  return layout.lineCount
}
