// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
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

/** Compose tests for [SavedPlacesScreen] body states and dialogs. */
@RunWith(RobolectricTestRunner::class)
class SavedPlacesScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private fun plural(id: Int, quantity: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>()
          .resources
          .getQuantityString(id, quantity, *args)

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

  private val lausanne =
      GeoLocation(lat = 46.5197, lng = 6.6323, placeName = "Rue du Midi 12, Lausanne")
  private val geneva = GeoLocation(lat = 46.2044, lng = 6.1432, placeName = "Geneva")

  private fun setBody(
      uiState: SavedPlacesUIState,
      onRetry: () -> Unit = {},
      onAdd: () -> Unit = {},
      onRename: (Place) -> Unit = {},
      onDelete: (Place) -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        SavedPlacesBody(
            uiState = uiState,
            onRetry = onRetry,
            onAddClick = onAdd,
            onRenameClick = onRename,
            onDeleteClick = onDelete,
        )
      }
    }
  }

  private fun ComposeContentTestRule.onNodeWithTextContaining(text: String) =
      onNode(hasText(text, substring = true), useUnmergedTree = true)

  @Test
  fun bodyStates_showExpectedComponentsAndCallbacks() {
    var state by mutableStateOf<SavedPlacesUIState>(SavedPlacesUIState.Loading)
    var retries = 0
    var addClicks = 0
    var renamedPlaceId: String? = null
    var deletedPlaceId: String? = null

    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        SavedPlacesBody(
            uiState = state,
            onRetry = { retries++ },
            onAddClick = { addClicks++ },
            onRenameClick = { renamedPlaceId = it.id },
            onDeleteClick = { deletedPlaceId = it.id },
        )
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
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.savedPlacesEmpty))

    val withBlankAndSameNameAddress =
        samplePlaces +
            Place(id = "no-address", name = "No address") +
            Place(
                id = "same-name",
                name = "Park",
                location = GeoLocation(lat = 46.5, lng = 6.6, placeName = "Park"),
            )
    composeTestRule.runOnIdle {
      state = SavedPlacesUIState.Content(places = withBlankAndSameNameAddress)
    }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.LIST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("home")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("doctor")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("no-address")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("same-name")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("home")).performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.deleteButton("doctor")).performClick()

    composeTestRule.runOnIdle {
      state = SavedPlacesUIState.Content(places = samplePlaces, feedLost = true)
    }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.FEED_LOST).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("home")).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.deleteButton("home")).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RETRY).performClick()

    assertEquals(2, retries)
    assertEquals(1, addClicks)
    assertEquals("home", renamedPlaceId)
    assertEquals("doctor", deletedPlaceId)
  }

  @Test
  fun bodyAddRenameDeleteCallbacks_fireWhenEnabled() {
    var addClicks = 0
    var renamed: Place? = null
    var deleted: Place? = null
    setBody(
        uiState = SavedPlacesUIState.Content(places = samplePlaces),
        onAdd = { addClicks++ },
        onRename = { renamed = it },
        onDelete = { deleted = it },
    )

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("doctor")).performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.deleteButton("home")).performClick()

    assertEquals(1, addClicks)
    assertEquals("doctor", renamed?.id)
    assertEquals("home", deleted?.id)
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

  @Test
  fun addDialog_showsHintStatusesSearchResultsAndCallbacks() {
    var name by mutableStateOf("Pharmacy")
    var query by mutableStateOf("")
    var here by mutableStateOf<HereState>(HereState.Idle)
    var suggestions by mutableStateOf(emptyList<GeoLocation>())
    var searching by mutableStateOf(false)
    var canSave by mutableStateOf(false)
    var locateClicks = 0
    var dismisses = 0
    var saves = 0
    var picked: GeoLocation? = null

    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        AddSavedPlaceDialog(
            name = name,
            query = query,
            suggestions = suggestions,
            isSearching = searching,
            hereState = here,
            canSave = canSave,
            onNameChange = { name = it },
            onQueryChange = { query = it },
            onSuggestionClick = { picked = it },
            onLocateHereClick = { locateClicks++ },
            onDismiss = { dismisses++ },
            onSave = { saves++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ADD_ADDRESS_HINT)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.savedPlacesAddressHint))
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_USE_HERE).performClick()

    composeTestRule.runOnIdle { here = HereState.Locating }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS)
        .assertTextEquals(string(R.string.savedPlacesHereLocating))

    composeTestRule.runOnIdle { here = HereState.Found(lausanne) }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS)
        .assertTextEquals(string(R.string.savedPlacesHereFound))

    composeTestRule.runOnIdle { here = HereState.NoPermission }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS)
        .assertTextEquals(string(R.string.savedPlacesHereNoPermission))

    composeTestRule.runOnIdle { here = HereState.LocationOff }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS)
        .assertTextEquals(string(R.string.savedPlacesHereLocationOff))

    composeTestRule.runOnIdle { here = HereState.NotFound }
    composeTestRule
        .onNodeWithTag(SavedPlacesTestTags.ADD_HERE_STATUS)
        .assertTextEquals(string(R.string.savedPlacesHereNotFound))

    composeTestRule.runOnIdle {
      here = HereState.Idle
      query = "ab"
    }
    composeTestRule
        .onNodeWithTextContaining(plural(R.plurals.savedPlacesSearchTooShort, 3, 3))
        .assertIsDisplayed()

    composeTestRule.runOnIdle {
      query = "Lausanne"
      searching = true
    }
    composeTestRule.onNodeWithTextContaining(string(R.string.locationSearching)).assertIsDisplayed()

    composeTestRule.runOnIdle {
      searching = false
      suggestions = emptyList()
    }
    composeTestRule
        .onNodeWithTextContaining(string(R.string.locationNoPlaceFound))
        .assertIsDisplayed()

    composeTestRule.runOnIdle { suggestions = listOf(lausanne, geneva) }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.suggestion(0)).performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.suggestion(1)).assertIsDisplayed()

    composeTestRule.runOnIdle { canSave = true }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_SAVE).assertIsEnabled().performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.ADD_CLOSE).performClick()

    assertEquals(1, locateClicks)
    assertEquals(lausanne, picked)
    assertEquals(1, saves)
    assertEquals(1, dismisses)
  }

  @Test
  fun renameDialog_savesAndDismisses() {
    var value by mutableStateOf("Home")
    var saves = 0
    var dismisses = 0

    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        RenameSavedPlaceDialog(
            value = value,
            canSave = value.trim().isNotBlank() && value.trim() != "Home",
            onValueChange = { value = it },
            onDismiss = { dismisses++ },
            onSave = { saves++ },
        )
      }
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_SAVE).assertIsNotEnabled()

    composeTestRule.runOnIdle { value = "My home" }
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_SAVE).assertIsEnabled().performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.RENAME_CLOSE).performClick()

    assertEquals(1, saves)
    assertEquals(1, dismisses)
  }

  @Test
  fun savedPlaceRow_defaultActionsStayEnabledAndTagged() {
    var renamed = 0
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        SavedPlaceRow(
            place =
                Place(
                    id = "park",
                    name = "Park",
                    location = GeoLocation(placeName = "Park"),
                ),
            onRenameClick = { renamed++ },
        )
      }
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.placeRow("park")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("park")).assertIsEnabled()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.deleteButton("park")).assertIsEnabled()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.renameButton("park")).performClick()
    assertEquals(1, renamed)
  }

  @Test
  fun deleteDialog_confirmsAndDismisses() {
    var confirms = 0
    var dismisses = 0

    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DeleteSavedPlaceDialog(
            placeName = "Home",
            onDismiss = { dismisses++ },
            onConfirm = { confirms++ },
        )
      }
    }

    composeTestRule.onNodeWithTag(SavedPlacesTestTags.DELETE_DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTextContaining(string(R.string.savedPlacesDeleteMessage, "Home"))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.DELETE_CONFIRM).performClick()
    composeTestRule.onNodeWithTag(SavedPlacesTestTags.DELETE_CLOSE).performClick()

    assertEquals(1, confirms)
    assertEquals(1, dismisses)
  }
}
