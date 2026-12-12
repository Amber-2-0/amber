// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.map

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.ActivityOptionsCompat
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.github.se.amber.R
import com.github.se.amber.data.location.LocationUpdate
import com.github.se.amber.data.location.LocationUpdatesRepository
import com.github.se.amber.model.location.DevicePosition
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.MediaMarker
import com.github.se.amber.model.location.toMediaMarkers
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.media.geoLocationIntoString
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.CameraPositionState
import io.mockk.every
import io.mockk.spyk
import io.mockk.verify
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Screen checks use local repositories; the map tiles themselves are outside these assertions. */
@RunWith(AndroidJUnit4::class)
class MapScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()
  @get:Rule
  val locationPermissionRule =
      GrantPermissionRule.grant(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
      )

  private val place = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Lausanne")
  // far enough from place to get a pin of its own
  private val unnamedPlace = GeoLocation(lat = 47.37, lng = 8.54)

  /**
   * Supplies local map dependencies without starting location or media services.
   *
   * @param updates position updates emitted to the screen.
   * @param permissionStatus current location permission answer.
   * @param markers place groups returned to the map.
   * @param online whether the fake connectivity monitor reports a connection.
   */
  private fun createViewModel(
      updates: Flow<LocationUpdate> = MutableStateFlow(LocationUpdate.Searching),
      permissionStatus: () -> Boolean = { true },
      markers: List<MediaMarker> = emptyList(),
      online: Boolean = true,
  ): MediaMapViewModel {
    val location =
        object : LocationUpdatesRepository {
          override fun hasPermission() = permissionStatus()

          override fun isLocationEnabled() = true

          override fun observeLocation() = updates
        }
    return mapTestViewModel(location, markers, online, searchResult = place)
  }

  private fun waitForSuggestion() {
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.onAllNodesWithTag(MapTestTags.SUGGESTION).fetchSemanticsNodes().isNotEmpty()
    }
  }

  /** Shows the map with a fake searched-place pin and records its current positions and titles. */
  private fun setMapWithRecordedSearchPin(viewModel: MediaMapViewModel): Map<LatLng, String?> {
    val searchedPins = mutableMapOf<LatLng, String?>()
    composeTestRule.setContent {
      AmberAppTheme {
        MapScreen(
            viewModel = viewModel,
            searchedPlacePin = { position, title ->
              DisposableEffect(position, title) {
                searchedPins[position] = title
                onDispose { searchedPins.remove(position) }
              }
            },
        )
      }
    }
    return searchedPins
  }

  @Test
  fun offlineMapWithoutPinsSaysItIsOffline() {
    // Without the message, it would look like a map without memories
    composeTestRule.setContent { MapScreen(viewModel = createViewModel(online = false)) }

    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.onAllNodesWithTag(MapTestTags.LOAD_STATUS).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithText(text(R.string.errorOffline)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.LOAD_RETRY).assertIsDisplayed()
  }

  @Test
  fun offlinePinsStayAndOpenTheirPopup() {
    val markers =
        listOf(
                MediaItem.Text(id = "first", location = place, text = "First memory"),
                MediaItem.Audio(id = "voice", location = place),
                MediaItem.Text(id = "last", location = place, text = "Last memory"),
            )
            .toMediaMarkers()
    val pinCallbacks = mutableMapOf<LatLng, () -> Unit>()
    val viewModel = createViewModel(markers = markers, online = false)
    composeTestRule.setContent {
      MapScreen(
          viewModel = viewModel,
          mediaPin = { position, _, select ->
            DisposableEffect(position, select) {
              pinCallbacks[position] = select
              onDispose { pinCallbacks.remove(position) }
            }
          },
      )
    }

    val pin = markers.single()
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.runOnUiThread { pinCallbacks.keys == setOf(LatLng(pin.lat, pin.lng)) }
    }
    assertEquals(true, (viewModel.uiState.value as MediaMapUIState.Content).isOffline)
    // The saved pins are there, so there is nothing to explain
    composeTestRule.onNodeWithTag(MapTestTags.LOAD_STATUS).assertDoesNotExist()
    composeTestRule.runOnIdle { pinCallbacks.values.single().invoke() }
    composeTestRule
        .onNodeWithContentDescription(text(R.string.popupDialogClose))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertTextEquals("Lausanne")
    markers.single().media.forEach { media ->
      composeTestRule.onNodeWithTag(MapMediaPopupTestTags.media(media.id)).assertExists()
      composeTestRule.onNodeWithTag(MapMediaPopupTestTags.card(media.id)).assertExists()
    }
    composeTestRule
        .onNodeWithTag(MapMediaPopupTestTags.card("first"))
        .performScrollTo()
        .assertIsDisplayed()
  }

  @OptIn(ExperimentalTestApi::class)
  @Test
  fun eachPinIsAnActionOfTheMapNamedAfterItsPlaceOrCoordinates_thatOpensIt() {
    val markers =
        listOf(
                MediaItem.Text(id = "named", location = place, text = "First memory"),
                MediaItem.Text(id = "unnamed", location = unnamedPlace, text = "Second memory"),
            )
            .toMediaMarkers()
    val viewModel = createViewModel(markers = markers)
    // no Google marker at all: the map's actions alone must open the pins
    composeTestRule.setContent { MapScreen(viewModel = viewModel, mediaPin = { _, _, _ -> }) }

    val unnamedTitle = checkNotNull(geoLocationIntoString(unnamedPlace))
    val map = composeTestRule.onNodeWithTag(MapScreenTestTags.PINS)
    composeTestRule.waitUntil(TIME_OUT) {
      map.fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions)?.size == 2
    }
    val labels = map.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
    assertEquals(setOf("Lausanne", unnamedTitle), labels.toSet())
    // a description, so screen readers can focus the area and offer its actions
    map.assertContentDescriptionEquals(text(R.string.patientMapMemories))

    map.performCustomAccessibilityActionWithLabel(unnamedTitle)
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertTextEquals(unnamedTitle)
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.media("unnamed")).assertExists()
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.media("named")).assertDoesNotExist()
  }

  @Test
  fun mapDisplaysControlsAndRoutesSearchAndTabActionsAndPins() {
    // Render the screen with local repositories and replaceable model/camera state
    // These entrances are about 19 m apart and share one place-group pin.
    val entranceLongitudeOffset = 0.00025
    val westLongitude = requireNotNull(place.lng)
    val west = place.copy(placeName = "West entrance")
    val east =
        place.copy(lng = westLongitude + entranceLongitudeOffset, placeName = "East entrance")
    val markers =
        listOf(
                MediaItem.Text(id = "newer", location = east, createdAt = 2L),
                MediaItem.Text(id = "older", location = west, createdAt = 1L),
            )
            .toMediaMarkers()
    val group = markers.single()
    assertEquals(2, group.media.size)
    val pinCallbacks = mutableMapOf<LatLng, () -> Unit>()
    val searchedPins = mutableSetOf<LatLng>()
    val viewModel = createViewModel(markers = listOf(group))
    val alternateViewModel = createViewModel()
    val useAlternateCamera = mutableStateOf(false)
    val cameraZoom = 14f
    val firstCamera =
        CameraPositionState(CameraPosition.fromLatLngZoom(LatLng(group.lat, group.lng), cameraZoom))
    val secondCamera =
        CameraPositionState(CameraPosition.fromLatLngZoom(LatLng(0.0, 0.0), cameraZoom))
    var chosenTab: Tab? = null
    composeTestRule.setContent {
      AmberAppTheme {
        MapScreen(
            modifier =
                Modifier.testTag(if (useAlternateCamera.value) "map_second" else "map_first"),
            viewModel = if (useAlternateCamera.value) alternateViewModel else viewModel,
            onTabSelected = { chosenTab = it },
            cameraPositionState = if (useAlternateCamera.value) secondCamera else firstCamera,
            mediaPin = { position, _, select ->
              DisposableEffect(position, select) {
                pinCallbacks[position] = select
                onDispose { pinCallbacks.remove(position) }
              }
            },
            searchedPlacePin = { position, _ ->
              DisposableEffect(position) {
                searchedPins.add(position)
                onDispose { searchedPins.remove(position) }
              }
            },
        )
      }
    }

    // Assert: the map, position card, title, and selected navigation tab are visible.
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
    // By tag: the "Map" tab label of the bottom bar has the same text as the title
    composeTestRule
        .onNodeWithTag(MapScreenTestTags.TITLE)
        .assertTextEquals(composeTestRule.activity.getString(R.string.screenTitlePatientMap))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.POSITION_CARD).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertIsSelected()

    // The fake records the group's one pin and its real tap callback.
    val expectedPositions = setOf(LatLng(group.lat, group.lng))
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.runOnUiThread { pinCallbacks.keys == expectedPositions }
    }
    val close = composeTestRule.onNodeWithContentDescription(text(R.string.popupDialogClose))
    composeTestRule.runOnIdle { pinCallbacks.getValue(expectedPositions.single()).invoke() }
    composeTestRule.waitUntil(TIME_OUT) {
      (viewModel.uiState.value as? MediaMapUIState.Content)?.selectedMarker == group
    }
    close.assertIsDisplayed().performClick()
    close.assertDoesNotExist()
    assertNull((viewModel.uiState.value as MediaMapUIState.Content).selectedMarker)

    // Act and assert: selecting a search suggestion updates the query and closes the popup.
    val search = composeTestRule.onNodeWithTag(MapTestTags.SEARCH)
    search.performTextInput("Laus")
    waitForSuggestion()
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH_POPUP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.SUGGESTION).performClick()
    search.assertTextEquals("Lausanne")
    assertEquals(place, viewModel.placeSearchState.value.selectedPlace)
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH_POPUP).assertDoesNotExist()
    // The search is close to the grouped memory location, so only its memory pin is drawn.
    composeTestRule.runOnIdle {
      assertEquals(expectedPositions, pinCallbacks.keys)
      assertEquals(emptySet<LatLng>(), searchedPins)
    }

    // Act and assert: replacing the model/camera preserves the map and navigation callbacks.
    composeTestRule.runOnIdle { useAlternateCamera.value = true }
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()
    assertEquals(PatientTab.Home, chosenTab)

    // Returning to the original screen exercises recomposition with its existing pins.
    composeTestRule.runOnIdle { useAlternateCamera.value = false }
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.runOnUiThread { pinCallbacks.keys == expectedPositions }
    }
    composeTestRule.runOnIdle { pinCallbacks.getValue(expectedPositions.single()).invoke() }
    close.assertIsDisplayed().performClick()
    close.assertDoesNotExist()
    assertNull((viewModel.uiState.value as MediaMapUIState.Content).selectedMarker)
  }

  @Test
  fun openingAnotherScreenCallsOnScreenHiddenOnce() {
    val viewModel = spyk(createViewModel())
    lateinit var navController: NavHostController
    composeTestRule.setContent {
      navController = rememberNavController()
      NavHost(navController, startDestination = "map") {
        composable("map") { AmberAppTheme { MapScreen(viewModel = viewModel) } }
        composable("other") {}
      }
    }
    composeTestRule.waitForIdle()
    verify(exactly = 0) { viewModel.onScreenHidden() }

    // The activity stays resumed: only the back stack entry of the map stops
    composeTestRule.runOnIdle { navController.navigate("other") }
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.onScreenHidden() }

    composeTestRule.runOnIdle { navController.popBackStack() }
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.onScreenHidden() }
  }

  @Test
  fun defaultMarkerClickSelectsAndConsumesTheEvent() {
    var selected = false
    val consumed = selectMapMarker { selected = true }
    assertEquals(true, selected)
    assertEquals(true, consumed)
  }

  @Test
  fun mapPreviewDisplaysMapAndPatientNavigation() {
    // Seed the activity's ViewModelStore so the preview's default lookup uses local fixtures.
    val marker = listOf(MediaItem.Text(id = "preview-pin", location = place)).toMediaMarkers()
    val viewModel = createViewModel(markers = marker).apply { updateSearchQuery("La") }
    val replacement = createViewModel().apply { updateSearchQuery("Be") }
    val replace = mutableStateOf(false)
    val showScreenDefaults = mutableStateOf(false)
    composeTestRule.setContent {
      androidx.lifecycle.viewmodel.compose.viewModel<MediaMapViewModel> { viewModel }
      when {
        showScreenDefaults.value -> MapScreen()
        replace.value -> MapScreenPreview(replacement)
        else -> MapScreenPreview()
      }
    }

    // Assert: the default preview renders the map and selects the patient map tab.
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertIsSelected()

    composeTestRule.onNodeWithTag(MapTestTags.SEARCH).assertTextEquals("La")
    composeTestRule.runOnIdle { replace.value = true }
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH).assertTextEquals("Be")
    composeTestRule.runOnIdle { showScreenDefaults.value = true }
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH).assertTextEquals("La")
  }

  @Test
  fun locationFixesUpdateStatusAndRecenterUsesTheLatestPosition() {
    // Record the action returned to the button, without waiting for native Maps rendering.
    // Auto-centering policy is covered by MapUtilsTest; recenter must use the latest fix here.
    val updates = MutableStateFlow<LocationUpdate>(LocationUpdate.Searching)
    val viewModel = spyk(createViewModel(updates))
    var recenterAction: MapRecenterAction? = null
    every { viewModel.recenter() } answers { callOriginal().also { recenterAction = it } }
    composeTestRule.setContent { AmberAppTheme { MapScreen(viewModel = viewModel) } }

    // No fix yet: recenter leaves the screen searching; a disabled provider updates the card.
    composeTestRule.onNodeWithTag(MapTestTags.RECENTER).performClick()
    assertEquals(MapRecenterAction.ShowMessage(R.string.patientMapSearching), recenterAction)
    assertEquals(MediaMapLocationState.Searching, viewModel.locationState.value)

    updates.value = LocationUpdate.LocationOff
    composeTestRule.waitUntil(5_000) {
      viewModel.locationState.value == MediaMapLocationState.LocationOff
    }
    composeTestRule.onNodeWithText(text(R.string.patientMapLocationOff)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.RECENTER).performClick()
    assertEquals(MapRecenterAction.ShowMessage(R.string.patientMapLocationOff), recenterAction)

    // Last-known fix: show the cached-position status.
    val lastKnown = DevicePosition(46.52, 6.63, isLastKnown = true)
    updates.value = LocationUpdate.Position(lastKnown)
    composeTestRule.waitUntil(5_000) {
      (viewModel.locationState.value as? MediaMapLocationState.Located)?.position == lastKnown
    }
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.patientMapLastKnown))
        .assertIsDisplayed()
    // First fresh fix: replace the cached status and use this fix when recenter is tapped.
    val fresh = DevicePosition(46.53, 6.64)
    updates.value = LocationUpdate.Position(fresh)
    composeTestRule.waitUntil(5_000) {
      (viewModel.locationState.value as? MediaMapLocationState.Located)?.position == fresh
    }
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.patientMapLocationFound))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.RECENTER).performClick()
    assertEquals(MapRecenterAction.MoveTo(fresh), recenterAction)

    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()

    // Later fix: the next recenter action must use it, rather than the first fresh fix.
    val later = DevicePosition(46.54, 6.65)
    updates.value = LocationUpdate.Position(later)
    composeTestRule.waitUntil(5_000) {
      (viewModel.locationState.value as? MediaMapLocationState.Located)?.position == later
    }
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.patientMapLocationFound))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.RECENTER).performClick()
    assertEquals(MapRecenterAction.MoveTo(later), recenterAction)
  }

  @Test
  fun searchImeSelectsOnlyWhenSuggestionsAreAvailable() {
    // A memory elsewhere must not hide the searched pin.
    val farMemory =
        listOf(MediaItem.Text(id = "far", location = unnamedPlace, text = "Far memory"))
            .toMediaMarkers()
    val viewModel = createViewModel(markers = farMemory)
    val searchedPins = setMapWithRecordedSearchPin(viewModel)

    // Search with no suggestions: the IME action must leave the selection empty.
    val search = composeTestRule.onNodeWithTag(MapTestTags.SEARCH)
    search.performTextInput("La")
    search.performImeAction()
    assertNull(viewModel.placeSearchState.value.selectedPlace)
    composeTestRule.runOnIdle { assertEquals(emptyMap<LatLng, String?>(), searchedPins) }

    // Search with a suggestion: the IME action selects it and dismisses the popup.
    search.performTextInput("usanne")
    waitForSuggestion()
    search.performImeAction()
    composeTestRule.waitUntil(5_000) { viewModel.placeSearchState.value.selectedPlace == place }
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH_POPUP).assertDoesNotExist()
    val expectedPin = LatLng(requireNotNull(place.lat), requireNotNull(place.lng))
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.runOnUiThread { searchedPins == mapOf(expectedPin to place.placeName) }
    }

    // A new query removes the old selection and its map pin.
    search.performTextReplacement("Geneva")
    composeTestRule.waitUntil(TIME_OUT) { composeTestRule.runOnUiThread { searchedPins.isEmpty() } }
    assertNull(viewModel.placeSearchState.value.selectedPlace)
    composeTestRule.onNodeWithTag(MapTestTags.CLEAR_SEARCH).assertIsDisplayed()
  }

  @Test
  fun selectingAPlaceDrawsTheRealSearchPin() {
    val viewModel = createViewModel()
    composeTestRule.setContent { AmberAppTheme { MapScreen(viewModel = viewModel) } }

    val search = composeTestRule.onNodeWithTag(MapTestTags.SEARCH)
    search.performTextInput(requireNotNull(place.placeName))
    waitForSuggestion()
    composeTestRule.onNodeWithTag(MapTestTags.SUGGESTION).performClick()

    // The real marker is rendered inside GoogleMap, so a successful draw keeps the map running.
    composeTestRule.waitUntil(TIME_OUT) { viewModel.placeSearchState.value.selectedPlace == place }
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
  }

  @Test
  fun clearingSearchedPlaceRemovesItsPinAndEmptiesTheField() {
    val viewModel = createViewModel()
    val searchedPins = setMapWithRecordedSearchPin(viewModel)

    val search = composeTestRule.onNodeWithTag(MapTestTags.SEARCH)
    composeTestRule.onNodeWithTag(MapTestTags.CLEAR_SEARCH).assertDoesNotExist()
    search.performTextInput("Lausanne")
    waitForSuggestion()
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH_POPUP).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.CLEAR_SEARCH).performClick()
    composeTestRule.onNodeWithTag(MapTestTags.SEARCH_POPUP).assertDoesNotExist()
    assertEquals("", viewModel.placeSearchState.value.query)
    assertEquals(false, viewModel.placeSearchState.value.isSearching)
    composeTestRule.runOnIdle { assertEquals(emptyMap<LatLng, String?>(), searchedPins) }

    // Search again to verify that Clear also removes a place already selected on the map.
    search.performTextInput("Lausanne")
    waitForSuggestion()
    composeTestRule.onNodeWithTag(MapTestTags.SUGGESTION).performClick()

    val expectedPin = LatLng(requireNotNull(place.lat), requireNotNull(place.lng))
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule.runOnUiThread { searchedPins == mapOf(expectedPin to place.placeName) }
    }
    search.assertTextEquals(place.placeName.orEmpty())

    composeTestRule.onNodeWithTag(MapTestTags.CLEAR_SEARCH).assertIsDisplayed().performClick()
    composeTestRule.waitUntil(TIME_OUT) { composeTestRule.runOnUiThread { searchedPins.isEmpty() } }
    assertEquals("", viewModel.placeSearchState.value.query)
    composeTestRule.onNodeWithText(text(R.string.patientMapSearchHint)).assertIsDisplayed()
    assertNull(viewModel.placeSearchState.value.selectedPlace)
    composeTestRule.onNodeWithTag(MapTestTags.CLEAR_SEARCH).assertDoesNotExist()
  }

  // ActivityResultRegistry that answers deterministically and counts requests
  private val denied =
      mapOf(
          Manifest.permission.ACCESS_FINE_LOCATION to false,
          Manifest.permission.ACCESS_COARSE_LOCATION to false,
      )

  /** Answers every permission request with [result] and counts the requests. */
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

  private fun showMap(viewModel: MediaMapViewModel, registry: ActivityResultRegistryOwner) {
    composeTestRule.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
        AmberAppTheme { MapScreen(viewModel = viewModel) }
      }
    }
  }

  private fun text(id: Int) = composeTestRule.activity.getString(id)

  private val TIME_OUT = 5_000L

  @Test
  fun permissionFlow_asksOnEntryAndOnRecenter_thenGrantReplacesThePermissionCard() {
    // Arrange: deny location access without showing a real system permission dialog.
    val granted = AtomicBoolean(false)
    val viewModel = createViewModel(permissionStatus = { granted.get() })
    val registry = FakePermissionRegistryOwner(denied)
    showMap(viewModel, registry)
    composeTestRule.waitForIdle()

    // Without permission: the guidance and the map are visible, and entering the screen requests
    // permission exactly once
    composeTestRule.onNodeWithText(text(R.string.patientMapPermissionNeeded)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
    assertEquals(1, registry.requestCount.get())

    // Recenter asks for permission again.
    composeTestRule.onNodeWithTag(MapTestTags.RECENTER).performClick()
    composeTestRule.waitForIdle()
    assertEquals(2, registry.requestCount.get())

    // Act: simulate granting permission externally, then refresh the ViewModel's permission state.
    granted.set(true)
    composeTestRule.runOnIdle { viewModel.refreshPermission() }
    composeTestRule.waitUntil(TIME_OUT) {
      composeTestRule
          .onAllNodesWithText(text(R.string.patientMapSearching))
          .fetchSemanticsNodes()
          .isNotEmpty()
    }

    // The searching status replaces the permission guidance.
    composeTestRule.onNodeWithText(text(R.string.patientMapSearching)).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.patientMapPermissionNeeded)).assertDoesNotExist()
  }

  @Test
  fun gpsFailureShowsThePositionUnavailableCard() {
    // Arrange: fail the local location stream after its initial searching state.
    val failing =
        flow<LocationUpdate> {
          emit(LocationUpdate.Searching)
          throw IllegalStateException("no Google Play services")
        }
    val viewModel = spyk(createViewModel(failing, permissionStatus = { true }))
    var recenterAction: MapRecenterAction? = null
    every { viewModel.recenter() } answers { callOriginal().also { recenterAction = it } }
    showMap(viewModel, FakePermissionRegistryOwner(denied))
    composeTestRule.waitUntil(TIME_OUT) {
      viewModel.locationState.value == MediaMapLocationState.Unavailable
    }

    // Assert: a provider failure keeps the map visible and shows the unavailable status.
    composeTestRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertIsDisplayed()
    composeTestRule.onNodeWithText(text(R.string.patientMapLocationUnavailable)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MapTestTags.RECENTER).performClick()
    assertEquals(
        MapRecenterAction.ShowMessage(R.string.patientMapLocationUnavailable),
        recenterAction,
    )
    assertEquals(MediaMapLocationState.Unavailable, viewModel.locationState.value)
  }
}
