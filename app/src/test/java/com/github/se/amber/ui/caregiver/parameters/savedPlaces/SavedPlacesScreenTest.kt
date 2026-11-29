// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Compose tests for the read-only [SavedPlacesScreen] / [SavedPlacesBody] states. */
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

  @Test
  fun bodySwitchesAcrossAllStatesAndRetryWorks() {
    var retries = 0
    var state by mutableStateOf<SavedPlacesUIState>(SavedPlacesUIState.Loading)
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        SavedPlacesBody(uiState = state, onRetry = { retries++ })
      }
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LOADING).assertIsDisplayed()

    composeTestRule.runOnIdle {
      state = SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad)
    }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ERROR)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.savedPlacesErrorLoad))
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).performClick()

    composeTestRule.runOnIdle { state = SavedPlacesUIState.Content(places = emptyList()) }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.savedPlacesEmpty))

    val withBlankAddress = samplePlaces + Place(id = "no-address", name = "No address")
    composeTestRule.runOnIdle { state = SavedPlacesUIState.Content(places = withBlankAddress) }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LIST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("home")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("doctor")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("no-address")).assertIsDisplayed()

    composeTestRule.runOnIdle {
      state = SavedPlacesUIState.Content(places = samplePlaces, feedLost = true)
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.FEED_LOST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("home")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).performClick()
    assertEquals(2, retries)
  }

  @Test
  fun screenShowsTitleAndBackCallsCallback() {
    var backs = 0
    composeTestRule.setContent {
      SavedPlacesPreviewShell(
          uiState = SavedPlacesUIState.Content(places = emptyList()),
          onBackClick = { backs++ },
      )
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, backs)
  }
}
