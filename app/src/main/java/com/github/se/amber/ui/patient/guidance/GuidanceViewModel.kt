// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.AppointmentRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.SavedPlacesRepository
import com.github.se.amber.data.circle.SavedPlacesRepositoryProvider
import com.github.se.amber.data.location.MediaLocationRepository
import com.github.se.amber.data.location.MediaLocationRepositoryProvider
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.location.PlaceSearchRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.calendar.CalendarStatus
import com.github.se.amber.model.calendar.statusAt
import com.github.se.amber.model.directions.RoutePoint
import com.github.se.amber.model.directions.isSamePlaceAs
import com.github.se.amber.model.directions.toRoutePointOrNull
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.MediaMarker
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.pointOrNull
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.theme.isPlaceQueryLongEnough
import java.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How many days, from today, the next appointment is looked for in. Today only. */
internal const val GUIDANCE_APPOINTMENT_DAYS = 1

/** How long the patient must stop typing before their search is sent. */
private val SEARCH_DEBOUNCE = 300.milliseconds

private const val TAG = "GuidanceViewModel"

/** Where a destination comes from, so the screen can show it with its own icon. */
enum class GuidanceDestinationKind {
  APPOINTMENT,
  SAVED_PLACE,
  MEMORY,
  SEARCH,
}

/**
 * A place the patient can be guided to.
 *
 * @param id the id of what it comes from (appointment, saved place or pin), or its index in the
 *   search results.
 * @param name what the patient sees: the appointment title, the place name as the user typed it,
 *   or, for a search result, what the patient searched for.
 * @param point where to go.
 * @param kind where it comes from.
 * @param address the full address of a search result, to tell results apart and check the place.
 */
data class GuidanceDestination(
    val id: String,
    val name: String,
    val point: RoutePoint,
    val kind: GuidanceDestinationKind,
    val address: String? = null,
)

/**
 * UI state of the guidance screen.
 *
 * @param destinations the places to choose from: today's next appointment with a place, then the
 *   saved places, then the memory places, each by name. A place listed earlier hides a later one at
 *   the same spot.
 * @param destinationsErrorRes why some places are missing (the profile, or one of the places, could
 *   not be read), as a string resource, or null.
 * @param searchQuery the address typed in the search field.
 * @param searchResults the places found for the typed address.
 * @param isSearching whether a search is waiting for the patient to stop typing, or running.
 * @param searchErrorRes why the last search failed, as a string resource, or null.
 * @param noSearchResults whether the search for the typed address found no place.
 */
data class GuidanceUIState(
    val destinations: List<GuidanceDestination> = emptyList(),
    @param:StringRes val destinationsErrorRes: Int? = null,
    val searchQuery: String = "",
    val searchResults: List<GuidanceDestination> = emptyList(),
    val isSearching: Boolean = false,
    @param:StringRes val searchErrorRes: Int? = null,
    val noSearchResults: Boolean = false,
)

