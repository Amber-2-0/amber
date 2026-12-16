// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Moved by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.location

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.caregiver.DisplayTextField
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.MAX_CHAR_PLACE_SEARCH
import com.github.se.amber.ui.theme.MIN_PLACE_QUERY_LENGTH
import com.github.se.amber.ui.theme.PLACE_LIST_MAX_HEIGHT
import com.github.se.amber.ui.utils.SelectableChip

/** The shared, translated hint for a place query that is too short to search. */
@Composable
fun placeQueryTooShortText(): String =
    pluralStringResource(
        R.plurals.locationQueryTooShort,
        MIN_PLACE_QUERY_LENGTH,
        MIN_PLACE_QUERY_LENGTH,
    )

/** Test tags of the "Location - optional" section, shared by the upload and appointment screens. */
object LocationFieldTestTags {
  const val SECTION = "location_field_section"
  const val SAVED_PLACE = "location_field_saved_place"
  const val SEARCH_FIELD = "location_field_search_field"
  const val SUGGESTION_LIST = "location_field_suggestion_list"
  const val SUGGESTION = "location_field_suggestion"
  const val SEARCHING = "location_field_searching"
  const val NO_RESULT = "location_field_no_result"
  const val TOO_SHORT = "location_field_too_short"
  const val SEARCH_FAILED = "location_field_search_failed"
  const val RETRY_SEARCH = "location_field_retry_search"
}

/**
 * Displays where the media was captured: chips for the circle's saved places, and a field to search
 * any other real place. The places found and the search status open in a list floating over the
 * rest of the form, so they never push the form down. The list opens above the field, so the
 * keyboard under the field never hides it. It opens under the field only when there is no room
 * above.
 *
 * @param savedPlaceNamesById The circle's saved places: each saved place's ID mapped to its display
 *   name ([com.github.se.amber.model.location.Place.name]).
 * @param state The search, its suggestions and the picked place.
 * @param onSavedPlaceClick The callback used to pick or drop a saved place.
 * @param onQueryChange The callback invoked when the searched text changes.
 * @param onSuggestionClick The callback used to pick a suggested place.
 * @param onRetrySearch The callback used to search the typed place again after its search failed.
 * @param searchFailedText The line shown when the search failed. Upload wording by default.
 * @param noPlaceFoundText The line shown when the search found no place. Upload wording by default.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun DisplayLocation(
    savedPlaceNamesById: Map<String, String> = emptyMap(),
    state: LocationUIState = LocationUIState(),
    onSavedPlaceClick: (String) -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onSuggestionClick: (GeoLocation) -> Unit = {},
    onRetrySearch: () -> Unit = {},
    searchFailedText: String = stringResource(R.string.locationSearchFailed),
    noPlaceFoundText: String = stringResource(R.string.locationNoPlaceFound),
) {
  // Whether the user closed the list, by tapping outside it, tapping the field or pressing Back.
  // Any change to the text reopens it, and so does tapping the field again. A search ending
  // reopens it too: the places found or its failure must be seen.
  var isClosed by rememberSaveable(state.query, state.isSearching) { mutableStateOf(false) }
  // Only open while a typed place is still to be picked and the user hasn't closed it.
  val isListOpen = state.pickedPlace == null && state.query.isNotBlank() && !isClosed
  // The list is as wide as the field
  var fieldWidthPx by remember { mutableIntStateOf(0) }

  Column(
      modifier = Modifier.fillMaxWidth().testTag(LocationFieldTestTags.SECTION),
      verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
  ) {
    Text(
        stringResource(R.string.locationTitle),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
    )
    if (savedPlaceNamesById.isNotEmpty()) {
      FlowRow(horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL)) {
        savedPlaceNamesById.forEach { (id, name) ->
          val selected = id == state.selectedPlaceId
          SelectableChip(
              selected = selected,
              onClick = { onSavedPlaceClick(id) },
              label = { Text(name) },
              modifier = Modifier.testTag(LocationFieldTestTags.SAVED_PLACE),
          )
        }
      }
    }
    ExposedDropdownMenuBox(
        expanded = isListOpen,
        // Called when the field is tapped, and with false when Back is pressed.
        onExpandedChange = { open -> isClosed = !open },
        modifier = Modifier.testTag(LocationFieldTestTags.SEARCH_FIELD),
    ) {
      // The box stacks its children, so the field's messages need a column to stay under it.
      Column(modifier = Modifier.onSizeChanged { fieldWidthPx = it.width }) {
        DisplayTextField(
            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            value = state.query,
            onValueChange = onQueryChange,
            label = stringResource(R.string.locationSearchLabel),
            placeholder =
                pluralStringResource(
                    R.plurals.locationSearchPlaceholder,
                    MIN_PLACE_QUERY_LENGTH,
                    MIN_PLACE_QUERY_LENGTH,
                ),
            maxChar = MAX_CHAR_PLACE_SEARCH,
            singleLine = true,
            // With the list closed, this is the only sign of why the upload is blocked. A search
            // still running isn't something to act on yet.
            error =
                if (isClosed && !state.hasValidPlace && !state.isSearching) {
                  searchStatusText(state.searchStatus, searchFailedText, noPlaceFoundText)
                } else {
                  null
                },
        )
      }
      if (isListOpen) {
        // Not focusable, so the keyboard stays open while the list shows
        Popup(
            popupPositionProvider = AboveFieldPositionProvider,
            onDismissRequest = { isClosed = true },
            properties = PopupProperties(focusable = false),
        ) {
          Surface(
              modifier =
                  Modifier.width(with(LocalDensity.current) { fieldWidthPx.toDp() })
                      // Small enough to fit above the field; a longer list scrolls
                      .heightIn(max = PLACE_LIST_MAX_HEIGHT)
                      .testTag(LocationFieldTestTags.SUGGESTION_LIST),
              shape = MenuDefaults.shape,
              color = MenuDefaults.containerColor,
              tonalElevation = MenuDefaults.TonalElevation,
              shadowElevation = MenuDefaults.ShadowElevation,
          ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
              DisplaySearchResults(
                  state = state,
                  onSuggestionClick = onSuggestionClick,
                  onRetrySearch = onRetrySearch,
                  searchFailedText = searchFailedText,
                  noPlaceFoundText = noPlaceFoundText,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * Places the list of places found right above the field, where the keyboard can't hide it. When
 * there is no room above, the list goes right under the field instead.
 */
