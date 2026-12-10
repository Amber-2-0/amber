// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.utils

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM

/**
 * Shared [PopupDialog] for explaining a runtime permission: same layout for consent and settings
 * popups; only the copy and callbacks differ.
 *
 * @param isOpen whether the popup is visible.
 * @param title header shown at the top of the popup.
 * @param actionText label of the bottom action button.
 * @param firstTextRes the first sentence of the explanation, as a string resource.
 * @param secondTextRes the second sentence of the explanation, as a string resource.
 * @param onDismiss called when the popup is closed with its close button or by the system.
 * @param onAction called when the user taps the bottom button.
 * @param isPatient whether the patient helpers and sizes are used.
 * @param dialogTestTag test tag of the popup surface.
 * @param titleTestTag test tag of the title.
 * @param firstTextTestTag test tag of the first sentence.
 * @param secondTextTestTag test tag of the second sentence.
 * @param dismissTestTag test tag of the close button.
 * @param actionTestTag test tag of the bottom button.
 */
@Composable
fun PermissionInfoDialog(
    isOpen: Boolean = false,
    title: String = "",
    actionText: String = "",
    @StringRes firstTextRes: Int = 0,
    @StringRes secondTextRes: Int = 0,
    onDismiss: () -> Unit = {},
    onAction: () -> Unit = {},
    isPatient: Boolean = false,
    dialogTestTag: String = "",
    titleTestTag: String = "",
    firstTextTestTag: String = "",
    secondTextTestTag: String = "",
    dismissTestTag: String = "",
    actionTestTag: String = "",
) {
  if (!isOpen) return

  PopupDialog(
      isPatient = isPatient,
      title = title,
      onDismiss = onDismiss,
      actionText = actionText,
      onAction = onAction,
      dialogTestTag = dialogTestTag,
      titleTestTag = titleTestTag,
      dismissTestTag = dismissTestTag,
      actionTestTag = actionTestTag,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM)) {
      Text(
          modifier = Modifier.testTag(firstTextTestTag),
          text = stringResource(firstTextRes),
          style = MaterialTheme.typography.bodyLarge,
      )
      Text(
          modifier = Modifier.testTag(secondTextTestTag),
          text = stringResource(secondTextRes),
          style = MaterialTheme.typography.bodyLarge,
      )
    }
  }
}