/**
 * Lets the patient choose a place to be guided to: today's next appointment, their saved places and
 * their memory places, or an address they search for.
 *
 * @param placeSearchRepository finds places from a typed address.
 * @param savedPlacesRepository gives the saved places of the circle.
 * @param mediaLocationRepository gives the memory places of the circle.
 * @param appointmentRepository gives today's appointments of the circle.
 * @param profileRepository gives the signed-in patient's circles.
 * @param activeCircleRepository picks which of their circles to use.
 * @param nowMillis gives the current time, so tests can choose it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GuidanceViewModel(
    private val placeSearchRepository: PlaceSearchRepository =
        PlaceSearchRepositoryProvider.default.repository,
    private val savedPlacesRepository: SavedPlacesRepository =
        SavedPlacesRepositoryProvider.default.repository,
    private val mediaLocationRepository: MediaLocationRepository =
        MediaLocationRepositoryProvider.default.repository,
    private val appointmentRepository: AppointmentRepository =
        AppointmentRepositoryProvider.default.repository,
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

  private val _uiState = MutableStateFlow(GuidanceUIState())
  val uiState: StateFlow<GuidanceUIState> = _uiState.asStateFlow()

  // Waits for the patient to stop typing, then searches
  private var searchJob: Job? = null

  init {
    loadDestinations()
  }

  /**
   * Stores [query] as the address to search for, and searches it once the patient stops typing, as
   * the media upload does: the search goes over the network, so not on every key. Too short a query
   * clears the results.
   *
   * @param query the text typed in the search field, cut at
   *   [InputValidation.PLACE_QUERY_MAX_LENGTH] as in the media upload.
   */
  fun setSearchQuery(query: String) {
    searchJob?.cancel()
    val cleaned = InputValidation.PLACE_QUERY.clean(query)
    val willSearch = isPlaceQueryLongEnough(cleaned)
    _uiState.update {
      it.copy(
          searchQuery = cleaned,
          searchResults = emptyList(),
          isSearching = willSearch,
          searchErrorRes = null,
          noSearchResults = false,
      )
    }
    if (willSearch) {
      searchJob = viewModelScope.launch {
        delay(SEARCH_DEBOUNCE)
        searchPlaces(cleaned)
      }
    }
  }

  /**
   * Searches the typed address now, without waiting for the patient to stop typing. The screen
   * calls it for "Try again" after a failed search and for the keyboard's search key; typing goes
   * through [setSearchQuery].
   */
  fun retryPlaceSearch() {
    val query = _uiState.value.searchQuery
    if (!isPlaceQueryLongEnough(query)) return
    searchJob?.cancel()
    _uiState.update { it.copy(isSearching = true, searchErrorRes = null, noSearchResults = false) }
    searchJob = viewModelScope.launch { searchPlaces(query) }
  }

  /** Shows the places found for [query]. A newer search cancels this one before it shows. */
  private suspend fun searchPlaces(query: String) {
    placeSearchRepository
        .search(query)
        .onSuccess { places ->
          val found = places.mapIndexedNotNull { index, place ->
            place.toSearchResult(index, query)
          }
          _uiState.update {
            it.copy(searchResults = found, isSearching = false, noSearchResults = found.isEmpty())
          }
        }
        .onFailure { e ->
          Log.e(TAG, "Error searching for a place", e)
          _uiState.update {
            it.copy(isSearching = false, searchErrorRes = R.string.guidanceSearchError)
          }
        }
  }

  /**
   * Follows the active circle and keeps [GuidanceUIState.destinations] up to date. Without a
   * profile, no place is listed and [GuidanceUIState.destinationsErrorRes] says so.
   */
  private fun loadDestinations() {
    viewModelScope.launch {
      val profile =
          profileRepository
              .getCurrentProfile()
              .onFailure { e -> Log.e(TAG, "Error fetching profile", e) }
              .getOrNull()
      if (profile == null) {
        showDestinationsError()
        return@launch
      }
      activeCircleRepository
          .activeCircleId(profile.uid, profile.circleIds)
          .distinctUntilChanged()
          .flatMapLatest { circleId ->
            // A new circle loads its own places: an error of the previous one no longer applies
            _uiState.update { it.copy(destinationsErrorRes = null) }
            if (circleId == null) flowOf(emptyList()) else destinationsOf(circleId)
          }
          .collect { destinations -> _uiState.update { it.copy(destinations = destinations) } }
    }
  }

  /**
   * The destinations of [circleId], in the order of [GuidanceUIState.destinations]. Each source
   * shows as soon as it loads. One that fails is left out without stopping the others, and sets
   * [GuidanceUIState.destinationsErrorRes].
   */
  private fun destinationsOf(circleId: String): Flow<List<GuidanceDestination>> =
      combine(
          nextAppointment(circleId).orOnError(null, "appointments"),
          savedPlacesRepository.observePlaces(circleId).orOnError(emptyList(), "saved places"),
          mediaLocationRepository.observeMarkers(circleId).orOnError(emptyList(), "memory places"),
      ) { appointment, places, pins ->
        val saved = places.mapNotNull { it.toDestination() }.sortedBy { it.name }
        val memories = pins.mapNotNull { it.toDestination() }.sortedBy { it.name }
        (listOfNotNull(appointment?.toDestination()) + saved + memories).withoutSamePlaces()
      }

  /**
   * Today's next appointment that isn't over and has a place. It follows the appointments as they
   * change. Today is read once, when the list starts (when the screen opens or the circle changes),
   * in the repository's zone. The time is read on each change, not on a timer, so one that ends
   * while the screen stays open is listed until the next change.
   */
  private fun nextAppointment(circleId: String): Flow<Appointment?> {
    val today = Instant.ofEpochMilli(nowMillis()).atZone(appointmentRepository.zone()).toLocalDate()
    return appointmentRepository
        .observeOccurrences(circleId, today, GUIDANCE_APPOINTMENT_DAYS)
        .map { occurrences ->
          val now = nowMillis()
          occurrences
              .map { it.value }
              .firstOrNull {
                it.statusAt(now) != CalendarStatus.PASSED && it.location?.pointOrNull() != null
              }
        }
  }

  /**
   * Starts with [fallback], so the other sources show without waiting for this one. If the flow
   * fails, it goes on with [fallback], logged, and the screen is told some places are missing.
   */
  private fun <T> Flow<T>.orOnError(fallback: T, what: String): Flow<T> = onStart {
    emit(fallback)
  }
      .catch { e ->
        Log.e(TAG, "Error loading the $what", e)
        showDestinationsError()
        emit(fallback)
      }

  private fun showDestinationsError() {
    _uiState.update { it.copy(destinationsErrorRes = R.string.guidanceDestinationsError) }
  }
}

/** Keeps the first destination at each place, in the order of the list. */
private fun List<GuidanceDestination>.withoutSamePlaces(): List<GuidanceDestination> =
    fold(emptyList()) { kept, next ->
      if (kept.any { it.point.isSamePlaceAs(next.point) }) kept else kept + next
    }

private fun Appointment.toDestination(): GuidanceDestination? =
    location?.toRoutePointOrNull()?.let {
      GuidanceDestination(id, title, it, GuidanceDestinationKind.APPOINTMENT)
    }

private fun Place.toDestination(): GuidanceDestination? =
    location.toRoutePointOrNull()?.let {
      GuidanceDestination(id, name, it, GuidanceDestinationKind.SAVED_PLACE)
    }

/** A pin without a place name is left out: the patient couldn't tell where it is. */
private fun MediaMarker.toDestination(): GuidanceDestination? =
    placeName
        ?.takeIf { it.isNotBlank() }
        ?.let { GuidanceDestination(id, it, RoutePoint(lat, lng), GuidanceDestinationKind.MEMORY) }

/**
 * A search result, named by what the patient searched for: "EPFL" means more to them than the
 * place's address, which is kept to tell results apart. So one without an address is left out: it
 * would look the same as the others.
 */
private fun GeoLocation.toSearchResult(index: Int, query: String): GuidanceDestination? {
  val point = toRoutePointOrNull()
  val address = placeName?.takeIf { it.isNotBlank() }
  if (point == null || address == null) return null
  return GuidanceDestination(
      index.toString(),
      query.trim(),
      point,
      GuidanceDestinationKind.SEARCH,
      address = address,
  )
}
