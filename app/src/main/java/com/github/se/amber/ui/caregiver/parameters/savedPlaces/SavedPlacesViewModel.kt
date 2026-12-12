// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.amber.R
import com.github.se.amber.data.WriteKind
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.SavedPlacesRepository
import com.github.se.amber.data.circle.SavedPlacesRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.location.LocationUpdate
import com.github.se.amber.data.location.LocationUpdatesRepository
import com.github.se.amber.data.location.LocationUpdatesRepositoryProvider
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.location.PlaceSearchRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.centerOrNull
import com.github.se.amber.model.location.isPreciseWithin
import com.github.se.amber.model.location.toGeoLocation
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.theme.isPlaceQueryLongEnough
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * UI state of the caregiver's Saved places screen. The errors are string resources, which the
 * screen resolves in the app language.
 */
sealed interface SavedPlacesUIState {
  data object Loading : SavedPlacesUIState

  /** Nothing can be shown: [errorMsgRes] replaces the screen, with a Retry button. */
  data class BlockingError(@param:StringRes val errorMsgRes: Int) : SavedPlacesUIState

  /**
   * The saved [places], by name. While a place is being added: the address search's text
   * [addQuery], cleaned as it is typed, [searchResults] of the search, [isSearching] while it runs,
   * [searchErrorRes] when the last search failed (shown where its results go, not as "no results"),
   * [pickedLocation] once a place found is picked, and [here] for "I'm here now". [errorMsgRes] is
   * a message to show once, then clear with [SavedPlacesViewModel.clearErrorMsg].
   *
   * [feedLost] means the list stopped updating after an error: [places] are the last ones known.
   * The screen shows it with a Retry button calling [SavedPlacesViewModel.retry], the only way to
   * get a live list again; [SavedPlacesViewModel.clearErrorMsg] doesn't end it. Meanwhile adding,
   * renaming and deleting are refused, since the change would never show in the list.
   */
  data class Content(
      val places: List<Place>,
      val addQuery: String = "",
      val searchResults: List<FoundPlace> = emptyList(),
      val isSearching: Boolean = false,
      @param:StringRes val searchErrorRes: Int? = null,
      val pickedLocation: GeoLocation? = null,
      val here: HereState = HereState.Idle,
      @param:StringRes val errorMsgRes: Int? = null,
      val feedLost: Boolean = false,
      /** Name typed in the add dialog, already cleaned by [InputValidation.PLACE_NAME]. */
      val addName: String = "",
      /** Name typed in the rename dialog, already cleaned by [InputValidation.PLACE_NAME]. */
      val renameName: String = "",
  ) : SavedPlacesUIState {
    /** The location Save would keep, or null while there is none to save. */
    val locationToSave: GeoLocation?
      get() = selectedLocationToSave(pickedLocation, here)

    /** Why the add name is refused, or null when it can be saved. */
    val addNameError: UiText?
      get() = InputValidation.PLACE_NAME.errorText(addName)

    /** Why the rename name is refused, or null when the text itself is fine. */
    val renameNameError: UiText?
      get() = InputValidation.PLACE_NAME.errorText(renameName)

    /** Whether Save in the add dialog can run for [pickedLocation] or [here]. */
    fun canSaveAdd(pickedLocation: GeoLocation? = this.pickedLocation): Boolean =
        !feedLost &&
            InputValidation.PLACE_NAME.isValid(addName) &&
            selectedLocationToSave(pickedLocation, here) != null

    /**
     * Whether Save in the rename dialog can run for a place currently named [originalName]. A valid
     * name that is the same as [originalName] stays disabled.
     */
    fun canSaveRename(originalName: String = ""): Boolean =
        !feedLost &&
            InputValidation.PLACE_NAME.isValid(renameName) &&
            renameName.trim() != originalName
  }
}

/** Where "I'm here now" is at. Every way it can end leaves [Locating]. */
sealed interface HereState {
  data object Idle : HereState

