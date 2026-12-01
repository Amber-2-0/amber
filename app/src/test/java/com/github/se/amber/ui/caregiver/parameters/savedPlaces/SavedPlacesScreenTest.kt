// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

/** Compose tests for the read-only [SavedPlacesScreen] states. */
@RunWith(RobolectricTestRunner::class)
class SavedPlacesScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  private val samplePlaces =
      listOf(
          Place(
              id = "home",
              name = "Home",
              location = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Avenue de la Gare 1"),
          ),
          Place(
              id = "doctor",
              name = "Dr. Martin",
              location = GeoLocation(lat = 46.53, lng = 6.64, placeName = "Rue du Midi 12"),
          ),
      )

  private fun setScreen(
      state: SavedPlacesUIState,
      onBackClick: () -> Unit = {},
      viewModel: SavedPlacesViewModel = SavedPlacesViewModel(initialState = state),
  ) {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        SavedPlacesScreen(
            viewModel = viewModel,
            onBackClick = onBackClick,
        )
      }
    }
  }

  @Test
  fun loadingStateIsDisplayed() {
    setScreen(SavedPlacesUIState.Loading)
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LOADING).assertIsDisplayed()
  }

  @Test
  fun blockingErrorShowsMessageAndRetry() {
    setScreen(SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad))
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ERROR)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.savedPlacesErrorLoad))
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).assertIsDisplayed()
  }

  @Test
  fun emptyContentShowsEmptyMessage() {
    setScreen(SavedPlacesUIState.Content(places = emptyList()))
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.EMPTY).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.savedPlacesEmpty)).assertIsDisplayed()
  }

  @Test
  fun contentShowsPlaceNamesAndAddresses() {
    val noAddress = Place(id = "no-address", name = "No address")
    // Its address only repeats its name, so it isn't shown a second time.
    val sameAsName =
        Place(id = "station", name = "Gare", location = GeoLocation(placeName = "Gare"))
    setScreen(SavedPlacesUIState.Content(places = samplePlaces + noAddress + sameAsName))

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LIST).assertIsDisplayed()
    samplePlaces.forEach { place ->
      composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow(place.id)).assertIsDisplayed()
      composeTestRule.onNodeWithText(place.name).assertIsDisplayed()
      composeTestRule.onNodeWithText(checkNotNull(place.location.placeName)).assertIsDisplayed()
    }
    composeTestRule.onNodeWithText(noAddress.name).assertIsDisplayed()
    composeTestRule.onAllNodesWithText(sameAsName.name).assertCountEquals(1)
  }

  @Test
  fun feedLostShowsBannerAndKeepsPlaces() {
    setScreen(SavedPlacesUIState.Content(places = samplePlaces, feedLost = true))
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.FEED_LOST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("home")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).assertIsDisplayed()
  }

  @Test
  fun bothRetryButtonsCallRetry() {
    val viewModel = mockk<SavedPlacesViewModel>(relaxed = true)
    val state =
        MutableStateFlow<SavedPlacesUIState>(
            SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad)
        )
    every { viewModel.uiState } returns state
    setScreen(state.value, viewModel = viewModel)

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).performClick()
    composeTestRule.runOnIdle {
      state.value = SavedPlacesUIState.Content(places = samplePlaces, feedLost = true)
    }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).performClick()

    verify(exactly = 2) { viewModel.retry() }
  }

  @Test
  fun screenShowsTitleAndBackCallsCallback() {
    var backs = 0
    setScreen(
        state = SavedPlacesUIState.Content(places = emptyList()),
        onBackClick = { backs++ },
    )

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backs)
  }

  /** Covers the composable default for [SavedPlacesScreen.onBackClick] (Sonar new-code line). */
  @Test
  fun screenUsesDefaultOnBackClickWithoutCrashing() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        SavedPlacesScreen(
            viewModel = SavedPlacesViewModel(initialState = SavedPlacesUIState.Loading),
        )
      }
    }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
  }

  @Test
  fun contentErrorToastIsCleared() {
    val initial =
        SavedPlacesUIState.Content(
            places = samplePlaces,
            errorMsgRes = R.string.savedPlacesErrorSave,
        )
    val viewModel = SavedPlacesViewModel(initialState = initial)
    setScreen(state = initial, viewModel = viewModel)

    composeTestRule.waitForIdle()
    assertEquals(string(R.string.savedPlacesErrorSave), ShadowToast.getTextOfLatestToast())
    assertNull((viewModel.uiState.value as SavedPlacesUIState.Content).errorMsgRes)
  }
}
