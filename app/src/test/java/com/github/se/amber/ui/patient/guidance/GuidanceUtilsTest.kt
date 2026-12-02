// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.RoundaboutRight
import androidx.compose.material.icons.outlined.Straight
import androidx.compose.material.icons.outlined.TurnLeft
import androidx.compose.material.icons.outlined.TurnRight
import androidx.compose.material.icons.outlined.TurnSharpLeft
import androidx.compose.material.icons.outlined.TurnSharpRight
import androidx.compose.material.icons.outlined.TurnSlightLeft
import androidx.compose.material.icons.outlined.TurnSlightRight
import androidx.compose.material.icons.outlined.UTurnLeft
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.github.se.amber.model.directions.Maneuver
import com.github.se.amber.model.directions.TestRoutes.END
import com.github.se.amber.model.directions.TestRoutes.LEG_METERS
import com.github.se.amber.model.directions.TestRoutes.L_ROUTE
import com.github.se.amber.model.directions.TestRoutes.OFF_FIRST_LEG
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
  private val meters = LEG_METERS.toInt()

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
            onQueryChange = {
              typed = it
              state = state.copy(searchQuery = it)
            },
            onSearch = { searches++ },
            onChoose = { chosen += it },
        )
      }
    }
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertIsDisplayed()

    // Typing passes the text on, the field shows it, and the keyboard's search key searches now
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_FIELD).performTextInput(found.name)
    assertEquals(found.name, typed)
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_FIELD).assertTextEquals(found.name)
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
    // The map is written by hand: a new kind fails here until its label is checked too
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

    // Each result's row shows its address, or its name without one, and no kind
    val unnamed = found.copy(id = "1", address = null)
    state = state.copy(noSearchResults = false, searchResults = listOf(found, unnamed))
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.destination(found))
        .assertIsDisplayed()
        .assertTextEquals(checkNotNull(found.address))
        .performClick()
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.destination(unnamed))
        .assertIsDisplayed()
        .assertTextEquals(unnamed.name)
        .performClick()
    assertEquals(listOf(pharmacy, found, unnamed), chosen)
  }

  @Test
  fun eachNextManeuver_showsItsOwnWordsAndArrow_andTheDestinationComesLast() {
    val expected =
        mapOf(
            Maneuver.DEPART to (R.string.guidanceStepStraight to Icons.Outlined.Straight),
            Maneuver.STRAIGHT to (R.string.guidanceStepStraight to Icons.Outlined.Straight),
            Maneuver.SLIGHT_LEFT to
                (R.string.guidanceStepSlightLeft to Icons.Outlined.TurnSlightLeft),
            Maneuver.LEFT to (R.string.guidanceStepLeft to Icons.Outlined.TurnLeft),
            Maneuver.SHARP_LEFT to (R.string.guidanceStepSharpLeft to Icons.Outlined.TurnSharpLeft),
            Maneuver.SLIGHT_RIGHT to
                (R.string.guidanceStepSlightRight to Icons.Outlined.TurnSlightRight),
            Maneuver.RIGHT to (R.string.guidanceStepRight to Icons.Outlined.TurnRight),
            Maneuver.SHARP_RIGHT to
                (R.string.guidanceStepSharpRight to Icons.Outlined.TurnSharpRight),
            Maneuver.U_TURN to (R.string.guidanceStepUTurn to Icons.Outlined.UTurnLeft),
            Maneuver.ROUNDABOUT to
                (R.string.guidanceStepRoundabout to Icons.Outlined.RoundaboutRight),
            Maneuver.UNKNOWN to (R.string.guidanceStepKeepGoing to Icons.Outlined.Straight),
        )
    assertEquals("every maneuver is listed", Maneuver.entries.toSet(), expected.keys)
    var guiding by
        mutableStateOf(GuidancePhase.Guiding(pharmacy, L_ROUTE, metersToNextManeuver = meters))
    composeTestRule.setContent { AmberAppTheme { GuidanceStepCard(guiding = guiding) } }

    expected.forEach { (maneuver, wordsAndArrow) ->
      val (wordsRes, arrow) = wordsAndArrow
      guiding = guiding.copy(nextManeuver = maneuver)
      composeTestRule.onNodeWithText(string(wordsRes, meters)).assertIsDisplayed()
      assertEquals("$maneuver's arrow", arrow, maneuver.icon())
    }
    guiding = guiding.copy(nextManeuver = null)
    composeTestRule
        .onNodeWithText(string(R.string.guidanceStepDestination, pharmacy.name, meters))
        .assertIsDisplayed()
    assertEquals(Icons.Outlined.Flag, guiding.nextManeuver.icon())
  }

  @Test
  fun theStepCard_whilePaused_saysWhyInsteadOfTheStep_locationOffFirst() {
    val walking = GuidancePhase.Guiding(pharmacy, L_ROUTE)
    var guiding by mutableStateOf(walking)
    composeTestRule.setContent { AmberAppTheme { GuidanceStepCard(guiding = guiding) } }
    val step = string(R.string.guidanceStepRight, meters)
    composeTestRule.onNodeWithText(step).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.STEP_STATUS).assertDoesNotExist()

    val statuses =
        listOf(
            guiding.copy(isOffRoute = true) to R.string.guidanceOffRoute,
            guiding.copy(isOffRoute = true, isFindingNewRoute = true) to
                R.string.guidanceFindingNewRoute,
            guiding.copy(isOffRoute = true, isFindingNewRoute = true, isLocationOff = true) to
                R.string.guidanceLocationOff,
        )
    statuses.forEach { (paused, statusRes) ->
      guiding = paused
      composeTestRule
          .onNodeWithTag(GuidanceTestTags.STEP_STATUS)
          .assertTextEquals(string(statusRes))
      // An old step would send the patient the wrong way
      composeTestRule.onNodeWithText(step).assertDoesNotExist()
    }

    guiding = walking
    composeTestRule.onNodeWithText(step).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.STEP_STATUS).assertDoesNotExist()
  }

  @Test
  fun theRouteMap_remainsDisplayed_whenPatientPositionChanges() {
    var position by mutableStateOf(START)
    composeTestRule.setContent {
      AmberAppTheme {
        GuidanceRouteMap(Modifier.testTag(ROUTE_MAP), route = L_ROUTE, position = position)
      }
    }
    composeTestRule.onNodeWithTag(ROUTE_MAP).assertIsDisplayed()

    position = OFF_FIRST_LEG
    composeTestRule.onNodeWithTag(ROUTE_MAP).assertIsDisplayed()
  }

  @Test
  fun loadingArrivalAndProblems_sayWhatIsGoingOn_andEachButtonCallsItsOwnCallback() {
    var phase by mutableStateOf<GuidancePhase>(GuidancePhase.LoadingRoute(pharmacy))
    var dones = 0
    var actions = 0
    var others = 0
    composeTestRule.setContent {
      AmberAppTheme {
        when (val shown = phase) {
          is GuidancePhase.LoadingRoute -> GuidanceLoading(shown.destination.name)
          is GuidancePhase.Arrived -> GuidanceArrived(shown.destination.name) { dones++ }
          is GuidancePhase.Problem ->
              GuidanceProblemContent(shown.problem, { actions++ }, { others++ })
          else -> Unit
        }
      }
    }
    composeTestRule
        .onNodeWithText(string(R.string.guidanceLoading, pharmacy.name))
        .assertIsDisplayed()

    phase = GuidancePhase.Arrived(pharmacy)
    composeTestRule.onNodeWithText(string(R.string.guidanceArrivedTitle)).assertIsDisplayed()
    composeTestRule.onNodeWithText(pharmacy.name).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.DONE).performClick()
    assertEquals(1, dones)

    // Without the permission the button asks for it; otherwise it tries again
    phase = GuidancePhase.Problem(GuidanceProblem.NO_PERMISSION, pharmacy)
    composeTestRule
        .onNodeWithText(string(GuidanceProblem.NO_PERMISSION.messageRes))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.PROBLEM_ACTION)
        .assertTextEquals(string(R.string.guidanceAllowLocation))
    phase = GuidancePhase.Problem(GuidanceProblem.OFFLINE, pharmacy)
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.PROBLEM_ACTION)
        .assertTextEquals(string(R.string.guidanceTryAgain))
        .performClick()
    composeTestRule.onNodeWithTag(GuidanceTestTags.CHOOSE_ANOTHER).performClick()
    assertEquals(1 to 1, actions to others)
  }

  @Test
  fun eachPart_givenNothing_showsItsEmptyState_withoutCrashing() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          GuidanceChoosing()
          GuidanceStepCard()
          GuidanceRouteMap()
          GuidanceLoading()
          GuidanceArrived()
          GuidanceProblemContent()
        }
      }
    }
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.STEP_STATUS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(GuidanceTestTags.LOADING).assertExists()
    composeTestRule.onNodeWithTag(GuidanceTestTags.ARRIVED).assertExists()
    composeTestRule.onNodeWithText(string(GuidanceProblem.UNKNOWN.messageRes)).assertExists()
  }

  @Test
  fun thePreview_showsEveryPart() {
    composeTestRule.setContent { GuidanceUtilsPreview() }
    composeTestRule.onNodeWithText(string(R.string.guidanceYourPlaces)).assertExists()
    listOf(
            GuidanceTestTags.STEP,
            GuidanceTestTags.LOADING,
            GuidanceTestTags.ARRIVED,
            GuidanceTestTags.PROBLEM,
        )
        .forEach { composeTestRule.onNodeWithTag(it).assertExists() }
  }

  private companion object {
    const val ROUTE_MAP = "test_route_map"
  }
}
