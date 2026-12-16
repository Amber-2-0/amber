// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import androidx.lifecycle.SavedStateHandle
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleError
import com.github.se.amber.data.circle.FakePlacesRepository
import com.github.se.amber.data.circle.SavedPlacesRepositoryProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.helpers.WriteFailure
import com.github.se.amber.data.helpers.WriteKind
import com.github.se.amber.data.location.FakeLocationUpdatesRepository
import com.github.se.amber.data.location.LocationUpdate
import com.github.se.amber.data.location.LocationUpdatesRepositoryProvider
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.location.PlaceSearchRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.LAUSANNE_ADDRESS
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.TestPlaces.GENEVA
import com.github.se.amber.model.location.TestPlaces.LAUSANNE
import com.github.se.amber.model.location.TestPositions.APPROXIMATE_ACCURACY_METERS
import com.github.se.amber.model.location.TestPositions.GPS_ACCURACY_METERS
import com.github.se.amber.model.location.TestPositions.LAUSANNE_FLON
import com.github.se.amber.model.location.centerOrNull
import com.github.se.amber.model.location.found
import com.github.se.amber.model.location.toGeoLocation
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.common.location.LocationField
import com.github.se.amber.ui.utils.UiText
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.spyk
import io.mockk.unmockkObject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SavedPlacesViewModelTest {

  /** The active circle, which the test switches through [activeId]. */
  private class FakeActiveCircleRepository(initial: String?) : ActiveCircleRepository {
    val activeId = MutableSharedFlow<String?>(replay = 1).apply { tryEmit(initial) }

    override fun activeCircleId(uid: String, circleIds: List<String>): Flow<String?> = activeId

    override suspend fun setActiveCircle(uid: String, id: String) = activeId.emit(id)

    override suspend fun clear(uid: String) = activeId.emit(null)
  }

  /** An address search that answers each query when the test completes [answers] for it. */
  private class FakePlaceSearch : PlaceSearchRepository {
    val answers = mutableMapOf<String, CompletableDeferred<Result<List<FoundPlace>>>>()
    /** Where each query was searched around, by query. */
    val near = mutableMapOf<String, GeoLocation?>()

    override suspend fun searchNear(query: String, near: GeoLocation?): Result<List<FoundPlace>> {
      this.near[query] = near
      return answers.getOrPut(query) { CompletableDeferred() }.await()
    }
  }

  private val dispatcher = UnconfinedTestDispatcher()

  /** A zero-width space: invisible, so a user can only paste it, and the rules remove it. */
  private val invisible = "\u200B"
  private val circles = spyk(FakePlacesRepository())
  private val profiles = mockk<ProfileRepository>()
  private val activeCircle = FakeActiveCircleRepository("circle1")
  private val search = FakePlaceSearch()
  private val location = FakeLocationUpdatesRepository(permission = true)
  private val connectivity = FakeConnectivityMonitor()

  private val caregiver =
      UserProfile(uid = "care", role = Role.CAREGIVER, circleIds = listOf("circle1", "circle2"))
  /** Not capitalized, unlike [home], so a list by name must ignore case to show it first. */
  private val bakery = Place(id = "bakery", name = "bakery", location = GENEVA)
  private val home = Place(id = "home", name = "Home", location = LAUSANNE)
  private val preciseHere = LAUSANNE_FLON.copy(accuracyMeters = GPS_ACCURACY_METERS)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    clearMocks(circles, answers = false, recordedCalls = true)
    coEvery { profiles.getCurrentProfile() } returns Result.success(caregiver)
    circles.places.value = mapOf("circle1" to listOf(bakery, home))
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(
      placeSearchDebounce: Duration = Duration.ZERO,
      placeSearchRepository: PlaceSearchRepository = search,
  ) =
      SavedPlacesViewModel(
          placesRepository = circles,
          profileRepository = profiles,
          activeCircleRepository = activeCircle,
          placeSearchRepository = placeSearchRepository,
          locationUpdatesRepository = location,
          connectivityMonitor = connectivity,
          placeSearchDebounce = placeSearchDebounce,
      )

  private val SavedPlacesViewModel.content
    get() = uiState.value as SavedPlacesUIState.Content

  @Test
  fun initialState_skipsLoad_andRetryLeavesItUnchanged() =
      runTest(dispatcher) {
        val initial = SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad)
        val viewModel =
            SavedPlacesViewModel(
                initialState = initial,
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
            )

        assertEquals(initial, viewModel.uiState.value)
        viewModel.retry()
        assertEquals(initial, viewModel.uiState.value)
      }

  @Test
  fun constructorWithoutRepositories_loadsTheActiveCirclePlaces() =
      runTest(dispatcher) {
        mockkObject(SavedPlacesRepositoryProvider.Companion)
        mockkObject(ProfileRepositoryProvider.Companion)
        mockkObject(ActiveCircleRepositoryProvider.Companion)
        mockkObject(PlaceSearchRepositoryProvider.Companion)
        mockkObject(LocationUpdatesRepositoryProvider.Companion)
        every { SavedPlacesRepositoryProvider.default } returns
            SavedPlacesRepositoryProvider { circles }
        every { ProfileRepositoryProvider.default } returns ProfileRepositoryProvider { profiles }
        every { ActiveCircleRepositoryProvider.default } returns
            ActiveCircleRepositoryProvider { activeCircle }
        every { PlaceSearchRepositoryProvider.default } returns
            PlaceSearchRepositoryProvider { search }
        every { LocationUpdatesRepositoryProvider.default } returns
            LocationUpdatesRepositoryProvider { location }
        try {
          assertEquals(
              setOf("bakery", "Home"),
              SavedPlacesViewModel().content.places.map { it.name }.toSet(),
          )
        } finally {
          unmockkObject(SavedPlacesRepositoryProvider.Companion)
          unmockkObject(ProfileRepositoryProvider.Companion)
          unmockkObject(ActiveCircleRepositoryProvider.Companion)
          unmockkObject(PlaceSearchRepositoryProvider.Companion)
          unmockkObject(LocationUpdatesRepositoryProvider.Companion)
        }
      }

  @Test
  fun initialState_closingTheFormDoesNotReadTheDefaultPlaceSearch() =
      runTest(dispatcher) {
        mockkObject(PlaceSearchRepositoryProvider.Companion)
        every { PlaceSearchRepositoryProvider.default } returns
            PlaceSearchRepositoryProvider { error("The default place search was read") }
        try {
          val viewModel =
              SavedPlacesViewModel(initialState = SavedPlacesUIState.Content(places = listOf(home)))
          viewModel.closeForm()
          assertEquals(SavedPlacesUIState.Content(places = listOf(home)), viewModel.uiState.value)
        } finally {
          unmockkObject(PlaceSearchRepositoryProvider.Companion)
        }
      }

  @Test
  fun activeCirclePlaces_areSortedByNameIgnoringCase() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        assertEquals(listOf(bakery, home), viewModel.content.places)
      }

  @Test
  fun switchingTheActiveCircle_showsThatCircleAndWritesThere() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        activeCircle.activeId.emit("circle2")
        assertEquals(emptyList<Place>(), viewModel.content.places)

        viewModel.addPlace("Café", GENEVA)
        assertEquals(listOf("Café"), circles.places.value["circle2"].orEmpty().map { it.name })
      }

  @Test
  fun initialState_clearErrorMsg_onlyClearsContentErrors() =
      runTest(dispatcher) {
        val loading =
            SavedPlacesViewModel(
                initialState = SavedPlacesUIState.Loading,
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
            )
        loading.clearErrorMsg()
        assertEquals(SavedPlacesUIState.Loading, loading.uiState.value)

        val content =
            SavedPlacesViewModel(
                initialState =
                    SavedPlacesUIState.Content(
                        places = listOf(home),
                        errorMsgRes = R.string.savedPlacesErrorSave,
                    ),
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
            )
        content.clearErrorMsg()
        assertNull(content.content.errorMsgRes)
      }

  @Test
  fun missingProfileOrCircleReplacesTheScreen() =
      runTest(dispatcher) {
        coEvery { profiles.getCurrentProfile() } returns Result.failure(IllegalStateException())
        assertEquals(
            SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoadProfile),
            createViewModel().uiState.value,
        )

        coEvery { profiles.getCurrentProfile() } returns Result.success(null)
        assertEquals(
            SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorNoProfile),
            createViewModel().uiState.value,
        )

        coEvery { profiles.getCurrentProfile() } returns Result.success(caregiver)
        activeCircle.activeId.emit(null)
        val noCircle = createViewModel()
        assertEquals(
            SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorNoCircle),
            noCircle.uiState.value,
        )
        // With no circle there is nowhere to save: nothing is written
        val before = circles.places.value
        noCircle.addPlace("Café", GENEVA)
        assertEquals(before, circles.places.value)
      }

  @Test
  fun feedFailingBeforeAnyPlacesReplacesTheScreenUntilRetry() =
      runTest(dispatcher) {
        circles.feedFailure.value = CareCircleError.PermissionDenied
        val viewModel = createViewModel()
        assertEquals(
            SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad),
            viewModel.uiState.value,
        )

        circles.feedFailure.value = null
        viewModel.retry()
        assertEquals(listOf(bakery, home), viewModel.content.places)
      }

  @Test
  fun feedFailingAfterPlacesKeepsThemRefusesChangesAndOnlyRetryBringsItBack() =
      runTest(dispatcher) {
        val viewModel = createViewModel()

        // Twice, so a failure after a retry is handled the same way
        repeat(2) { round ->
          val before = viewModel.content.places
          circles.feedFailure.value = CareCircleError.Network
          assertEquals(before, viewModel.content.places)
          assertTrue(viewModel.content.feedLost)

          // Dismissing a message doesn't make the list live again
          viewModel.clearErrorMsg()
          assertTrue(viewModel.content.feedLost)
          // A change now would never show in the list: refused, and nothing is written
          viewModel.addPlace("Café $round", GENEVA)
          assertEquals(R.string.savedPlacesErrorStopped, viewModel.content.errorMsgRes)
          assertEquals(
              before,
              circles.places.value.getValue("circle1").sortedBy { it.name.lowercase() },
          )

          circles.feedFailure.value = null
          viewModel.retry()
          assertFalse(viewModel.content.feedLost)
          // Live again: a place added now shows up
          viewModel.addPlace("Café $round", GENEVA)
          assertTrue(viewModel.content.places.any { it.name == "Café $round" })
        }
      }

  @Test
  fun aWriteTheServerRefusesLaterSaysSoEveryTime() =
      runTest(dispatcher) {
        val viewModel = createViewModel()

        // The same refusal twice in a row is said twice
        repeat(2) {
          circles.refusals.emit(
              WriteFailure("id1", WriteKind.ADD, CareCircleError.PermissionDenied)
          )
          assertEquals(R.string.savedPlacesErrorSave, viewModel.content.errorMsgRes)
          viewModel.clearErrorMsg()
        }
        circles.refusals.emit(
            WriteFailure(home.id, WriteKind.UPDATE, CareCircleError.PermissionDenied)
        )
        assertEquals(R.string.savedPlacesErrorSave, viewModel.content.errorMsgRes)
        circles.refusals.emit(WriteFailure(home.id, WriteKind.DELETE, CareCircleError.NotFound))
        assertEquals(R.string.savedPlacesErrorDelete, viewModel.content.errorMsgRes)
      }

  @Test
  fun addRenameAndDeleteShowInTheList() =
      runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.addPlace("Café", GENEVA)
        val cafe = viewModel.content.places.first { it.name == "Café" }
        assertEquals(GENEVA, cafe.location)

        viewModel.renamePlace(home, "My home")
        assertEquals(LAUSANNE, viewModel.content.places.first { it.id == home.id }.location)

        viewModel.deletePlace(bakery.id)
        assertEquals(listOf("Café", "My home"), viewModel.content.places.map { it.name })
      }

  @Test
  fun addressSearch_cleansWhatIsTyped_andSearchesTheCleanedText() =
      runTest(dispatcher) {
        val viewModel = createViewModel()

        // An invisible character a user can only paste goes, and the cleaned text is searched
        viewModel.setAddressQuery("Rue$invisible du Midi")
        assertEquals("Rue du Midi", viewModel.content.addQuery)
        assertTrue(search.answers.containsKey("Rue du Midi"))
        // Typing stops at the rule's limit
        viewModel.setAddressQuery("R".repeat(InputValidation.PLACE_QUERY_MAX_LENGTH + 1))
        assertEquals(InputValidation.PLACE_QUERY_MAX_LENGTH, viewModel.content.addQuery.length)

        // Picking a place found shows its name and drops the list; closing the form forgets it
        viewModel.setAddressQuery("Lausanne")
        search.answers.getValue("Lausanne").complete(Result.success(listOf(LAUSANNE).found()))
        viewModel.pickSuggestion(FoundPlace(LAUSANNE, LAUSANNE_ADDRESS))
        assertEquals(LAUSANNE.placeName, viewModel.content.addQuery)
        assertTrue(viewModel.content.searchResults.isEmpty())
        viewModel.closeForm()
        assertEquals("", viewModel.content.addQuery)
      }

  @Test
  fun addForm_savesOnlyTheLastLocationChosen_aPlaceFoundOrWhereTheCaregiverIs() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        val found = FoundPlace(LAUSANNE, LAUSANNE_ADDRESS)
        val here = HereState.Found(preciseHere.toGeoLocation())

        // Picking a place found after "I'm here now" saves the place, with its address
        viewModel.locateHere()
        location.updates.value = LocationUpdate.Position(preciseHere)
        assertEquals(here.location, viewModel.content.locationToSave)
        viewModel.pickSuggestion(found)
        assertEquals(HereState.Idle, viewModel.content.here)
        assertEquals(found.withAddressAsName(), viewModel.content.pickedLocation)
        assertEquals(found.withAddressAsName(), viewModel.content.locationToSave)

        // Typing again leaves nothing to save until a place is picked
        viewModel.setAddressQuery("Lausanne")
        assertNull(viewModel.content.pickedLocation)
        assertNull(viewModel.content.locationToSave)

        // Turning to "I'm here now" empties the field and drops the place picked, not the position
        viewModel.pickSuggestion(found)
        viewModel.locateHere()
        viewModel.clearAddressSearch()
        assertEquals("", viewModel.content.addQuery)
        assertNull(viewModel.content.pickedLocation)
        assertEquals(here, viewModel.content.here)
        assertEquals(here.location, viewModel.content.locationToSave)

        // Typing drops "I'm here now" too
        viewModel.setAddressQuery("Lausanne")
        assertEquals(HereState.Idle, viewModel.content.here)
        assertNull(viewModel.content.locationToSave)
      }

  @Test
  fun failedWritesChangeNothingAndSaySoEveryTime() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        circles.failWith = CareCircleError.InvalidPlace

        // The same failure twice in a row is said twice
        repeat(2) {
          viewModel.addPlace(" ", GENEVA)
          assertEquals(R.string.savedPlacesErrorSave, viewModel.content.errorMsgRes)
          viewModel.clearErrorMsg()
        }
        viewModel.renamePlace(home, " ")
        assertEquals(R.string.savedPlacesErrorSave, viewModel.content.errorMsgRes)
        viewModel.deletePlace(home.id)
        assertEquals(R.string.savedPlacesErrorDelete, viewModel.content.errorMsgRes)
        assertEquals(listOf(bakery, home), viewModel.content.places)
      }

  @Test
  fun addressSearch_successShowsResultsAndClearsTheBusyFlag() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.setAddressQuery("Lausanne")
        assertTrue(viewModel.content.isSearching)
        search.answers.getValue("Lausanne").complete(Result.success(listOf(LAUSANNE).found()))
        assertFalse(viewModel.content.isSearching)
        assertEquals(listOf(LAUSANNE).found(), viewModel.content.searchResults)
      }

  @Test
  fun addressSearch_looksAroundTheCirclesSavedPlaces_orAroundNothingWithoutAnyOrBeforeTheyLoad() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.setAddressQuery("Lausanne")
        assertEquals(
            listOf(bakery, home).map { it.location }.centerOrNull(),
            search.near["Lausanne"],
        )

        circles.places.value = mapOf("circle1" to emptyList())
        viewModel.setAddressQuery("Geneva")
        assertTrue(search.near.containsKey("Geneva"))
        assertNull(search.near["Geneva"])

        // No active circle: no places loaded to look around
        activeCircle.activeId.emit(null)
        viewModel.setAddressQuery("Zurich")
        assertTrue(search.near.containsKey("Zurich"))
        assertNull(search.near["Zurich"])
      }

  @Test
  fun addressSearch_failureClearsResultsAndSaysSo_eachTime() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        for (query in listOf("Geneva", "Geneva Cornavin")) {
          viewModel.setAddressQuery(query)
          search.answers.getValue(query).complete(Result.failure(IllegalStateException()))
          assertFalse(viewModel.content.isSearching)
          assertEquals(emptyList<FoundPlace>(), viewModel.content.searchResults)
          // online, so it's the search service, not the connection; shown under the field, not
          // as a popup
          assertEquals(R.string.savedPlacesErrorSearchFailed, viewModel.content.searchErrorRes)
          assertNull(viewModel.content.errorMsgRes)
        }
        // A new search drops the old failure while it runs
        viewModel.setAddressQuery("Geneva Gare")
        assertNull(viewModel.content.searchErrorRes)
      }

  @Test
  fun addressSearch_failingOffline_asksToCheckTheConnection() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        connectivity.isOnline.value = false

        viewModel.setAddressQuery("Geneva")
        search.answers.getValue("Geneva").complete(Result.failure(IllegalStateException()))
        assertEquals(R.string.errorOffline, viewModel.content.searchErrorRes)
      }

  @Test
  fun addressSearch_newerQueryIgnoresTheOlderAnswer() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.setAddressQuery("Lau")
        viewModel.setAddressQuery("Lausanne Flon")
        search.answers["Lau"]?.complete(Result.success(listOf(GENEVA).found()))
        assertTrue(viewModel.content.isSearching)
        search.answers.getValue("Lausanne Flon").complete(Result.success(listOf(LAUSANNE).found()))
        assertEquals(listOf(LAUSANNE).found(), viewModel.content.searchResults)
      }

  @Test
  fun addressSearch_staleFailureDoesNotReplaceTheNewerResult() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.setAddressQuery("Zurich")
        val stale = search.answers.getValue("Zurich")
        viewModel.setAddressQuery("Bern")
        stale.complete(Result.failure(IllegalStateException("stale")))
        assertNull(viewModel.content.errorMsgRes)
        assertTrue(viewModel.content.isSearching)
        search.answers.getValue("Bern").complete(Result.success(listOf(GENEVA).found()))
        assertEquals(listOf(GENEVA).found(), viewModel.content.searchResults)
      }

  @Test
  fun addressSearch_answerAfterCancellationDoesNotReplaceTheNewerResult() =
      runTest(dispatcher) {
        val swallowing =
            object : PlaceSearchRepository {
              val gates = mutableMapOf<String, CompletableDeferred<Result<List<FoundPlace>>>>()

              override suspend fun searchNear(
                  query: String,
                  near: GeoLocation?,
              ): Result<List<FoundPlace>> =
                  try {
                    gates.getOrPut(query) { CompletableDeferred() }.await()
                  } catch (_: CancellationException) {
                    Result.success(listOf(GENEVA).found())
                  }
            }
        val viewModel = createViewModel(placeSearchRepository = swallowing)

        viewModel.setAddressQuery("Zurich")
        viewModel.setAddressQuery("Bern")

        assertTrue(viewModel.content.isSearching)
        assertEquals(emptyList<FoundPlace>(), viewModel.content.searchResults)
        swallowing.gates.getValue("Bern").complete(Result.success(listOf(LAUSANNE).found()))
        assertEquals(listOf(LAUSANNE).found(), viewModel.content.searchResults)
      }

  @Test
  fun addressSearch_tooShortOrBlankQueryClearsResultsAtOnce() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.setAddressQuery("Lausanne")
        search.answers.getValue("Lausanne").complete(Result.success(listOf(LAUSANNE).found()))
        assertEquals(listOf(LAUSANNE).found(), viewModel.content.searchResults)

        viewModel.setAddressQuery("La")
        assertEquals(emptyList<FoundPlace>(), viewModel.content.searchResults)
        assertFalse(viewModel.content.isSearching)

        // Same completed answer is reused; only the clear-on-blank path matters here.
        viewModel.setAddressQuery("Lausanne")
        assertEquals(listOf(LAUSANNE).found(), viewModel.content.searchResults)
        viewModel.setAddressQuery(" ")
        assertEquals(emptyList<FoundPlace>(), viewModel.content.searchResults)
        assertFalse(viewModel.content.isSearching)
      }

  @Test
  fun addressSearch_closingTheFormStopsTheSearch() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.setAddressQuery("Bern")
        assertTrue(viewModel.content.isSearching)
        viewModel.closeForm()
        assertFalse(viewModel.content.isSearching)
      }

  @Test
  fun addressSearch_showsAnAlreadyAvailableAnswerAfterTheTypingPause() =
      runTest(dispatcher) {
        val expected = listOf(FoundPlace(LAUSANNE, LAUSANNE_ADDRESS))
        search.answers["Lausanne"] = CompletableDeferred(Result.success(expected))
        val viewModel = createViewModel(placeSearchDebounce = LocationField.SEARCH_DEBOUNCE)

        viewModel.setAddressQuery("Lausanne")
        assertTrue(viewModel.content.isSearching)
        assertTrue(search.near.isEmpty())
        advanceUntilIdle()

        assertEquals(expected, viewModel.content.searchResults)
        assertFalse(viewModel.content.isSearching)
        assertNull(viewModel.content.searchErrorRes)
      }

  @Test
  fun addressSearch_waitsForTypingPauseBeforeSending() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(testDispatcher)
    try {
      val viewModel = createViewModel(placeSearchDebounce = 300.milliseconds)
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value is SavedPlacesUIState.Content)

      viewModel.setAddressQuery("Lausanne")
      runCurrent()
      assertTrue(viewModel.content.isSearching)
      assertTrue(search.answers.isEmpty())

      advanceTimeBy(299)
      runCurrent()
      assertTrue(search.answers.isEmpty())

      advanceTimeBy(1)
      runCurrent()
      assertTrue(search.answers.containsKey("Lausanne"))
      search.answers.getValue("Lausanne").complete(Result.success(listOf(LAUSANNE).found()))
      advanceUntilIdle()
      assertEquals(listOf(LAUSANNE).found(), viewModel.content.searchResults)

      // A newer keystroke restarts the pause
      search.answers.clear()
      viewModel.setAddressQuery("Lau")
      runCurrent()
      advanceTimeBy(200)
      viewModel.setAddressQuery("Lausanne Flon")
      runCurrent()
      advanceTimeBy(299)
      runCurrent()
      assertTrue(search.answers.isEmpty())
      advanceTimeBy(1)
      runCurrent()
      assertTrue(search.answers.containsKey("Lausanne Flon"))
      assertFalse(search.answers.containsKey("Lau"))
    } finally {
      Dispatchers.setMain(dispatcher)
    }
  }

  @Test
  fun hereFindsTheFirstPrecisePositionAndStopsTheGps() =
      runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.locateHere()
        assertEquals(HereState.Locating, viewModel.content.here)
        // Not precise enough to walk someone to, nor a position from before
        location.updates.value =
            LocationUpdate.Position(
                LAUSANNE_FLON.copy(accuracyMeters = APPROXIMATE_ACCURACY_METERS)
            )
        location.updates.value = LocationUpdate.Position(preciseHere.copy(isLastKnown = true))
        assertEquals(HereState.Locating, viewModel.content.here)

        location.updates.value = LocationUpdate.Position(preciseHere)
        assertEquals(
            HereState.Found(GeoLocation(lat = preciseHere.lat, lng = preciseHere.lng)),
            viewModel.content.here,
        )
        assertFalse(location.isRunning)
      }

  @Test
  fun locateHere_withoutPermission_saysNoPermission() =
      runTest(dispatcher) {
        location.permission = false
        val viewModel = createViewModel()
        viewModel.locateHere()
        assertEquals(HereState.NoPermission, viewModel.content.here)
        assertFalse(location.isRunning)
      }

  @Test
  fun locateHere_whenLocationIsOff_saysSo() =
      runTest(dispatcher) {
        location.updates.value = LocationUpdate.LocationOff
        val viewModel = createViewModel()
        viewModel.locateHere()
        assertEquals(HereState.LocationOff, viewModel.content.here)
      }

  @Test
  fun locateHere_securityException_saysNoPermission() =
      runTest(dispatcher) {
        location.failure.value = SecurityException()
        val viewModel = createViewModel()
        viewModel.locateHere()
        assertEquals(HereState.NoPermission, viewModel.content.here)
      }

  @Test
  fun locateHere_withoutALocationService_saysNotFound() =
      runTest(dispatcher) {
        location.failure.value = IllegalStateException("no Play services")
        val viewModel = createViewModel()
        viewModel.locateHere()
        assertEquals(HereState.NotFound, viewModel.content.here)
      }

  @Test
  fun locateHere_timesOutWithoutAPreciseFix() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.locateHere()
        advanceTimeBy(HERE_TIMEOUT_MILLIS + 1)
        assertEquals(HereState.NotFound, viewModel.content.here)
        assertFalse(location.isRunning)
      }

  @Test
  fun locateHere_closeFormStopsTheGpsAndIgnoresALateResult() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.locateHere()
        viewModel.closeForm()
        assertEquals(HereState.Idle, viewModel.content.here)
        assertFalse(location.isRunning)
        advanceTimeBy(HERE_TIMEOUT_MILLIS + 1)
        assertEquals(HereState.Idle, viewModel.content.here)
      }

  @Test
  fun clearHere_dropsAFoundResultAndStopsLocating() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        location.updates.value = LocationUpdate.Searching

        viewModel.locateHere()
        assertEquals(HereState.Locating, viewModel.content.here)
        viewModel.clearHere()
        assertEquals(HereState.Idle, viewModel.content.here)
        assertFalse(location.isRunning)

        viewModel.locateHere()
        location.updates.value = LocationUpdate.Position(preciseHere)
        assertTrue(viewModel.content.here is HereState.Found)
        viewModel.clearHere()
        assertEquals(HereState.Idle, viewModel.content.here)
        location.updates.value =
            LocationUpdate.Position(preciseHere.copy(accuracyMeters = GPS_ACCURACY_METERS + 1f))
        assertEquals(HereState.Idle, viewModel.content.here)
      }

  @Test
  fun selectedLocationToSave_prefersPickedSuggestionThenHereThenNull() {
    val picked = GeoLocation(lat = 1.0, lng = 2.0, placeName = "Picked")
    val here = GeoLocation(lat = 3.0, lng = 4.0, placeName = "Here")

    assertEquals(picked, selectedLocationToSave(picked, HereState.Found(here)))
    assertEquals(here, selectedLocationToSave(null, HereState.Found(here)))
    assertNull(selectedLocationToSave())
    assertNull(selectedLocationToSave(null, HereState.Idle))
    assertNull(selectedLocationToSave(null, HereState.Locating))
    assertNull(selectedLocationToSave(null, HereState.NotFound))
  }

  @Test
  fun addName_isRestoredFromSavedState() =
      runTest(dispatcher) {
        val savedState = SavedStateHandle(mapOf("savedPlacesAddName" to "Pharmacy"))
        val viewModel =
            SavedPlacesViewModel(
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
                connectivityMonitor = connectivity,
                placeSearchDebounce = Duration.ZERO,
                savedState = savedState,
            )

        assertEquals("Pharmacy", viewModel.content.addName)
      }

  @Test
  fun addName_isPersistedAndClearedInSavedState() =
      runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val viewModel =
            SavedPlacesViewModel(
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
                connectivityMonitor = connectivity,
                placeSearchDebounce = Duration.ZERO,
                savedState = savedState,
            )

        viewModel.setAddName("Home")
        assertEquals("Home", savedState.get<String>("savedPlacesAddName"))

        viewModel.closeForm()
        assertEquals("", savedState.get<String>("savedPlacesAddName"))
      }

  @Test
  fun placeName_blankOrSpacesCannotBeSaved_digitsAndLimitAreAccepted() =
      runTest(dispatcher) {
        val viewModel = createViewModel()
        val limit = "a".repeat(InputValidation.SHORT_TEXT_MAX_LENGTH)

        viewModel.setAddName("")
        assertEquals(UiText.Resource(R.string.inputErrorBlank), viewModel.content.addNameError)
        assertFalse(viewModel.content.canSaveAdd(GENEVA))

        viewModel.setAddName("   ")
        assertEquals(UiText.Resource(R.string.inputErrorBlank), viewModel.content.addNameError)
        assertFalse(viewModel.content.canSaveAdd(GENEVA))

        viewModel.setAddName("Fam\u200Bily")
        assertEquals("Family", viewModel.content.addName)

        viewModel.setAddName("Migros 2")
        assertNull(viewModel.content.addNameError)
        assertTrue(viewModel.content.canSaveAdd(GENEVA))

        viewModel.setAddName(limit)
        assertEquals(limit, viewModel.content.addName)
        assertNull(viewModel.content.addNameError)

        viewModel.setAddName(limit + "x")
        assertEquals(limit, viewModel.content.addName)
        assertNull(viewModel.content.addNameError)

        viewModel.setRenameName("")
        assertEquals(UiText.Resource(R.string.inputErrorBlank), viewModel.content.renameNameError)
        assertFalse(viewModel.content.canSaveRename(home.name))

        viewModel.setRenameName("   ")
        assertFalse(viewModel.content.canSaveRename(home.name))

        viewModel.setRenameName("Migros 2")
        assertNull(viewModel.content.renameNameError)
        assertTrue(viewModel.content.canSaveRename(home.name))

        viewModel.beginRename(home)
        assertEquals(home.name, viewModel.content.renameName)
        assertFalse(viewModel.content.canSaveRename(home.name))

        viewModel.setRenameName(limit + "!")
        assertEquals(limit, viewModel.content.renameName)
        assertTrue(viewModel.content.canSaveRename(home.name))

        // Default originalName is "": any valid rename differs from it.
        assertTrue(viewModel.content.canSaveRename())
        viewModel.clearRenameName()
        assertFalse(viewModel.content.canSaveRename())
      }

  @Test
  fun saveAddAndRename_useTheCleanedNameAndRefuseAnUnchangedRename() =
      runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.setAddName("  Migros 2  ")
        viewModel.saveAddPlace(GENEVA)
        assertTrue(viewModel.content.places.any { it.name == "Migros 2" })

        viewModel.beginRename(home)
        viewModel.saveRenamePlace(home)
        runCurrent()
        // An unchanged rename must not reach the repository.
        coVerify(exactly = 0) { circles.updatePlace(any(), any()) }
        assertEquals("Home", viewModel.content.places.first { it.id == home.id }.name)

        viewModel.setRenameName("  My home  ")
        viewModel.saveRenamePlace(home)
        assertEquals("My home", viewModel.content.places.first { it.id == home.id }.name)

        viewModel.setAddName(" ")
        val before = viewModel.content.places.map { it.name }
        viewModel.saveAddPlace(GENEVA)
        assertEquals(before, viewModel.content.places.map { it.name })

        viewModel.setRenameName(" ")
        viewModel.saveRenamePlace(home)
        assertEquals("My home", viewModel.content.places.first { it.id == home.id }.name)
      }

  @Test
  fun previewState_setAddAndRenameNamesUpdateContentAndIgnoreNonContent() =
      runTest(dispatcher) {
        val viewModel =
            SavedPlacesViewModel(
                initialState = SavedPlacesUIState.Content(places = listOf(home)),
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
            )

        viewModel.setAddName("Fam\u200Bily")
        assertEquals("Family", viewModel.content.addName)
        assertNull(viewModel.content.addNameError)
        assertTrue(viewModel.content.canSaveAdd(GENEVA))

        viewModel.beginRename(home)
        assertEquals(home.name, viewModel.content.renameName)
        assertFalse(viewModel.content.canSaveRename(home.name))
        viewModel.setRenameName("My home")
        assertTrue(viewModel.content.canSaveRename(home.name))
        // Reads the preview rename field through formRenameName(); preview has no live list write.
        viewModel.saveRenamePlace(home)
        assertEquals("Home", viewModel.content.places.first { it.id == home.id }.name)

        viewModel.setAddName("Preview shop")
        viewModel.saveAddPlace(GENEVA)
        assertEquals(listOf(home), viewModel.content.places)

        viewModel.clearRenameName()
        assertEquals("", viewModel.content.renameName)
        assertEquals(UiText.Resource(R.string.inputErrorBlank), viewModel.content.renameNameError)

        val blocked =
            SavedPlacesViewModel(
                initialState = SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad),
                placesRepository = circles,
                profileRepository = profiles,
                activeCircleRepository = activeCircle,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
            )
        blocked.setAddName("Pharmacy")
        blocked.setRenameName("Pharmacy")
        assertTrue(blocked.uiState.value is SavedPlacesUIState.BlockingError)
      }
}
