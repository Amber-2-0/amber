// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.picker

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.github.se.amber.R
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.DATE_PICKER_LIST_HEIGHT_FRACTION
import com.github.se.amber.ui.theme.MAX_VISIBLE_ITEM
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.utils.PopupDialog

/**
 * Displays the choices for one scrollable picker column in a snap-scrolling popup.
 *
 * The first visible row is the current selection. Tapping a row selects it immediately; the Done
 * action selects the first visible row. The caller handles closing the popup after selection.
 *
 * @param title title shown at the top of the popup.
 * @param items choices displayed in list order.
 * @param initialIndex index shown when the popup opens.
 * @param dialogTestTag test tag for the dialog root.
 * @param titleTestTag test tag for the dialog title.
 * @param listTestTag test tag for the scrollable list.
 * @param doneTestTag test tag for the Done action.
 * @param cancelTestTag test tag for the Cancel / dismiss action.
 * @param itemTestTag builds the test tag for the choice at [index].
 * @param onDismiss called when the popup is dismissed or its close button is pressed.
 * @param onSelected called with the selected index, either from a row tap or Done.
 */
@Composable
internal fun ScrollablePickerDialog(
    title: String,
    items: List<String>,
    initialIndex: Int,
    dialogTestTag: String,
    titleTestTag: String,
    listTestTag: String,
    doneTestTag: String,
    cancelTestTag: String,
    itemTestTag: (Int) -> String = DatePickerTestTags::item,
    onDismiss: () -> Unit = {},
    onSelected: (Int) -> Unit = {},
) {
  val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
  val snapFling = rememberSnapFlingBehavior(listState)
  val selectedIndex by remember { derivedStateOf { listState.firstVisibleItemIndex } }
  val screenHeight =
      with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
  val listHeight = screenHeight * DATE_PICKER_LIST_HEIGHT_FRACTION
  val itemHeight = listHeight / MAX_VISIBLE_ITEM

  PopupDialog(
      isPatient = false,
      title = title,
      onDismiss = onDismiss,
      actionText = stringResource(R.string.datePickerDone),
      onAction = { onSelected(selectedIndex) },
      dialogTestTag = dialogTestTag,
      titleTestTag = titleTestTag,
      dismissTestTag = cancelTestTag,
      actionTestTag = doneTestTag,
  ) {
    Box(
        modifier =
            Modifier.height(listHeight)
                .border(
                    width = BORDER_THICKNESS,
                    color = MaterialTheme.colorScheme.tertiary,
                    shape = RoundedCornerShape(ROUND_CORNER),
                )
    ) {
      LazyColumn(
          state = listState,
          flingBehavior = snapFling,
          contentPadding = PaddingValues(vertical = (listHeight - itemHeight) / 2),
          modifier = Modifier.fillMaxWidth().testTag(listTestTag),
      ) {
        itemsIndexed(items) { index, item ->
          val isSelected = index == selectedIndex
          Text(
              modifier =
                  Modifier.fillMaxWidth()
                      .height(itemHeight)
                      .clickable { onSelected(index) }
                      .wrapContentHeight(Alignment.CenterVertically)
                      .testTag(itemTestTag(index)),
              text = item,
              style =
                  if (isSelected) MaterialTheme.typography.bodyLarge
                  else MaterialTheme.typography.bodyMedium,
              color =
                  if (isSelected) MaterialTheme.colorScheme.onSurface
                  else MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
          )
        }
      }
    }
  }
}
