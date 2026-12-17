// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.directions.Maneuver
import com.github.se.amber.model.directions.TestRoutes.END
import com.github.se.amber.model.directions.TestRoutes.LEG_METERS
import com.github.se.amber.model.directions.TestRoutes.L_ROUTE
import com.github.se.amber.model.directions.TestRoutes.OFF_FIRST_LEG
import com.github.se.amber.model.directions.TestRoutes.START
import com.github.se.amber.ui.calendar.appointmentClockText
import com.github.se.amber.ui.calendar.appointmentTimeOnDayText
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.GUIDANCE_PLACE_ICON_SIZE
import com.github.se.amber.ui.theme.GUIDANCE_PLACE_ROW_PADDING
import com.github.se.amber.ui.theme.MEMORY_ROWS_SHOWN
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
  private val baker = pharmacy.copy(id = "baker", name = "Baker")
  private val doctor =
      pharmacy.copy(id = "doctor", name = "Doctor", kind = GuidanceDestinationKind.APPOINTMENT)
  private val meters = LEG_METERS.toInt()

  /** [place] with its name on two lines, so its row is taller than the one-line guess. */
  private fun onTwoLines(place: GuidanceDestination) =
      place.copy(name = "${place.name}\n${place.name}")

  /** [count] memory places, named in order. */
  private fun memoryPlaces(count: Int) =
      (1..count).map {
        pharmacy.copy(id = "memory$it", name = "Memory $it", kind = GuidanceDestinationKind.MEMORY)
      }

  private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

  @Test
  fun choosing_listsThePlaces_andEachSearchState_withItsOwnCallback() {
    val chosen = mutableListOf<GuidanceDestination>()
    var searches = 0
    var typed = ""
    var state by mutableStateOf(GuidanceUIState(isLoadingDestinations = false))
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

    // One place of each listed kind, each saying what kind it is under its name
    val kinds =
        mapOf(
            GuidanceDestinationKind.APPOINTMENT to R.string.guidanceKindAppointment,
            GuidanceDestinationKind.SAVED_PLACE to R.string.guidanceKindSavedPlace,
            GuidanceDestinationKind.MEMORY to R.string.guidanceKindMemory,
        )
    // Every kind but the search results is listed, or a new kind's places would never show; the
    // map is written by hand, so a new kind fails here until its label is checked too
    val listable = GuidanceDestinationKind.entries.toSet() - GuidanceDestinationKind.SEARCH
    assertEquals("every kind but search is listed", listable, LISTED_DESTINATION_KINDS.toSet())
    assertEquals("every listed kind has its label checked", listable, kinds.keys)
    val places =
        kinds.keys.map {
          if (it == pharmacy.kind) pharmacy else pharmacy.copy(id = it.name, kind = it)
        }
    state = state.copy(destinations = places, isSearching = true)
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCHING).assertIsDisplayed()
    kinds.values.forEach { composeTestRule.onNodeWithText(string(it)).assertIsDisplayed() }
    composeTestRule.onNodeWithTag(GuidanceTestTags.destination(pharmacy)).performClick()

    // An appointment with its start time says when it is, which tells today's appointments apart,
    // and one that started yesterday and isn't over says its day, so it isn't read as tonight
    val locale = context.resources.configuration.locales[0]
    val today = LocalDate.now()
    val start = today.atTime(LocalTime.NOON)
    listOf(start to appointmentClockText(start, locale))
        .plus(start.minusDays(1).let { it to appointmentTimeOnDayText(it, today, locale) })
        .forEach { (startTime, time) ->
          val timed = doctor.copy(startTime = startTime)
          state = state.copy(destinations = listOf(timed))
          composeTestRule
              .onNodeWithTag(GuidanceTestTags.destination(timed))
              .assertTextEquals(timed.name, string(R.string.guidanceAppointmentAt, time))
        }

    state = state.copy(isSearching = false, searchErrorRes = R.string.guidanceSearchError)
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.SEARCH_ERROR)
        .assertTextEquals(string(R.string.guidanceSearchError))
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_RETRY).performClick()
    assertEquals(2, searches)

    state = state.copy(searchErrorRes = null, noSearchResults = true)
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_SEARCH_RESULTS).assertIsDisplayed()

    // Each result's row shows its name with its own address under it, and no kind, so two places
    // of the same name are told apart
    val sameName = found.copy(id = "1", address = "Place de la Gare, Lausanne")
    state = state.copy(noSearchResults = false, searchResults = listOf(found, sameName))
    listOf(found, sameName).forEach {
      composeTestRule
          .onNodeWithTag(GuidanceTestTags.destination(it))
          .assertIsDisplayed()
          .assertTextEquals(it.name, checkNotNull(it.address))
          .performClick()
    }
    assertEquals(listOf(pharmacy, found, sameName), chosen)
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
  fun choosing_whileThePlacesLoad_showsTheLoaderAndTheSearch_neverNoPlaces() {
    var state by mutableStateOf(GuidanceUIState())
    composeTestRule.setContent { AmberAppTheme { GuidanceChoosing(state) } }

    composeTestRule.onNodeWithTag(GuidanceTestTags.DESTINATIONS_LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertDoesNotExist()
    composeTestRule.onNodeWithText(string(R.string.guidanceNoDestinations)).assertDoesNotExist()
    // The search does not depend on the places, so the patient can use it at once
    composeTestRule.onNodeWithTag(GuidanceTestTags.SEARCH_FIELD).assertIsDisplayed()

    // Places already loaded show under their heading while the others still load
    state = state.copy(destinations = listOf(pharmacy))
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.group(GuidanceDestinationKind.SAVED_PLACE))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(GuidanceTestTags.DESTINATIONS_LOADING).assertIsDisplayed()

    // Every place loaded and there are none: only now does "no places" show
    state = GuidanceUIState(isLoadingDestinations = false)
    composeTestRule.onNodeWithTag(GuidanceTestTags.DESTINATIONS_LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertIsDisplayed()
  }

  @Test
  fun choosing_hasTheSearchOnTop_thenEachKindUnderItsHeading_withTheMemoriesScrollingLast() {
    val saved = listOf(pharmacy, baker)
    val wholeRows = MEMORY_ROWS_SHOWN.toInt()
    val fewMemories = memoryPlaces(wholeRows)
    // The first row and the part-shown one wrap: the box must follow their measured heights, not
    // the one-line guess
    val memories =
        memoryPlaces(MANY_MEMORIES).mapIndexed { index, memory ->
          if (index == 0 || index == wholeRows) onTwoLines(memory) else memory
        }
    var state by mutableStateOf(GuidanceUIState(destinations = saved + fewMemories))
    composeTestRule.setContent {
      AmberAppTheme {
        Column(Modifier.verticalScroll(rememberScrollState())) { GuidanceChoosing(state) }
      }
    }
    fun top(tag: String) = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    // Without an appointment today, its heading isn't shown: there is nothing under it
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.group(GuidanceDestinationKind.APPOINTMENT))
        .assertDoesNotExist()
    // Few enough memories all show, with nothing to scroll
    composeTestRule
        .onNodeWithTag(GuidanceTestTags.groupPlaces(GuidanceDestinationKind.MEMORY))
        .assert(hasScrollAction().not())
    state =
        state.copy(
            destinations = saved + doctor + memories,
            searchQuery = found.name,
            searchResults = listOf(found),
        )

    // The search and its results first, then saved places, today's appointment and the memories,
    // each with its heading. Written out, so the order is checked and not just copied
    val groups =
        listOf(
                GuidanceDestinationKind.SAVED_PLACE,
                GuidanceDestinationKind.APPOINTMENT,
                GuidanceDestinationKind.MEMORY,
            )
            .map { GuidanceTestTags.group(it) }
    val tops =
        listOf(top(GuidanceTestTags.SEARCH_FIELD), top(GuidanceTestTags.destination(found))) +
            groups.map { top(it) }
    assertEquals("search and its results on top, then the groups in order", tops.sorted(), tops)
    mapOf(
            GuidanceDestinationKind.SAVED_PLACE to R.string.guidanceGroupSavedPlaces,
            GuidanceDestinationKind.APPOINTMENT to R.string.guidanceGroupAppointment,
            GuidanceDestinationKind.MEMORY to R.string.guidanceGroupMemories,
        )
        .forEach { (kind, headingRes) ->
          composeTestRule
              .onNode(
                  hasText(string(headingRes)) and
                      hasAnyAncestor(hasTestTag(GuidanceTestTags.group(kind)))
              )
              .assertExists()
        }
    // Each place is in the group of its kind
    (saved + doctor + memories).forEach {
      composeTestRule
          .onNode(
              hasTestTag(GuidanceTestTags.destination(it)) and
                  hasAnyAncestor(hasTestTag(GuidanceTestTags.group(it.kind)))
          )
          .assertExists()
    }

    // Only the memories scroll in their own box: the last one is out of it until scrolled to
    val memoryBox =
        composeTestRule.onNodeWithTag(GuidanceTestTags.groupPlaces(GuidanceDestinationKind.MEMORY))
    memoryBox.assert(hasScrollAction())
    listOf(GuidanceDestinationKind.SAVED_PLACE, GuidanceDestinationKind.APPOINTMENT).forEach {
      composeTestRule
          .onNodeWithTag(GuidanceTestTags.groupPlaces(it))
          .assert(hasScrollAction().not())
    }
    // The box ends partway through the row after the whole ones, so the patient sees there are
    // more. The tagged row is inside its padding, so the padding is added back on both sides
    val partRow =
        composeTestRule
            .onNodeWithTag(GuidanceTestTags.destination(memories[wholeRows]))
            .getUnclippedBoundsInRoot()
    val partRowTop = partRow.top - GUIDANCE_PLACE_ROW_PADDING
    val partRowHeight = partRow.bottom - partRow.top + GUIDANCE_PLACE_ROW_PADDING * 2
    assertEquals(
        "the box cuts the row after the whole ones as MEMORY_ROWS_SHOWN says",
        (partRowTop + partRowHeight * (MEMORY_ROWS_SHOWN - wholeRows)).value,
        memoryBox.getUnclippedBoundsInRoot().bottom.value,
        DP_TOLERANCE,
    )
    val lastMemory = composeTestRule.onNodeWithTag(GuidanceTestTags.destination(memories.last()))
    // The whole box is on screen first, so it is the box hiding the last memory, not the screen
    memoryBox.performScrollTo().assertIsDisplayed()
    lastMemory.assertIsNotDisplayed()
    lastMemory.performScrollTo().assertIsDisplayed()
  }

  @Test
  fun shownRowsHeight_addsTheWholeRows_theirDividers_andPartOfTheNext_orNullWhenAllFit() {
    // Uneven rows, as when a name takes two lines: each row counts with its own height
    val oneLine = GUIDANCE_PLACE_ICON_SIZE
    val twoLines = GUIDANCE_PLACE_ICON_SIZE * 2
    val rows = listOf(twoLines, oneLine, oneLine, twoLines, oneLine)
    val wholeRows = MEMORY_ROWS_SHOWN.toInt()
    val expected =
        twoLines +
            oneLine * (wholeRows - 1) +
            DIVIDER_THICKNESS * wholeRows +
            twoLines * (MEMORY_ROWS_SHOWN - wholeRows)
    assertEquals(expected, shownRowsHeight(rows.take(wholeRows + 1)))
    // Only the rows shown count, not the ones after
    assertEquals(expected, shownRowsHeight(rows))
    // No more rows than the whole ones: they all fit, there is no height to cap
    assertNull(shownRowsHeight(rows.take(wholeRows)))
    assertNull(shownRowsHeight(emptyList()))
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
    // By default the places are still loading, so the loader shows instead of "no places"
    composeTestRule.onNodeWithTag(GuidanceTestTags.DESTINATIONS_LOADING).assertExists()
    composeTestRule.onNodeWithTag(GuidanceTestTags.NO_DESTINATIONS).assertDoesNotExist()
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
    /** More memories than fit in their box, so it has to scroll. */
    val MANY_MEMORIES = ceil(MEMORY_ROWS_SHOWN).toInt() + 2
    /** Rounding of the layout, in dp: half a divider. */
    const val DP_TOLERANCE = 0.5f
  }
}