private object AboveFieldPositionProvider : PopupPositionProvider {
  override fun calculatePosition(
      anchorBounds: IntRect,
      windowSize: IntSize,
      layoutDirection: LayoutDirection,
      popupContentSize: IntSize,
  ): IntOffset {
    val aboveTop = anchorBounds.top - popupContentSize.height
    return IntOffset(anchorBounds.left, if (aboveTop >= 0) aboveTop else anchorBounds.bottom)
  }
}

/**
 * What the search has for the typed place, checked in this order: a running search first, then a
 * text too short to search, a failed search, and no places found.
 *
 * @property hintTag The test tag of its status line in the list; null for [RESULTS], which shows
 *   the places found instead.
 */
private enum class SearchStatus(val hintTag: String?) {
  SEARCHING(LocationFieldTestTags.SEARCHING),
  TOO_SHORT(LocationFieldTestTags.TOO_SHORT),
  FAILED(LocationFieldTestTags.SEARCH_FAILED),
  NO_RESULT(LocationFieldTestTags.NO_RESULT),
  RESULTS(null),
}

private val LocationUIState.searchStatus: SearchStatus
  get() =
      when {
        isSearching -> SearchStatus.SEARCHING
        !isLongEnoughToSearch -> SearchStatus.TOO_SHORT
        searchFailed -> SearchStatus.FAILED
        suggestions.isEmpty() -> SearchStatus.NO_RESULT
        else -> SearchStatus.RESULTS
      }

/**
 * The text telling the user what to do for [status], shared by the list and the closed field so
 * both always say the same thing.
 *
 * @param status The search status to describe.
 * @param searchFailedText The line for [SearchStatus.FAILED].
 * @param noPlaceFoundText The line for [SearchStatus.NO_RESULT].
 * @return The status line, or for [SearchStatus.RESULTS] the request to pick one of the places.
 */
@Composable
private fun searchStatusText(
    status: SearchStatus,
    searchFailedText: String,
    noPlaceFoundText: String,
): String =
    when (status) {
      SearchStatus.SEARCHING -> stringResource(R.string.locationSearching)
      SearchStatus.TOO_SHORT -> placeQueryTooShortText()
      SearchStatus.FAILED -> searchFailedText
      SearchStatus.NO_RESULT -> noPlaceFoundText
      SearchStatus.RESULTS -> stringResource(R.string.locationErrorPickPlace)
    }

/**
 * Displays the content of the floating list: the search status, or the places found to pick from.
 *
 * @param state The search and its suggestions.
 * @param onSuggestionClick The callback used to pick a suggested place.
 * @param onRetrySearch The callback used to search the typed place again after its search failed.
 * @param searchFailedText The line shown when the search failed.
 * @param noPlaceFoundText The line shown when the search found no place.
 */
@Composable
private fun DisplaySearchResults(
    state: LocationUIState,
    onSuggestionClick: (GeoLocation) -> Unit,
    onRetrySearch: () -> Unit,
    searchFailedText: String,
    noPlaceFoundText: String,
) {
  val status = state.searchStatus
  val hintTag = status.hintTag
  if (hintTag == null) {
    Column {
      state.suggestions.forEachIndexed { index, place ->
        if (index > 0) HorizontalDivider(thickness = DIVIDER_THICKNESS)
        DisplayPlaceSuggestion(place = place, onClick = { onSuggestionClick(place) })
      }
    }
  } else {
    Column {
      DisplayLocationHint(searchStatusText(status, searchFailedText, noPlaceFoundText), hintTag)
      if (status == SearchStatus.FAILED) {
        TextButton(
            onClick = onRetrySearch,
            modifier = Modifier.testTag(LocationFieldTestTags.RETRY_SEARCH),
        ) {
          Text(stringResource(R.string.locationTryAgain))
        }
      }
    }
  }
}

/**
 * Displays one place suggested by the search, to tap to pick it.
 *
 * @param place The suggested place.
 * @param onClick The callback used to pick this place.
 */
@Composable
internal fun DisplayPlaceSuggestion(place: GeoLocation = GeoLocation(), onClick: () -> Unit = {}) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clickable(onClick = onClick)
              .padding(CAREGIVER_PADDING_SMALL)
              .testTag(LocationFieldTestTags.SUGGESTION),
      horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        imageVector = Icons.Outlined.Place,
        contentDescription = null, // the place name next to it says it all
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = place.placeName.orEmpty(),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyMedium,
    )
  }
}

/**
 * Displays a short status line in the list of places found.
 *
 * @param text The status shown to the user.
 * @param tag The test tag of this status.
 */
@Composable
internal fun DisplayLocationHint(text: String = "", tag: String = "") {
  Text(
      text = text,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.padding(CAREGIVER_PADDING_SMALL).testTag(tag),
  )
}
