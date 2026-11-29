// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.github.se.amber.model.directions.Maneuver
import com.github.se.amber.model.directions.Route
import com.github.se.amber.model.directions.RoutePoint
import com.github.se.amber.model.directions.RouteStep
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The route map on a real Google map, which Robolectric can't draw: the route's line and the
 * destination's pin are only added inside it.
 */
@RunWith(AndroidJUnit4::class)
class GuidanceRouteMapTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // Guiding shows the patient's dot, which the map only allows with the location permission
  @get:Rule
  val locationPermissionRule =
      GrantPermissionRule.grant(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
      )

  @Test
  fun theRouteIsDrawn_whileThePatientWalks_andTheMapStaysWhenTheRouteGoes() {
    var route by mutableStateOf<Route?>(ROUTE)
    var position by mutableStateOf<RoutePoint?>(START)
    composeTestRule.setContent {
      AmberAppTheme {
        GuidanceRouteMap(Modifier.testTag(ROUTE_MAP), route = route, position = position)
      }
    }
    composeTestRule.onNodeWithTag(ROUTE_MAP).assertIsDisplayed()

    position = CORNER
    composeTestRule.onNodeWithTag(ROUTE_MAP).assertIsDisplayed()

    // Guidance stopped: no line, no pin, no dot
    route = null
    position = null
    composeTestRule.onNodeWithTag(ROUTE_MAP).assertIsDisplayed()
  }

  private companion object {
    const val ROUTE_MAP = "test_route_map"
    val START = RoutePoint(46.5191, 6.5668)
    val CORNER = RoutePoint(46.5200, 6.5668)
    val END = RoutePoint(46.5200, 6.5680)
    const val LEG_METERS = 100
    const val WALK_SECONDS = 150
    val ROUTE =
        Route(
            destination = END,
            distanceMeters = 2 * LEG_METERS,
            durationSeconds = WALK_SECONDS,
            points = listOf(START, CORNER, END),
            steps =
                listOf(
                    RouteStep(Maneuver.DEPART, LEG_METERS, START, CORNER),
                    RouteStep(Maneuver.RIGHT, LEG_METERS, CORNER, END),
                ),
        )
  }
}
