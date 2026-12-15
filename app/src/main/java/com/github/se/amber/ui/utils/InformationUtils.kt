// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.utils

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.PADDING_MINI

/**
 * Displays an information icon followed by one or more sentences of hint text, in the muted
 * `outline` color unless [color] says otherwise, shared by the screens that guide the user.
 *
 * Design choice: [icon] and [contentDescription] are independent parameters, so nothing forces the
 * description to follow the icon. It is the responsibility of the caller: whoever passes a custom
 * [icon] MUST also pass a matching [contentDescription], otherwise the icon is announced with the
 * default "Information" description.
 *
 * @param modifier modifier applied to the whole indication, for example its test tag.
 * @param icon the icon shown before the text. Defaults to the information icon.
 * @param contentDescription non-null description of the information icon, for accessibility. It
 *   defaults to the description of the default information icon.
 * @param sentences the sentences of text shown one under the other, next to the icon.
 * @param textAlign how each sentence is aligned. [TextAlign.Center] also centers the shorter
 *   sentences under the longer ones.
 * @param color the color of the icon and of the text, e.g. `colorScheme.error` for an error.
 */
@Composable
fun DisplayInformation(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Info,
    contentDescription: String = stringResource(R.string.displayInformationIconDefaultDescription),
    sentences: List<String> = emptyList(),
    textAlign: TextAlign = TextAlign.Start,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    size: Dp = CAREGIVER_ICON_SIZE,
    color: Color = MaterialTheme.colorScheme.outline,
) {
  Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(PADDING_MINI),
  ) {
    Icon(
        modifier = Modifier.size(size),
        imageVector = icon,
        contentDescription = contentDescription,
        tint = color,
    )
    Column(
        horizontalAlignment =
            if (textAlign == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
      sentences.forEach { sentence ->
        Text(
            text = sentence,
            textAlign = textAlign,
            style = style,
            color = color,
        )
      }
    }
  }
}

/** Preview of [DisplayInformation] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun DisplayInformationPreview() {
  AmberAppTheme(dynamicColor = false) {
    Column {
      DisplayInformation(
          contentDescription = stringResource(R.string.displayInformationIconDefaultDescription),
          sentences =
              listOf(
                  stringResource(R.string.previewInformationFirstLine),
                  stringResource(R.string.previewInformationSecondLine),
              ),
      )
      DisplayInformation(
          contentDescription = stringResource(R.string.popupDialogErrorTitle),
          sentences = listOf(stringResource(R.string.previewInformationErrorMessage)),
          color = MaterialTheme.colorScheme.error,
      )
    }
  }
}
