// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Moved by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.common.location

import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.theme.isPlaceQueryLongEnough
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Represents a place field: the place the user searches for, and the place picked.
 *
 * @param query What the user typed to search for a place.
 * @param suggestions Real places matching [query], to pick from: each keeps its own name and its
 *   address under it.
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
    val suggestions: List<FoundPlace> = emptyList(),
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
 * @param near Where to look first, read at each search. A newer query cancels a search that is
 *   still waiting for a position. Defaults to nowhere in particular.
 * @param debounce How long the user must stop typing before a search is sent. Tests can pass
 *   [Duration.ZERO] to search at once.
 */
class LocationField(
    private val placeRepo: PlaceSearchRepository,
    private val scope: CoroutineScope,
    initial: LocationUIState = LocationUIState(),
    private val near: suspend () -> GeoLocation? = { null },
    private val debounce: Duration = SEARCH_DEBOUNCE,
) {
  private val _state = MutableStateFlow(initial)
  val state: StateFlow<LocationUIState> = _state.asStateFlow()

  /**
   * What the user types, searched once they stop typing. Not a StateFlow: a retry sends the same
   * text again, and a StateFlow would drop it as unchanged.
   */
  private val queries =
      MutableSharedFlow<String>(
          replay = 1,
          extraBufferCapacity = 16,
          onBufferOverflow = BufferOverflow.DROP_OLDEST,
      )

  /** Searches that must run now, without waiting for [debounce] (retry, keyboard search). */
  private val immediateQueries =
      MutableSharedFlow<String>(
          extraBufferCapacity = 16,
          onBufferOverflow = BufferOverflow.DROP_OLDEST,
      )

  /** In-flight search when [debounce] is zero; cancelled by a newer [setQuery] / [searchNow]. */
  private var immediateSearchJob: Job? = null

  init {
    searchAsTyped()
  }

  /**
   * Updates the text typed by the user; it is looked up once they stop typing. Any place picked
   * before is dropped: the text no longer names it.
   *
   * @param query The text typed in the field, cut at [InputValidation.PLACE_QUERY_MAX_LENGTH].
   */
  fun setQuery(query: String) {
    val cleaned = InputValidation.PLACE_QUERY.clean(query)
    // Nothing changed: no new search will come, so it mustn't look like one is running. A picked
    // place is still dropped, even when its name is the same text (or empty)
    if (cleaned == _state.value.query && _state.value.pickedPlace == null) return
    _state.update {
      val next = LocationUIState(query = cleaned, suggestions = it.suggestions)
      val willSearch = next.isLongEnoughToSearch
      next.copy(
          isSearching = willSearch,
          suggestions = if (willSearch) next.suggestions else emptyList(),
      )
    }
    if (debounce <= Duration.ZERO) {
      searchImmediately(cleaned)
    } else {
      queries.tryEmit(cleaned)
    }
  }

  /**
   * Searches the text again after its search failed, e.g. once the network is back: the text didn't
   * change, so [setQuery] doesn't search it again.
   */
  fun retry() {
    val current = _state.value
    if (!current.searchFailed) return
    _state.update { it.copy(isSearching = true, searchFailed = false) }
    if (debounce <= Duration.ZERO) {
      searchImmediately(current.query)
    } else {
      queries.tryEmit(current.query)
    }
  }

  /**
   * Searches the typed text now, without waiting for [debounce]. The screen calls it for the
   * keyboard's search key. A short query is ignored.
   */
  fun searchNow() {
    val query = _state.value.query
    if (!isPlaceQueryLongEnough(query)) return
    _state.update { it.copy(isSearching = true, searchFailed = false) }
    if (debounce <= Duration.ZERO) {
      searchImmediately(query)
    } else {
      immediateQueries.tryEmit(query)
    }
  }

  /**
   * Picks a real place.
   *
   * @param place One of [LocationUIState.suggestions]' locations after naming, or a saved place.
   * @param displayQuery What to show in the field; defaults to [GeoLocation.placeName].
   */
  fun select(place: GeoLocation, displayQuery: String = place.placeName.orEmpty()) {
    if (place.lat == null || place.lng == null) return // not a point on the map
    _state.value = LocationUIState(query = displayQuery, pickedPlace = place)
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
   * Looks up [query] on [scope] at once. Used when [debounce] is [Duration.ZERO] so tests do not
   * depend on SharedFlow / debounce dispatcher ticks. A newer call cancels the previous job.
   */
  private fun searchImmediately(query: String) {
    immediateSearchJob?.cancel()
    if (!isPlaceQueryLongEnough(query)) return
    immediateSearchJob = scope.launch {
      showResult(query, placeRepo.searchNear(query, near = near()))
    }
  }

  /**
   * Looks up real places matching what the user types. Typed text waits for [debounce]; [searchNow]
   * and a failed [retry] that re-emits can also run at once via [immediateQueries]. A newer query
   * cancels the search still running for an older one, including a [near] that is still waiting for
   * a position. When [debounce] is [Duration.ZERO], [setQuery] uses [searchImmediately] instead.
   */
  @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
  private fun searchAsTyped() {
    if (debounce <= Duration.ZERO) return
    merge(queries.debounce(debounce), immediateQueries)
        .mapLatest { query ->
          if (!isPlaceQueryLongEnough(query)) return@mapLatest
          showResult(query, placeRepo.searchNear(query, near = near()))
        }
        .launchIn(scope)
  }

  /**
   * Shows the places found for [query], unless the user has typed something else or picked a place
   * since.
   *
   * @param query The text that was searched.
   * @param result The places found, or why the search failed.
   */
  private fun showResult(query: String, result: Result<List<FoundPlace>>) {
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