  /** Waiting for a precise position, at most [HERE_TIMEOUT_MILLIS]. */
  data object Locating : HereState

  /** The caregiver is at [location]: the screen can save it with a name. */
  data class Found(val location: GeoLocation) : HereState

  /** The user didn't let the app read the location: the screen can ask, then try again. */
  data object NoPermission : HereState

  /** The location is turned off in the phone's settings. */
  data object LocationOff : HereState

  /**
   * No position precise to [HERE_MAX_ACCURACY_METERS] came in time, for example indoors or with
   * only the approximate location allowed. The screen can suggest the address search instead.
   */
  data object NotFound : HereState
}

/**
 * Single place chosen in the add dialog: a search suggestion if one was tapped, otherwise the GPS
 * point from "I'm here now". Null when neither is set, so Save must stay disabled.
 */
internal fun selectedLocationToSave(
    pickedLocation: GeoLocation? = null,
    here: HereState = HereState.Idle,
): GeoLocation? = pickedLocation ?: (here as? HereState.Found)?.location

/** How precise "I'm here now" must be: the patient is walked to this point. */
internal const val HERE_MAX_ACCURACY_METERS = 50.0

/** How long "I'm here now" waits for a precise position. */
internal const val HERE_TIMEOUT_MILLIS = 30_000L

/** How long the caregiver must pause typing before an address search is sent. */
internal val PLACE_SEARCH_DEBOUNCE = 300.milliseconds

