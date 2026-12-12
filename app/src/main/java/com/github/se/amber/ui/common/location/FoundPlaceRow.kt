// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.location

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import com.github.se.amber.model.location.FoundPlace

/**
 * One place found by the place search, to tap to pick it: a pin, its name, and its address under it
 * to tell apart places of the same name (several "Migros"). Shared by the saved places and the map,
 * which each give their own spacing and test tags.
 *
 * @param place the place found.
 * @param nameTag the test tag of its name.
 * @param addressTag the test tag of its address.
 * @param padding the space around the row's content.
 * @param spacing the space between the pin and the text.
 * @param modifier for the row, e.g. its own test tag.
 * @param onClick called when the user taps it.
 */
@Composable
fun FoundPlaceRow(
    place: FoundPlace,
    nameTag: String,
    addressTag: String,
    padding: Dp,
    spacing: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
  Row(
      modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(padding),
      horizontalArrangement = Arrangement.spacedBy(spacing),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        imageVector = Icons.Outlined.Place,
        contentDescription = null, // the place's name next to it says it all
        tint = MaterialTheme.colorScheme.onSurface,
    )
    Column {
      Text(
          text = place.location.placeName.orEmpty(),
          color = MaterialTheme.colorScheme.onSurface,
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.testTag(nameTag),
      )
      place.address?.let {
        Text(
            text = it,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag(addressTag),
        )
      }
    }
  }
}
