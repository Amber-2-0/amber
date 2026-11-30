// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.github.se.amber.R
import com.github.se.amber.model.directions.RoutePoint
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.patient.DisplayPatientTextField
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.ICON_IN_BOX
import com.github.se.amber.ui.theme.MAX_CHAR_PLACE_SEARCH
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.SURFACE_BIG
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import com.github.se.amber.ui.theme.WEIGHT_ONE

/** An empty destination, that the sample places of the previews are made from. */
private val emptyDestination =
    GuidanceDestination("", "", RoutePoint(0.0, 0.0), GuidanceDestinationKind.SAVED_PLACE)

/** Test tags of the guidance screen. */
object GuidanceTestTags {
  const val NO_DESTINATIONS = "guidance_no_destinations"
  const val SEARCH_FIELD = "guidance_search_field"
  const val SEARCHING = "guidance_searching"
  const val SEARCH_ERROR = "guidance_search_error"
  const val SEARCH_RETRY = "guidance_search_retry"
  const val NO_SEARCH_RESULTS = "guidance_no_search_results"

  /**
   * The tag of [destination]'s row. No default: a tag is only of use for a given destination.
   *
   * @param destination the place whose row it is.
   */
  fun destination(destination: GuidanceDestination) =
      "guidance_destination_${destination.kind.name.lowercase()}_${destination.id}"
}

/**
 * Lets the patient choose where to go: their places in a card, one row each saying what kind of
 * place it is, then an address search, whose places show as they type in a card of the same rows.
 *
 * @param state the guidance state, for the places, the search and its results.
 * @param onQueryChange called when the patient types in the search field.
 * @param onSearch called to search the typed address now: the keyboard's search key, or Try again.
 * @param onChoose called with the place the patient chose.
 */
@Composable
internal fun GuidanceChoosing(
    state: GuidanceUIState = GuidanceUIState(),
    onQueryChange: (String) -> Unit = {},
    onSearch: () -> Unit = {},
    onChoose: (GuidanceDestination) -> Unit = {},
) {
  Column(verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL)) {
    Text(
        text = stringResource(R.string.guidanceYourPlaces),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
    if (state.destinations.isEmpty()) {
      GuidanceMessage(
          stringResource(R.string.guidanceNoDestinations),
          GuidanceTestTags.NO_DESTINATIONS,
      )
    } else {
      GuidancePlacesCard(state.destinations, onChoose = onChoose)
    }
    DisplayPatientTextField(
        value = state.searchQuery,
        onValueChange = onQueryChange,
        placeholder = stringResource(R.string.guidanceSearchHint),
        leadingIcon = Icons.Outlined.Search,
        maxChar = MAX_CHAR_PLACE_SEARCH,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        modifier = Modifier.padding(top = PATIENT_PADDING_SMALL),
        testTag = GuidanceTestTags.SEARCH_FIELD,
    )
    when {
      state.isSearching ->
          GuidanceMessage(stringResource(R.string.guidanceSearching), GuidanceTestTags.SEARCHING)
      state.searchErrorRes != null -> {
        GuidanceMessage(stringResource(state.searchErrorRes), GuidanceTestTags.SEARCH_ERROR, true)
        DisplayPatientButton(
            buttonHeight = PATIENT_BUTTON_HEIGHT_SMALL,
            outlined = true,
            text = stringResource(R.string.guidanceTryAgain),
            textStyle = MaterialTheme.typography.titleLarge,
            onClick = onSearch,
            testTag = GuidanceTestTags.SEARCH_RETRY,
        )
      }
      state.noSearchResults ->
          GuidanceMessage(
              stringResource(R.string.guidanceNoSearchResults),
              GuidanceTestTags.NO_SEARCH_RESULTS,
          )
      state.searchResults.isNotEmpty() ->
          GuidancePlacesCard(state.searchResults, areSearchResults = true, onChoose = onChoose)
    }
  }
}

/**
 * A card of places, one row each to tap to choose it: its icon in a yellow box, its name, and under
 * it the kind of place. Search results show their address instead, which tells them apart since
 * they all carry what the patient typed, with no kind: they are all addresses.
 *
 * @param places the places, in the order shown.
 * @param areSearchResults whether [places] were found by the address search.
 * @param onChoose called with the place the patient tapped.
 */