/**
 * Lets a caregiver keep the saved places of their active care circle: the live list, adding a place
 * found by address or where they stand, renaming and deleting one. Switching the active circle
 * shows the places of the new one.
 *
 * Writes don't wait for the server (see [SavedPlacesRepository.addPlace]), so there is no saving
 * state: a place shows up in the list at once. If the server refuses one later, the place goes away
 * again and the save or delete message is shown (see [SavedPlacesRepository.writeFailures]).
 *
 * A supplied [initialState] is used only by previews and screen tests and skips automatic loading.
 *
 * @param initialState Optional preview / test state.
 * @param connectivityMonitor Tells a search that failed because the phone is offline from one the
 *   search service refused, so only the first one asks to check the connection.
 * @param savedState Keeps the add-dialog name across process recreation. Null for previews/tests
 *   that do not need saved-state persistence.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SavedPlacesViewModel(
    initialState: SavedPlacesUIState? = null,
    placesRepository: SavedPlacesRepository? = null,
    profileRepository: ProfileRepository? = null,
    activeCircleRepository: ActiveCircleRepository? = null,
    placeSearchRepository: PlaceSearchRepository? = null,
    locationUpdatesRepository: LocationUpdatesRepository? = null,
    connectivityMonitor: ConnectivityMonitor? = null,
    private val placeSearchDebounce: Duration = PLACE_SEARCH_DEBOUNCE,
    private val savedState: SavedStateHandle? = null,
) : ViewModel() {

  /**
   * No-argument constructor for [androidx.lifecycle.viewmodel.compose.viewModel]. The debounce
   * parameter is a value class, so Java reflection cannot see a generated empty constructor.
   */
  constructor() : this(initialState = null)

  // Capture constructor args so lazy defaults can fall back without shadowing.
  private val placesRepositoryOverride = placesRepository
  private val profileRepositoryOverride = profileRepository
  private val activeCircleRepositoryOverride = activeCircleRepository
  private val placeSearchRepositoryOverride = placeSearchRepository
  private val locationUpdatesRepositoryOverride = locationUpdatesRepository
  private val connectivityMonitorOverride = connectivityMonitor

  // Resolved lazily so preview/test ViewModels with only [initialState] never touch Firebase.
  private val placesRepository: SavedPlacesRepository by lazy {
    placesRepositoryOverride ?: SavedPlacesRepositoryProvider.default.repository
  }
  private val profileRepository: ProfileRepository by lazy {
    profileRepositoryOverride ?: ProfileRepositoryProvider.default.repository
  }
  private val activeCircleRepository: ActiveCircleRepository by lazy {
    activeCircleRepositoryOverride ?: ActiveCircleRepositoryProvider.default.repository
  }
  private val placeSearchRepository: PlaceSearchRepository by lazy {
    placeSearchRepositoryOverride ?: PlaceSearchRepositoryProvider.default.repository
  }
  private val locationUpdatesRepository: LocationUpdatesRepository by lazy {
    locationUpdatesRepositoryOverride ?: LocationUpdatesRepositoryProvider.default.repository
  }
  private val connectivityMonitor: ConnectivityMonitor by lazy {
    connectivityMonitorOverride ?: ConnectivityMonitorProvider.default.monitor
  }

  /** The places, or why there are none yet. */
  private sealed interface Loaded {
    data object Loading : Loaded

    data class Failed(@param:StringRes val errorMsgRes: Int) : Loaded

    data class Places(
        val circleId: String,
        val places: List<Place>,
        val feedLost: Boolean = false,
    ) : Loaded
  }

  private data class Form(
      val addQuery: String = "",
      val searchResults: List<FoundPlace> = emptyList(),
      val isSearching: Boolean = false,
      @param:StringRes val searchErrorRes: Int? = null,
      val pickedLocation: GeoLocation? = null,
      val here: HereState = HereState.Idle,
      val addName: String = "",
      val renameName: String = "",
  )

  private val loaded = MutableStateFlow<Loaded>(Loaded.Loading)
  private val form =
      MutableStateFlow(Form(addName = savedState?.get<String>(ADD_NAME_KEY).orEmpty()))
  private val errorMsgRes = MutableStateFlow<Int?>(null)

  /** Fixed state for previews and screen tests when [initialState] was passed. */
  private val previewUiState: MutableStateFlow<SavedPlacesUIState>? = initialState?.let {
    MutableStateFlow(it)
  }

  val uiState: StateFlow<SavedPlacesUIState> =
      previewUiState?.asStateFlow()
          ?: combine(loaded, form, errorMsgRes) { loaded, form, errorMsgRes ->
                when (loaded) {
                  Loaded.Loading -> SavedPlacesUIState.Loading
                  is Loaded.Failed -> SavedPlacesUIState.BlockingError(loaded.errorMsgRes)
                  is Loaded.Places ->
                      SavedPlacesUIState.Content(
                          places = loaded.places,
                          addQuery = form.addQuery,
                          searchResults = form.searchResults,
                          isSearching = form.isSearching,
                          searchErrorRes = form.searchErrorRes,
                          pickedLocation = form.pickedLocation,
                          here = form.here,
                          errorMsgRes = errorMsgRes,
                          feedLost = loaded.feedLost,
                          addName = form.addName,
                          renameName = form.renameName,
                      )
                }
              }
              .stateIn(viewModelScope, SharingStarted.Eagerly, SavedPlacesUIState.Loading)

  private var loadJob: Job? = null
  private var searchJob: Job? = null
  private var hereJob: Job? = null

  /** Latest address field text; a search result is kept only if it still matches this. */
  private var addressQuery: String = ""

  init {
    if (initialState == null) {
      viewModelScope.launch { form.collect { savedState?.set(ADD_NAME_KEY, it.addName) } }
      load()
      viewModelScope.launch {
        // Qualify with this so we use the lazy property, not the nullable constructor param.
        this@SavedPlacesViewModel.placesRepository.writeFailures.collect { failure ->
          Log.e(TAG, "The server refused a place write", failure.error)
          errorMsgRes.value =
              if (failure.write == WriteKind.DELETE) R.string.savedPlacesErrorDelete
              else R.string.savedPlacesErrorSave
        }
      }
    }
  }

  /**
   * Loads everything again and shows the loading state. Also ends
   * [SavedPlacesUIState.Content.feedLost]. No-op when the ViewModel was created with
   * [initialState].
   */
  fun retry() {
    if (previewUiState != null) return
    load()
  }

  /** Clears the message shown once. */
  fun clearErrorMsg() {
    val preview = previewUiState
    if (preview != null) {
      val current = preview.value
      if (current is SavedPlacesUIState.Content) {
        preview.value = current.copy(errorMsgRes = null)
      }
      return
    }
    errorMsgRes.value = null
  }

  /**
   * Sets the address search's text, cleaned by [InputValidation.PLACE_QUERY] as it is typed, and
   * searches it. Typing means neither the place picked nor "I'm here now" is the place to save
   * anymore.
   */
  fun setAddressQuery(query: String) {
    clearHere()
    val cleaned = InputValidation.PLACE_QUERY.clean(query)
    form.value = form.value.copy(addQuery = cleaned, pickedLocation = null)
    searchAddress(cleaned)
  }

  /**
   * Picks [place] from the places found as the place to save, shows it by its name in the address
   * field, and drops the list. The saved place has its own name, so its location keeps the address.
   * Picking a place means "I'm here now" is no longer the place to save.
   */
  fun pickSuggestion(place: FoundPlace) {
    clearHere()
    form.value =
        form.value.copy(
            addQuery = place.location.placeName.orEmpty(),
            pickedLocation = place.withAddressAsName(),
        )
    searchAddress("")
  }

  /**
   * Empties the address field and drops the place picked, when the caregiver turns to "I'm here
   * now" instead. "I'm here now" itself is left as it is.
   */
  fun clearAddressSearch() {
    form.value = form.value.copy(addQuery = "", pickedLocation = null)
    searchAddress("")
  }

  /**
   * Looks up [query] as an address once typing pauses for [PLACE_SEARCH_DEBOUNCE]. A newer query
   * cancels the previous wait/search. A short or blank query clears the results at once. A result
   * (or its [SavedPlacesUIState.Content.searchErrorRes]) is applied only if [query] is still the
   * text in the field, so a slow older search cannot replace a newer one. It looks around the
   * circle's saved places first.
   */
  fun searchAddress(query: String) {
    searchJob?.cancel()
    addressQuery = query
    if (!isPlaceQueryLongEnough(query)) {
      form.value =
          form.value.copy(searchResults = emptyList(), isSearching = false, searchErrorRes = null)
      return
    }
    form.value = form.value.copy(isSearching = true, searchErrorRes = null)
    // Cancelled by a newer search or by closeForm
    searchJob = viewModelScope.launch {
      delay(placeSearchDebounce)
      if (!isActive || addressQuery != query) return@launch
      val near = (loaded.value as? Loaded.Places)?.places?.map { it.location }?.centerOrNull()
      val result = placeSearchRepository.searchNear(query, near)
      if (!isActive || addressQuery != query) return@launch
      result.onFailure { e -> Log.e(TAG, "Error searching an address", e) }
      form.value =
          form.value.copy(
              searchResults = result.getOrDefault(emptyList()),
              isSearching = false,
              searchErrorRes =
                  when {
                    result.isSuccess -> null
                    connectivityMonitor.isOnline.value -> R.string.savedPlacesErrorSearchFailed
                    else -> R.string.savedPlacesErrorSearch
                  },
          )
    }
  }

  /**
   * Finds where the caregiver stands, for "I'm here now". Ends in [HereState.Found], or says why
   * not. Without the permission, it ends at once in [HereState.NoPermission]: call it again once
   * the user allowed it.
   */
  fun locateHere() {
    hereJob?.cancel()
    if (!locationUpdatesRepository.hasPermission()) {
      setHere(HereState.NoPermission)
      return
    }
    setHere(HereState.Locating)
    // Cancelled by a new call or by closeForm, which set the state themselves
    hereJob = viewModelScope.launch {
      val result =
          try {
            withTimeoutOrNull(HERE_TIMEOUT_MILLIS) { firstPreciseUpdate() } ?: HereState.NotFound
          } catch (e: CancellationException) {
            throw e
          } catch (_: SecurityException) {
            HereState.NoPermission
          } catch (e: Exception) {
            // No position at all, e.g. without Google Play services
            Log.e(TAG, "Error reading the location", e)
            HereState.NotFound
          }
      setHere(result)
    }
  }

  /**
   * Drops a finished or in-progress "I'm here now" result, so only one selected location stays
   * active. [setAddressQuery] and [pickSuggestion] call it.
   */
  fun clearHere() {
    hereJob?.cancel()
    setHere(HereState.Idle)
  }

  /** Forgets the address search, "I'm here now", and the add name, when the add form closes. */
  fun closeForm() {
    searchJob?.cancel()
    hereJob?.cancel()
    addressQuery = ""
    form.value = Form(renameName = form.value.renameName)
  }

  /**
   * Updates the add-dialog name: [InputValidation.PLACE_NAME.clean] removes pasted invisible
   * characters and cuts at the limit.
   *
   * @param name The name typed in the add dialog; defaults to empty to clear the field.
   */
  fun setAddName(name: String = "") {
    val cleaned = InputValidation.PLACE_NAME.clean(name)
    val preview = previewUiState
    if (preview != null) {
      val content = preview.value as? SavedPlacesUIState.Content ?: return
      preview.value = content.copy(addName = cleaned)
    } else {
      form.value = form.value.copy(addName = cleaned)
    }
  }

  /**
   * Updates the rename-dialog name: [InputValidation.PLACE_NAME.clean] removes pasted invisible
   * characters and cuts at the limit.
   *
   * @param name The name typed in the rename dialog; defaults to empty to clear the field.
   */
  fun setRenameName(name: String = "") {
    val cleaned = InputValidation.PLACE_NAME.clean(name)
    val preview = previewUiState
    if (preview != null) {
      val content = preview.value as? SavedPlacesUIState.Content ?: return
      preview.value = content.copy(renameName = cleaned)
    } else {
      form.value = form.value.copy(renameName = cleaned)
    }
  }

  /**
   * Puts [place]'s current name into the rename field so the dialog can open on it.
   *
   * @param place The place being renamed; required, so there is no default.
   */
  fun beginRename(place: Place) {
    setRenameName(place.name)
  }

  /** Clears the rename field when the rename dialog closes. */
  fun clearRenameName() {
    setRenameName()
  }

  /** Saves a new place named [name] at [location], found by the search or by "I'm here now". */
  fun addPlace(name: String, location: GeoLocation) =
      write(R.string.savedPlacesErrorSave) { circleId ->
        placesRepository.addPlace(circleId, Place(name = name, location = location))
      }

  /**
   * Saves the add-dialog name at [location], if [InputValidation.PLACE_NAME] accepts it. The stored
   * name is trimmed.
   *
   * @param location Where to save the place; required, so there is no default.
   */
  fun saveAddPlace(location: GeoLocation) {
    val typed = formAddName()
    val name = typed.trim()
    if (!InputValidation.PLACE_NAME.isValid(typed)) return
    addPlace(name, location)
  }

  /** Gives [place] the new name [name]. Its location stays. */
  fun renamePlace(place: Place, name: String) =
      write(R.string.savedPlacesErrorSave) { circleId ->
        placesRepository.updatePlace(circleId, place.copy(name = name))
      }

  /**
   * Saves the rename-dialog name onto [place], if [InputValidation.PLACE_NAME] accepts it and it
   * differs from the current name. The stored name is trimmed.
   *
   * @param place The place to rename; required, so there is no default.
   */
  fun saveRenamePlace(place: Place) {
    val typed = formRenameName()
    val name = typed.trim()
    if (!InputValidation.PLACE_NAME.isValid(typed)) return
    if (name == place.name) return
    renamePlace(place, name)
  }

  private fun formAddName(): String =
      (previewUiState?.value as? SavedPlacesUIState.Content)?.addName ?: form.value.addName

  private fun formRenameName(): String =
      (previewUiState?.value as? SavedPlacesUIState.Content)?.renameName ?: form.value.renameName

  /** Deletes the place [placeId]. The screen asks "Are you sure?" before calling it. */
  fun deletePlace(placeId: String) =
      write(R.string.savedPlacesErrorDelete) { circleId ->
        placesRepository.deletePlace(circleId, placeId)
      }

  /**
   * Runs [save] (an add, rename or delete) on the loaded circle, and shows [failureMsgRes] if it
   * fails. Does nothing while the places aren't loaded: there is no circle to write to yet. Refused
   * with a message once the list stopped updating, since the change would never show.
   */
  private fun write(@StringRes failureMsgRes: Int, save: suspend (String) -> Result<*>) {
    val loadedPlaces = loaded.value as? Loaded.Places ?: return
    if (loadedPlaces.feedLost) {
      errorMsgRes.value = R.string.savedPlacesErrorStopped
      return
    }
    val circleId = loadedPlaces.circleId
    viewModelScope.launch {
      save(circleId).onFailure { e ->
        Log.e(TAG, "Error saving a place", e)
        errorMsgRes.value = failureMsgRes
      }
    }
  }

  private fun setHere(here: HereState) {
    form.value = form.value.copy(here = here)
  }

  /** The first position precise enough, or why there is none. Never a last known position. */
  private suspend fun firstPreciseUpdate(): HereState =
      locationUpdatesRepository
          .observeLocation()
          .map { update ->
            when (update) {
              LocationUpdate.LocationOff -> HereState.LocationOff
              LocationUpdate.Searching -> null
              is LocationUpdate.Position ->
                  update.position
                      .takeIf { !it.isLastKnown && it.isPreciseWithin(HERE_MAX_ACCURACY_METERS) }
                      ?.let { HereState.Found(it.toGeoLocation()) }
            }
          }
          .filterNotNull()
          .firstOrNull() ?: HereState.NotFound

  /** Loads the profile, then follows the active circle and its places. */
  private fun load() {
    loadJob?.cancel()
    loaded.value = Loaded.Loading
    errorMsgRes.value = null
    loadJob = viewModelScope.launch {
      val profile =
          profileRepository.getCurrentProfile().getOrElse { e ->
            Log.e(TAG, "Error fetching profile", e)
            loaded.value = Loaded.Failed(R.string.savedPlacesErrorLoadProfile)
            return@launch
          }
              ?: run {
                loaded.value = Loaded.Failed(R.string.savedPlacesErrorNoProfile)
                return@launch
              }

      activeCircleRepository
          .activeCircleId(profile.uid, profile.circleIds)
          .distinctUntilChanged()
          .flatMapLatest { circleId ->
            if (circleId == null) flowOf(Loaded.Failed(R.string.savedPlacesErrorNoCircle))
            else placesOf(circleId)
          }
          .collect { loaded.value = it }
    }
  }

  /**
   * The places of [circleId] by name, starting with [Loaded.Loading]. If they stop with an error,
   * the places already shown stay, marked [Loaded.Places.feedLost] until [retry]: the listener is
   * gone, so nothing would update them. With none shown yet, the error replaces the screen.
   */
  private fun placesOf(circleId: String): Flow<Loaded> {
    var shown: Loaded.Places? = null
    return placesRepository
        .observePlaces(circleId)
        .map<List<Place>, Loaded> { places ->
          Loaded.Places(circleId, places.sortedBy { it.name.lowercase() }).also { shown = it }
        }
        .onStart { emit(Loaded.Loading) }
        .catch { e ->
          Log.e(TAG, "Error observing the places", e)
          emit(shown?.copy(feedLost = true) ?: Loaded.Failed(R.string.savedPlacesErrorLoad))
        }
  }

  companion object {
    private const val TAG = "SavedPlacesViewModel"
    private const val ADD_NAME_KEY = "savedPlacesAddName"

    /** Gives the view model its saved state, which the default factory wouldn't. */
    val Factory = viewModelFactory {
      initializer { SavedPlacesViewModel(savedState = createSavedStateHandle()) }
    }
  }
}
