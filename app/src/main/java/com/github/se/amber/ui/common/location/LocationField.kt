// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Moved by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.location

import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.theme.isPlaceQueryLongEnough
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Represents a place field: the place the user searches for, and the place picked.
 *
 * @param query What the user typed to search for a place.
 * @param suggestions Real places matching [query], to pick from.
 * @param isSearching Whether a search for [query] is waiting or running, so the screen can tell
 *   "searching" from "no places found".
 * @param searchFailed Whether the last search for [query] failed, so the screen can tell "the
 *   search failed" from "no places found" and offer to retry.
 * @param pickedPlace The real place picked from [suggestions] or the circle's saved places; null if
 *   none was picked.
 * @param selectedPlaceId The id of the saved place picked as [pickedPlace]; null if it wasn't one
 *   of the circle's saved places.
 */
data class LocationUIState(
    val query: String = "",
    val suggestions: List<GeoLocation> = emptyList(),
    val isSearching: Boolean = false,
    val searchFailed: Boolean = false,
    val pickedPlace: GeoLocation? = null,
    val selectedPlaceId: String? = null,
) {
  /** A typed place must be picked from the suggestions: only real places are saved. */
  val hasValidPlace: Boolean
    get() = query.isBlank() || pickedPlace != null

  /** Whether [query] is long enough to be searched; shorter ones match too many places. */
  val isLongEnoughToSearch: Boolean
    get() = isPlaceQueryLongEnough(query)
}

/** This circle's saved places that are real points on the map, so they can be picked. */
fun CareCircle.pickablePlaces(): Map<String, Place> = places.filterValues {
  it.location.lat != null && it.location.lng != null
}

/**
 * A place field: what the user types, the real places it matches, and the place picked. Any
 * ViewModel can hold one and show its [state].
 *
 * @param placeRepo Finds real places from what the user types.
 * @param scope Where the searches run, usually the holder's `viewModelScope`.
 * @param initial The state the field starts with, e.g. one restored after Android killed the app.
 *   Its text is not searched until the user types or retries.
 */
class LocationField(
    private val placeRepo: PlaceSearchRepository,
    scope: CoroutineScope,
    initial: LocationUIState = LocationUIState(),
) {
  private val _state = MutableStateFlow(initial)
  val state: StateFlow<LocationUIState> = _state.asStateFlow()

  /**
   * What the user types, searched once they stop typing. Not a StateFlow: a retry sends the same
   * text again, and a StateFlow would drop it as unchanged.
   */
  private val queries =
      MutableSharedFlow<String>(replay = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

  init {
    searchAsTyped(scope)
  }

  /**
   * Updates the text typed by the user; it is looked up once they stop typing. Any place picked
   * before is dropped: the text no longer names it.
   *
   * @param query The text typed in the field, cut at [InputValidation.PLACE_QUERY_MAX_LENGTH].
   */
  fun setQuery(query: String) {
    val cleaned = InputValidation.PLACE_QUERY.clean(query)
    // Nothing changed: no new search will come, so it mustn't look like one is running
    if (cleaned == _state.value.query) return
    _state.update {
      val next = LocationUIState(query = cleaned, suggestions = it.suggestions)
      val willSearch = next.isLongEnoughToSearch
      next.copy(
          isSearching = willSearch,
          suggestions = if (willSearch) next.suggestions else emptyList(),
      )
    }
    queries.tryEmit(cleaned)
  }

  /**
   * Searches the text again after its search failed, e.g. once the network is back: the text didn't
   * change, so [setQuery] doesn't search it again.
   */
  fun retry() {
    val current = _state.value
    if (!current.searchFailed) return
    _state.update { it.copy(isSearching = true, searchFailed = false) }
    queries.tryEmit(current.query)
  }

  /**
   * Picks a real place.
   *
   * @param place One of [LocationUIState.suggestions], or a saved place.
   */
  fun select(place: GeoLocation) {
    if (place.lat == null || place.lng == null) return // not a point on the map
    _state.value = LocationUIState(query = place.placeName.orEmpty(), pickedPlace = place)
  }

  /**
   * Picks a saved place, or drops it if it was already picked.
   *
   * @param placeId The id of the saved place.
   * @param place Its location, named as it should show in the field; looked up by the caller.
   */
  fun toggleSaved(placeId: String, place: GeoLocation) {
    if (_state.value.selectedPlaceId == placeId) {
      setQuery("")
      return
    }
    select(place)
    _state.update { it.copy(selectedPlaceId = placeId) }
  }

  /**
   * Looks up real places matching what the user types, once they stop typing: the search goes over
   * the network, so not on every key. A newer query cancels the search still running for an older
   * one. Each place is named by its address, since the list shows one line per place.
   */
  @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
  private fun searchAsTyped(scope: CoroutineScope) {
    queries
        .debounce(SEARCH_DEBOUNCE)
        .filter { isPlaceQueryLongEnough(it) }
        .mapLatest { query ->
          query to
              placeRepo.searchNear(query, near = null).map { it.map(FoundPlace::withAddressAsName) }
        }
        .onEach { (query, result) -> showResult(query, result) }
        .launchIn(scope)
  }

  /**
   * Shows the places found for [query], unless the user has typed something else or picked a place
   * since.
   *
   * @param query The text that was searched.
   * @param result The places found, or why the search failed.
   */
  private fun showResult(query: String, result: Result<List<GeoLocation>>) {
    val current = _state.value
    if (current.query != query || current.pickedPlace != null) return
    result
        .onSuccess { places ->
          _state.update { it.copy(suggestions = places, isSearching = false) }
        }
        .onFailure {
          _state.update {
            it.copy(suggestions = emptyList(), isSearching = false, searchFailed = true)
          }
        }
  }

  internal companion object {
    /** How long the user must stop typing before their search is sent. */
    val SEARCH_DEBOUNCE = 300.milliseconds
  }
}
