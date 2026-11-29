// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.directions.TestRoutes.END
import com.github.se.amber.model.directions.TestRoutes.START
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The parts of the guidance screen, each shown alone with a given state. */
@RunWith(RobolectricTestRunner::class)
class GuidanceUtilsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val pharmacy =
      GuidanceDestination("pharmacy", "Pharmacy", END, GuidanceDestinationKind.SAVED_PLACE)
  private val found =
      GuidanceDestination(
          "0",
          "Bourg",
          START,
          GuidanceDestinationKind.SEARCH,
          address = "Rue de Bourg, Lausanne",
      )

  private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

  @Test
  fun choosing_listsThePlaces_andEachSearchState_withItsOwnCallback() {
    val chosen = mutableListOf<GuidanceDestination>()
    var searches = 0
    var typed = ""
    var state by mutableStateOf(GuidanceUIState())
    composeTestRule.setContent {
      AmberAppTheme {
        GuidanceChoosing(
            state = state,
            onQueryChange = { typed = it },
            onSearch = { searches++ },
            onChoose = { chosen += it },
        )
      }
    }
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertIsDisplayed()

    // Typing passes the text on, and the keyboard's search key searches now
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_FIELD).performTextInput(found.name)
    assertEquals(found.name, typed)
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_FIELD).performImeAction()
    assertEquals(1, searches)

    // One place of each kind, each saying what kind it is under its name
    val kinds =
        mapOf(
            GuidanceDestinationKind.APPOINTMENT to R.string.guidanceKindAppointment,
            GuidanceDestinationKind.SAVED_PLACE to R.string.guidanceKindSavedPlace,
            GuidanceDestinationKind.MEMORY to R.string.guidanceKindMemory,
            GuidanceDestinationKind.SEARCH to R.string.guidanceKindSearch,
        )
    assertEquals("every kind is listed", GuidanceDestinationKind.entries.toSet(), kinds.keys)
    val places =
        kinds.keys.map {
          if (it == pharmacy.kind) pharmacy else pharmacy.copy(id = it.name, kind = it)
        }
    state = state.copy(destinations = places, isSearching = true)
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCHING).assertIsDisplayed()
    kinds.values.forEach { composeTestRule.onNodeWithText(string(it)).assertIsDisplayed() }
    composeTestRule.onNodeWithTag(GuidanceTestTags.destination(pharmacy)).performClick()

    state = state.copy(isSearching = false, searchErrorRes = R.string.guidanceSearchError)
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.SEARCH_ERROR)
        .assertTextEquals(string(R.string.guidanceSearchError))
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_RETRY).performClick()
    assertEquals(2, searches)

    state = state.copy(searchErrorRes = null, noSearchResults = true)
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_SEARCH_RESULTS).assertIsDisplayed()

    // A result shows its address, or its name without one
    val unnamed = found.copy(id = "1", address = null)
    state = state.copy(noSearchResults = false, searchResults = listOf(found, unnamed))
    composeTestRule.onNodeWithText(found.name).assertIsDisplayed()
    composeTestRule.onNodeWithText(checkNotNull(found.address)).performClick()
    assertEquals(listOf(pharmacy, found), chosen)
  }

  @Test
  fun choosing_givenNothing_saysThereAreNoPlaces_andThePreviewListsThePlacesAndAResult() {
    var isPreview by mutableStateOf(false)
    composeTestRule.setContent {
      if (isPreview) GuidanceUtilsPreview() else AmberAppTheme { GuidanceChoosing() }
    }
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCHING).assertDoesNotExist()

    isPreview = true
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertDoesNotExist()
    composeTestRule.onNodeWithText(string(R.string.guidanceKindMemory)).assertExists()
    composeTestRule.onNodeWithText(string(R.string.guidanceKindSearch)).assertDoesNotExist()
  }
}
