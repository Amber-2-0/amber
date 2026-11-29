// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleError
import com.github.se.amber.data.circle.PlaceWriteFailure
import com.github.se.amber.data.circle.SavedPlacesRepository
import com.github.se.amber.data.location.LocationUpdate
import com.github.se.amber.data.location.LocationUpdatesRepository
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Extra coverage tests for [SavedPlacesScreen] wrapper and preview composables. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SavedPlacesScreenCoverageTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun profile() =
      UserProfile(
          uid = "u1",
          role = Role.CAREGIVER,
          person = Person(firstName = "Caregiver"),
          circleIds = listOf("c1"),
      )

  /** In-memory places repository, enough to drive [SavedPlacesViewModel] in UI tests. */
  private class FakePlacesRepository(
      initialPlaces: List<Place> = emptyList(),
      private val failWrites: Boolean = false,
  ) : SavedPlacesRepository {
    val places = MutableStateFlow(mapOf("c1" to initialPlaces))

    override fun observePlaces(circleId: String): Flow<List<Place>> = places.let { flow ->
      flowOf(flow.value[circleId].orEmpty())
    }

    override suspend fun addPlace(circleId: String, place: Place): Result<Place> =
        Result.failure(CareCircleError.PermissionDenied)

    override suspend fun updatePlace(circleId: String, place: Place): Result<Place> =
        if (failWrites) Result.failure(CareCircleError.PermissionDenied) else Result.success(place)

    override suspend fun deletePlace(circleId: String, placeId: String): Result<Unit> =
        if (failWrites) Result.failure(CareCircleError.PermissionDenied) else Result.success(Unit)

    override val writeFailures: Flow<PlaceWriteFailure> = emptyFlow()
  }

  @Test
  fun screenWrapperShowsTitleBackAndClearsWriteErrorToast() =
      runTest(UnconfinedTestDispatcher()) {
        val failingRepo =
            FakePlacesRepository(
                initialPlaces = listOf(Place(id = "home", name = "Home", location = GeoLocation())),
                failWrites = true,
            )

        val profiles = mockk<ProfileRepository>()
        coEvery { profiles.getCurrentProfile() } returns Result.success(profile())
        coEvery { profiles.getProfile(any()) } returns Result.success(profile())

        val active = mockk<ActiveCircleRepository>()
        every { active.activeCircleId(any(), any()) } returns flowOf("c1")
        coEvery { active.setActiveCircle(any(), any()) } returns Unit
        coEvery { active.clear(any()) } returns Unit

        val search = mockk<PlaceSearchRepository>()
        coEvery { search.search(any()) } returns Result.success(emptyList())

        val location = mockk<LocationUpdatesRepository>()
        every { location.hasPermission() } returns false
        every { location.isLocationEnabled() } returns false
        every { location.observeLocation() } returns flowOf(LocationUpdate.LocationOff)

        val viewModel =
            SavedPlacesViewModel(
                placesRepository = failingRepo,
                profileRepository = profiles,
                activeCircleRepository = active,
                placeSearchRepository = search,
                locationUpdatesRepository = location,
            )

        composeTestRule.setContent {
          AmberAppTheme(dynamicColor = false) {
            SavedPlacesScreen(viewModel = viewModel, onBackClick = {})
          }
        }

        composeTestRule.onNodeWithTag(SavedPlacesTestTags.TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

        // Trigger a write failure so errorMsgRes path in the wrapper runs and gets cleared.
        viewModel.renamePlace(
            Place(id = "home", name = "Home", location = GeoLocation()),
            "My home",
        )
        composeTestRule.waitForIdle()
        val content = viewModel.uiState.value as SavedPlacesUIState.Content
        assertNull(content.errorMsgRes)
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
