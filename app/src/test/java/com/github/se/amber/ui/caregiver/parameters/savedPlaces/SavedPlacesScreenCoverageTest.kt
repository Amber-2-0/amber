// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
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
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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
    private var lastId = 0
    override val writeFailures: Flow<PlaceWriteFailure> = MutableSharedFlow()

    override fun observePlaces(circleId: String): Flow<List<Place>> = flow {
      emitAll(places.map { it[circleId].orEmpty() })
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
  fun screenAddDialog_requestsPermissionWhenLocateHasNoPermission() =
      runTest(dispatcher) {
        val location = FakeLocationUpdatesRepository(permission = false)
        val viewModel = createViewModel(location = location)

        composeTestRule.setContent {
          AmberAppTheme(dynamicColor = false) {
            SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
          }
        }
        waitUntilContent(viewModel)

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
          (viewModel.uiState.value as? SavedPlacesUIState.Content)?.here is HereState.NoPermission
        }
        // Second tap launches the permission request path in the screen.
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS).assertIsDisplayed()
        composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsNotEnabled()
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
