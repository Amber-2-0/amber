// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.Manifest
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleError
import com.github.se.amber.data.circle.PlaceWriteFailure
import com.github.se.amber.data.circle.SavedPlacesRepository
import com.github.se.amber.data.location.FakeLocationUpdatesRepository
import com.github.se.amber.data.location.LocationUpdate
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.TestPositions.GPS_ACCURACY_METERS
import com.github.se.amber.model.location.TestPositions.LAUSANNE_FLON
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.MIN_PLACE_QUERY_LENGTH
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Extra coverage tests for [SavedPlacesScreen] wrapper, dialogs wiring and previews. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SavedPlacesScreenCoverageTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val dispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun profile() =
      UserProfile(
          uid = "u1",
          role = Role.CAREGIVER,
          person = Person(firstName = "Caregiver"),
          circleIds = listOf("c1"),
      )

  private val lausanne =
      GeoLocation(lat = 46.5197, lng = 6.6323, placeName = "Rue du Midi 12, Lausanne")

  /** In-memory places repository that mirrors list updates for UI tests. */
  private class FakePlacesRepository(
      initialPlaces: List<Place> = emptyList(),
      private val failWrites: Boolean = false,
  ) : SavedPlacesRepository {
    val places = MutableStateFlow(mapOf("c1" to initialPlaces))
    val feedFailure = MutableStateFlow<Throwable?>(null)
    private var lastId = 0
    override val writeFailures: Flow<PlaceWriteFailure> = MutableSharedFlow()

    override fun observePlaces(circleId: String): Flow<List<Place>> = flow {
      feedFailure.value?.let { throw it }
      emitAll(
          merge(
              places.map { it[circleId].orEmpty() },
              feedFailure.filterNotNull().map<Throwable, List<Place>> { throw it },
          )
      )
    }

    override suspend fun addPlace(circleId: String, place: Place): Result<Place> {
      if (failWrites) return Result.failure(CareCircleError.PermissionDenied)
      val saved = place.copy(id = "id${++lastId}")
      places.value =
          places.value +
              (circleId to places.value[circleId].orEmpty().filterNot { it.id == saved.id } + saved)
      return Result.success(saved)
    }

    override suspend fun updatePlace(circleId: String, place: Place): Result<Place> {
      if (failWrites) return Result.failure(CareCircleError.PermissionDenied)
      places.value =
          places.value +
              (circleId to places.value[circleId].orEmpty().filterNot { it.id == place.id } + place)
      return Result.success(place)
    }

    override suspend fun deletePlace(circleId: String, placeId: String): Result<Unit> {
      if (failWrites) return Result.failure(CareCircleError.PermissionDenied)
      places.value =
          places.value +
              (circleId to places.value[circleId].orEmpty().filterNot { it.id == placeId })
      return Result.success(Unit)
    }
  }

  private fun createViewModel(
      places: FakePlacesRepository = FakePlacesRepository(),
      searchResults: List<GeoLocation> = emptyList(),
      location: FakeLocationUpdatesRepository = FakeLocationUpdatesRepository(permission = true),
  ): SavedPlacesViewModel {
    val profiles = mockk<ProfileRepository>()
    coEvery { profiles.getCurrentProfile() } returns Result.success(profile())
    coEvery { profiles.getProfile(any()) } returns Result.success(profile())

    val active = mockk<ActiveCircleRepository>()
    every { active.activeCircleId(any(), any()) } returns flowOf("c1")
    coEvery { active.setActiveCircle(any(), any()) } returns Unit
    coEvery { active.clear(any()) } returns Unit

    val search = mockk<PlaceSearchRepository>()
    coEvery { search.search(any()) } coAnswers
        {
          val query = args[0] as String
          if (query.isBlank()) Result.success(emptyList())
          else Result.success(searchResults.ifEmpty { listOf(lausanne) })
        }

    return SavedPlacesViewModel(
        placesRepository = places,
        profileRepository = profiles,
        activeCircleRepository = active,
        placeSearchRepository = search,
        locationUpdatesRepository = location,
        placeSearchDebounce = Duration.ZERO,
    )
  }

  private fun waitUntilContent(viewModel: SavedPlacesViewModel) {
    composeTestRule.waitUntil(timeoutMillis = 5_000) {
      viewModel.uiState.value is SavedPlacesUIState.Content
    }
  }

  private fun field(sectionTag: String) =
      composeTestRule.onNode(
          hasTestTag(DisplayTextFieldTestTags.TEXT) and hasAnyAncestor(hasTestTag(sectionTag)),
          useUnmergedTree = true,
      )

  private fun showScreen(
      viewModel: SavedPlacesViewModel,
      permissionRegistry: FakePermissionRegistryOwner? = null,
  ) {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        if (permissionRegistry == null) {
          SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
        } else {
          CompositionLocalProvider(LocalActivityResultRegistryOwner provides permissionRegistry) {
            SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
          }
        }
      }
    }
  }

  /** Answers every permission request with [result] and counts launches. */
  private class FakePermissionRegistryOwner(private val result: Map<String, Boolean>) :
      ActivityResultRegistryOwner {
    val requestCount = AtomicInteger(0)

    override val activityResultRegistry =
        object : ActivityResultRegistry() {
          override fun <I, O> onLaunch(
              requestCode: Int,
              contract: ActivityResultContract<I, O>,
              input: I,
              options: ActivityOptionsCompat?,
          ) {
            requestCount.incrementAndGet()
            @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, result as O)
          }
        }
  }

  private val grantedPermissions =
      mapOf(
          Manifest.permission.ACCESS_FINE_LOCATION to true,
          Manifest.permission.ACCESS_COARSE_LOCATION to true,
      )

  private val deniedPermissions =
      mapOf(
          Manifest.permission.ACCESS_FINE_LOCATION to false,
          Manifest.permission.ACCESS_COARSE_LOCATION to false,
      )

  @Test
  fun screenWrapperShowsTitleBackAndClearsWriteErrorToast() =
      runTest(dispatcher) {
        val failingRepo =
            FakePlacesRepository(
                initialPlaces = listOf(Place(id = "home", name = "Home", location = GeoLocation())),
                failWrites = true,
            )
        val viewModel = createViewModel(places = failingRepo)

        composeTestRule.setContent {
          AmberAppTheme(dynamicColor = false) {
            SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
          }
        }

        waitUntilContent(viewModel)
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

        viewModel.renamePlace(
            Place(id = "home", name = "Home", location = GeoLocation()),
            "My home",
        )
        composeTestRule.waitForIdle()
        val content = viewModel.uiState.value as SavedPlacesUIState.Content
        assertNull(content.errorMsgRes)
      }

  @Test
  fun screenAddRenameDeleteDialogs_wireThroughViewModel() =
      runTest(dispatcher) {
        val repo =
            FakePlacesRepository(
                initialPlaces =
                    listOf(
                        Place(
                            id = "home",
                            name = "Home",
                            location = GeoLocation(placeName = "Avenue 1"),
                        ),
                    ),
            )
        val location = FakeLocationUpdatesRepository(permission = true)
        location.updates.value =
            LocationUpdate.Position(LAUSANNE_FLON.copy(accuracyMeters = GPS_ACCURACY_METERS))
        val viewModel = createViewModel(places = repo, location = location)

        composeTestRule.setContent {
          AmberAppTheme(dynamicColor = false) {
            SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
          }
        }
        waitUntilContent(viewModel)

        // Add: open, search, pick suggestion, save.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_DIALOG).assertIsDisplayed()
        composeTestRule.waitForIdle()
        field(SavedPlacesTestTags.ADD_NAME).performTextInput("Pharmacy")
        field(SavedPlacesTestTags.ADD_ADDRESS).performTextInput("Rue du Midi")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.searchResults?.isNotEmpty() ==
              true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.suggestion(0)).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertTrue(repo.places.value["c1"].orEmpty().any { it.name == "Pharmacy" })

        // Add again then dismiss without saving (covers closeAddDialog).
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_DIALOG).assertIsDisplayed()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_CLOSE).performClick()
        composeTestRule.waitForIdle()

        // Add via I'm here now.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.waitForIdle()
        field(SavedPlacesTestTags.ADD_NAME).performTextInput("Here")
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.Found
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertTrue(repo.places.value["c1"].orEmpty().any { it.name == "Here" })

        // Rename.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("home")).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_DIALOG).assertIsDisplayed()
        composeTestRule.waitForIdle()
        field(SavedPlacesTestTags.RENAME_NAME).performTextClearance()
        field(SavedPlacesTestTags.RENAME_NAME).performTextInput("My home")
        composeTestRule
            .onNodeWithTag(SavedPlacesTestTags.RENAME_SAVE)
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("My home", repo.places.value["c1"].orEmpty().first { it.id == "home" }.name)

        // Delete.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.deleteButton("home")).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.DELETE_DIALOG).assertIsDisplayed()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.DELETE_CONFIRM).performClick()
        composeTestRule.waitForIdle()
        assertTrue(repo.places.value["c1"].orEmpty().none { it.id == "home" })
      }

  @Test
  fun addDialog_shorteningQueryBelowMin_clearsSuggestions() =
      runTest(dispatcher) {
        val viewModel = createViewModel(searchResults = listOf(lausanne))
        showScreen(viewModel)
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        field(SavedPlacesTestTags.ADD_ADDRESS).performTextInput("Lausanne")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.searchResults?.isNotEmpty() ==
              true
        }

        field(SavedPlacesTestTags.ADD_ADDRESS).performTextClearance()
        field(SavedPlacesTestTags.ADD_ADDRESS).performTextInput("La")
        composeTestRule.waitForIdle()

        val content = viewModel.uiState.value as SavedPlacesUIState.Content
        assertTrue(content.searchResults.isEmpty())
        assertFalse(content.isSearching)
        assertTrue("La".length < MIN_PLACE_QUERY_LENGTH)
      }

  @Test
  fun addDialog_suggestionWithNullPlaceName_stillSavesPickedCoordinates() =
      runTest(dispatcher) {
        val unnamed = GeoLocation(lat = 46.51, lng = 6.62, placeName = null)
        val repo = FakePlacesRepository()
        val viewModel = createViewModel(places = repo, searchResults = listOf(unnamed))
        showScreen(viewModel)
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        field(SavedPlacesTestTags.ADD_NAME).performTextInput("Unnamed pin")
        field(SavedPlacesTestTags.ADD_ADDRESS).performTextInput("somewhere")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.searchResults?.isNotEmpty() ==
              true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.suggestion(0)).performClick()
        // placeName.orEmpty() leaves the address field blank after the pick.
        field(SavedPlacesTestTags.ADD_ADDRESS).assertTextEquals("")
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        val saved = repo.places.value["c1"].orEmpty().single { it.name == "Unnamed pin" }
        assertEquals(unnamed.lat, saved.location.lat)
        assertEquals(unnamed.lng, saved.location.lng)
        assertNull(saved.location.placeName)
      }

  @Test
  fun openDialogs_disableSaveWhenFeedLostWhileOpen() =
      runTest(dispatcher) {
        val home = Place(id = "home", name = "Home", location = GeoLocation())
        val repo = FakePlacesRepository(initialPlaces = listOf(home))
        val location = FakeLocationUpdatesRepository(permission = true)
        location.updates.value =
            LocationUpdate.Position(LAUSANNE_FLON.copy(accuracyMeters = GPS_ACCURACY_METERS))
        val viewModel = createViewModel(places = repo, location = location)
        showScreen(viewModel)
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        field(SavedPlacesTestTags.ADD_NAME).performTextInput("Cafe")
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.Found
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled()

        repo.feedFailure.value = CareCircleError.Network
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.feedLost == true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsNotEnabled()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_CLOSE).performClick()

        // Rename dialog already open before feedLost would also refuse Save.
        repo.feedFailure.value = null
        viewModel.retry()
        waitUntilContent(viewModel)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.feedLost == false
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("home")).performClick()
        field(SavedPlacesTestTags.RENAME_NAME).performTextClearance()
        field(SavedPlacesTestTags.RENAME_NAME).performTextInput("My home")
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_SAVE).assertIsEnabled()
        repo.feedFailure.value = CareCircleError.Network
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.feedLost == true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_SAVE).assertIsNotEnabled()
      }

  @Test
  fun feedLost_blocksAddRenameAndDeleteDialogs() =
      runTest(dispatcher) {
        val home = Place(id = "home", name = "Home", location = GeoLocation())
        val viewModel =
            SavedPlacesViewModel(
                initialState =
                    SavedPlacesUIState.Content(places = listOf(home), feedLost = true),
            )
        showScreen(viewModel)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).assertIsNotEnabled()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("home")).assertIsNotEnabled()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.deleteButton("home")).assertIsNotEnabled()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_DIALOG).assertDoesNotExist()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_DIALOG).assertDoesNotExist()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.DELETE_DIALOG).assertDoesNotExist()
      }

  @Test
  fun addDialog_keepsOneSelectedLocationWhenSwitchingModes() =
      runTest(dispatcher) {
        val repo = FakePlacesRepository()
        val location = FakeLocationUpdatesRepository(permission = true)
        location.updates.value =
            LocationUpdate.Position(LAUSANNE_FLON.copy(accuracyMeters = GPS_ACCURACY_METERS))
        val viewModel =
            createViewModel(
                places = repo,
                searchResults = listOf(lausanne),
                location = location,
            )

        composeTestRule.setContent {
          AmberAppTheme(dynamicColor = false) {
            SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
          }
        }
        waitUntilContent(viewModel)

        // Here first, then a suggestion: Save must store the suggestion coordinates.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        field(SavedPlacesTestTags.ADD_NAME).performTextInput("From search")
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.Found
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled()
        field(SavedPlacesTestTags.ADD_ADDRESS).performTextInput("Rue du Midi")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          val content = viewModel.uiState.value as? SavedPlacesUIState.Content
          content?.here is HereState.Idle
        }
        // Typing clears the GPS pick; Save stays off until a suggestion is chosen.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsNotEnabled()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.searchResults?.isNotEmpty() ==
              true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.suggestion(0)).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.searchResults?.isEmpty() == true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        val fromSearch = repo.places.value["c1"].orEmpty().single { it.name == "From search" }
        assertEquals(lausanne.lat, fromSearch.location.lat)
        assertEquals(lausanne.lng, fromSearch.location.lng)

        // Suggestion first, then I'm here: Save must store the GPS coordinates.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        field(SavedPlacesTestTags.ADD_NAME).performTextInput("From here")
        field(SavedPlacesTestTags.ADD_ADDRESS).performTextInput("Rue du Midi")
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.searchResults?.isNotEmpty() ==
              true
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.suggestion(0)).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.Found
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        val fromHere = repo.places.value["c1"].orEmpty().single { it.name == "From here" }
        assertEquals(LAUSANNE_FLON.lat, fromHere.location.lat)
        assertEquals(LAUSANNE_FLON.lng, fromHere.location.lng)
      }

  @Test
  fun screenAddDialog_permissionGranted_retriesLocateHere() =
      runTest(dispatcher) {
        val location = FakeLocationUpdatesRepository(permission = false)
        val viewModel = createViewModel(location = location)
        val registry = FakePermissionRegistryOwner(grantedPermissions)
        showScreen(viewModel, permissionRegistry = registry)
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.NoPermission
        }

        // Allow the retry after the system grant, then deliver the launcher result.
        location.permission = true
        location.updates.value =
            LocationUpdate.Position(LAUSANNE_FLON.copy(accuracyMeters = GPS_ACCURACY_METERS))
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        assertEquals(1, registry.requestCount.get())
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.Found
        }
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS).assertIsDisplayed()
      }

  @Test
  fun screenAddDialog_permissionDenied_keepsNoPermissionStatus() =
      runTest(dispatcher) {
        val location = FakeLocationUpdatesRepository(permission = false)
        val viewModel = createViewModel(location = location)
        val registry = FakePermissionRegistryOwner(deniedPermissions)
        showScreen(viewModel, permissionRegistry = registry)
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.NoPermission
        }

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        assertEquals(1, registry.requestCount.get())
        composeTestRule.waitForIdle()
        assertTrue(
            (viewModel.uiState.value as SavedPlacesUIState.Content).here is HereState.NoPermission
        )
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS).assertIsDisplayed()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsNotEnabled()
      }

  @Test
  fun screenAddDialog_emptyPermissionResult_doesNotRetryLocateHere() =
      runTest(dispatcher) {
        val location = FakeLocationUpdatesRepository(permission = false)
        val viewModel = createViewModel(location = location)
        val registry = FakePermissionRegistryOwner(emptyMap())
        showScreen(viewModel, permissionRegistry = registry)
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.NoPermission
        }

        location.permission = true
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        assertEquals(1, registry.requestCount.get())
        composeTestRule.waitForIdle()
        // Empty grant map must not call locateHere again.
        assertTrue(
            (viewModel.uiState.value as SavedPlacesUIState.Content).here is HereState.NoPermission
        )
      }

  @Test
  fun allSavedPlacesPreviewsRender() {
    var preview by mutableIntStateOf(0)
    composeTestRule.setContent {
      when (preview) {
        0 -> SavedPlacesContentPreview()
        1 -> SavedPlacesEmptyPreview()
        2 -> SavedPlacesLoadingPreview()
        3 -> SavedPlacesErrorPreview()
        else -> SavedPlacesFeedLostPreview()
      }
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.TITLE).assertIsDisplayed()
    composeTestRule.runOnIdle { preview = 1 }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.EMPTY).assertIsDisplayed()
    composeTestRule.runOnIdle { preview = 2 }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LOADING).assertIsDisplayed()
    composeTestRule.runOnIdle { preview = 3 }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ERROR).assertIsDisplayed()
    composeTestRule.runOnIdle { preview = 4 }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.FEED_LOST).assertIsDisplayed()
  }
}