@Composable
private fun GuidancePlacesCard(
    places: List<GuidanceDestination> = emptyList(),
    areSearchResults: Boolean = false,
    onChoose: (GuidanceDestination) -> Unit = {},
) {
  Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(ROUND_CORNER),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      elevation = CardDefaults.cardElevation(defaultElevation = PATIENT_PADDING_MINI),
  ) {
    places.forEachIndexed { index, place ->
      if (index > 0) HorizontalDivider(thickness = DIVIDER_THICKNESS)
      val (icon, kindRes) = place.kind.iconAndLabel()
      Row(
          modifier =
              Modifier.fillMaxWidth()
                  .clickable(role = Role.Button) { onChoose(place) }
                  .padding(PATIENT_PADDING_SMALL)
                  .testTag(GuidanceTestTags.destination(place)),
          horizontalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        GuidanceIconBox(if (areSearchResults) Icons.Outlined.LocationOn else icon, SURFACE_MEDIUM)
        Column(modifier = Modifier.weight(WEIGHT_ONE)) {
          Text(
              text = if (areSearchResults) place.address ?: place.name else place.name,
              style = MaterialTheme.typography.titleLarge,
          )
          if (!areSearchResults) {
            Text(
                text = stringResource(kindRes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

/** A centered message in large text; in the error color when [isWarning]. */
@Composable
@NonRestartableComposable
private fun GuidanceMessage(text: String = "", testTag: String = "", isWarning: Boolean = false) {
  Text(
      text = text,
      modifier = Modifier.fillMaxWidth().testTag(testTag),
      style = MaterialTheme.typography.bodyLarge,
      color =
          if (isWarning) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center,
  )
}

/**
 * An icon in a yellow box, as on the map's recenter button, [boxSize] wide. Decorative: the text
 * next to it says the same.
 */
@Composable
@NonRestartableComposable
private fun GuidanceIconBox(icon: ImageVector = Icons.Outlined.Flag, boxSize: Dp = SURFACE_BIG) {
  Box(
      modifier =
          Modifier.size(boxSize)
              .background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(ROUND_CORNER)),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(boxSize * ICON_IN_BOX),
        tint = MaterialTheme.colorScheme.onTertiary,
    )
  }
}

/** The icon and the name, for screen readers, of where a destination comes from. */
private fun GuidanceDestinationKind.iconAndLabel(): Pair<ImageVector, Int> =
    when (this) {
      GuidanceDestinationKind.APPOINTMENT ->
          Icons.Outlined.Event to R.string.guidanceKindAppointment
      GuidanceDestinationKind.SAVED_PLACE ->
          Icons.Outlined.LocationOn to R.string.guidanceKindSavedPlace
      GuidanceDestinationKind.MEMORY -> Icons.Outlined.Photo to R.string.guidanceKindMemory
      GuidanceDestinationKind.SEARCH -> Icons.Outlined.Search to R.string.guidanceKindSearch
    }

/** Sample places for the previews; the names are what a user would type. */
private val previewDestination = emptyDestination.copy(id = "pharmacy", name = "Pharmacy")
private val previewDestinations =
    listOf(
        previewDestination.copy(
            id = "doctor",
            name = "Dr. Martin",
            kind = GuidanceDestinationKind.APPOINTMENT,
        ),
        previewDestination,
        previewDestination.copy(
            id = "lake",
            name = "The lake",
            kind = GuidanceDestinationKind.MEMORY,
        ),
    )
private val previewChoosing =
    GuidanceUIState(
        destinations = previewDestinations,
        searchQuery = "EPFL",
        searchResults =
            listOf(
                previewDestination.copy(
                    name = "EPFL",
                    kind = GuidanceDestinationKind.SEARCH,
                    address = "EPFL, Lausanne",
                )
            ),
    )

/** Preview of choosing a place, with a search result, in light and dark mode. */
@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun GuidanceUtilsPreview() {
  AmberAppTheme { GuidanceChoosing(previewChoosing) }
}
