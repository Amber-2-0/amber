// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE

/**
 * Colors of the selectable chips. An unselected chip is white with a thin beige outline. A selected
 * chip is filled peach (`tertiaryContainer`), its label and check icon in `onTertiaryContainer`.
 */
@Composable
internal fun selectableChipColors(): SelectableChipColors =
    FilterChipDefaults.filterChipColors(
        containerColor = MaterialTheme.colorScheme.surface,
        labelColor = MaterialTheme.colorScheme.onSurface,
        iconColor = MaterialTheme.colorScheme.onSurface,
        selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
    )

/** Border of a selectable chip: thin beige when unselected, none once selected. */
@Composable
internal fun selectableChipBorder(selected: Boolean) =
    FilterChipDefaults.filterChipBorder(
        enabled = true,
        selected = selected,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
        selectedBorderColor = Color.Transparent,
        borderWidth = BORDER_THICKNESS,
        selectedBorderWidth = BORDER_THICKNESS,
    )

/** Check mark shown on a selected chip. */
@Composable
internal fun SelectableChipCheckIcon(selected: Boolean) {
  if (selected) {
    Icon(
        imageVector = Icons.Default.Check,
        contentDescription = null,
        modifier = Modifier.size(CAREGIVER_ICON_SIZE),
    )
  }
}
