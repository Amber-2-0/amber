// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import android.content.res.Configuration
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.RoundaboutRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Straight
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TurnLeft
import androidx.compose.material.icons.outlined.TurnRight
import androidx.compose.material.icons.outlined.TurnSharpLeft
import androidx.compose.material.icons.outlined.TurnSharpRight
import androidx.compose.material.icons.outlined.TurnSlightLeft
import androidx.compose.material.icons.outlined.TurnSlightRight
import androidx.compose.material.icons.outlined.UTurnLeft
import androidx.compose.material.icons.outlined.WrongLocation
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.se.amber.R
import com.github.se.amber.model.directions.Maneuver
import com.github.se.amber.model.directions.Route
import com.github.se.amber.model.directions.RoutePoint
import com.github.se.amber.ui.calendar.appointmentTimeOnDayText
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.patient.DisplayPatientTextField
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.GUIDANCE_MAP_ZOOM
import com.github.se.amber.ui.theme.GUIDANCE_PLACE_ICON_SIZE
import com.github.se.amber.ui.theme.GUIDANCE_PLACE_ROW_PADDING
import com.github.se.amber.ui.theme.GUIDANCE_ROUTE_WIDTH
import com.github.se.amber.ui.theme.ICON_IN_BOX
import com.github.se.amber.ui.theme.MAX_CHAR_PLACE_SEARCH
import com.github.se.amber.ui.theme.MEMORY_ROWS_SHOWN
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.SURFACE_BIG
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.Polyline
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import java.time.LocalDate

/** The default destination and route of the helpers, empty: the screen always passes its own. */
private val emptyDestination =
    GuidanceDestination("", "", RoutePoint(0.0, 0.0), GuidanceDestinationKind.SAVED_PLACE)
private val emptyRoute =
    Route(
        emptyDestination.point,
        distanceMeters = 0,
        durationSeconds = 0,
        points = emptyList(),
        steps = emptyList(),
    )

/** Test tags of the guidance screen. */
object GuidanceTestTags {
  const val SCREEN = "guidance_screen"
  const val NO_DESTINATIONS = "guidance_no_destinations"
  const val DESTINATIONS_LOADING = "guidance_destinations_loading"
  const val SEARCH_FIELD = "guidance_search_field"
  const val SEARCHING = "guidance_searching"
  const val SEARCH_ERROR = "guidance_search_error"
  const val SEARCH_RETRY = "guidance_search_retry"
  const val NO_SEARCH_RESULTS = "guidance_no_search_results"
  const val LOADING = "guidance_loading"
  const val STEP = "guidance_step"
  const val STEP_STATUS = "guidance_step_status"
  const val STOP = "guidance_stop"
  const val CONFIRM_DIALOG = "guidance_confirm_dialog"
  const val STOP_DIALOG = "guidance_stop_dialog"
  const val ARRIVED = "guidance_arrived"
  const val DONE = "guidance_done"
  const val PROBLEM = "guidance_problem"
  const val PROBLEM_ACTION = "guidance_problem_action"
  const val CHOOSE_ANOTHER = "guidance_choose_another"

  /**
   * The tag of [destination]'s row. No default: a tag is only of use for a given destination.
   *
   * @param destination the place whose row it is.
   */
  fun destination(destination: GuidanceDestination) =
      "guidance_destination_${destination.kind.name.lowercase()}_${destination.id}"

  /**
   * The tag of the group of [kind]'s places, with its heading.
   *
   * @param kind the kind of place the group lists.
   */
  fun group(kind: GuidanceDestinationKind) = "guidance_group_${kind.name.lowercase()}"

  /**
   * The tag of [kind]'s places inside their card's frame, without the heading: what scrolls for the
   * memories.
   *
   * @param kind the kind of place the box lists.
   */
  fun groupPlaces(kind: GuidanceDestinationKind) = "guidance_group_places_${kind.name.lowercase()}"
}

/**
 * Lets the patient choose where to go: an address search at the top, whose places show as they
 * type, then their places grouped by kind, each group under its own heading. The memories come
 * last, in a box of their own that scrolls, so a long list of them doesn't push the rest away.
 *
 * @param state the guidance state, for the places, the search and its results.
 * @param onQueryChange called when the patient types in the search field.
 * @param onSearch called to search the typed address now: the keyboard's search key, or Try again.
 * @param onChoose called with the place the patient chose.
 */
@Composable
internal fun GuidanceChoosing(
    state: GuidanceUIState = GuidanceUIState(),
    onQueryChange: (String) -> Unit = {},
    onSearch: () -> Unit = {},
    onChoose: (GuidanceDestination) -> Unit = {},
) {
  Column(verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL)) {
    DisplayPatientTextField(
        value = state.searchQuery,
        onValueChange = onQueryChange,
        placeholder = stringResource(R.string.guidanceSearchHint),
        leadingIcon = Icons.Outlined.Search,
        maxChar = MAX_CHAR_PLACE_SEARCH,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        testTag = GuidanceTestTags.SEARCH_FIELD,
    )
    when {
      state.isSearching ->
          GuidanceMessage(stringResource(R.string.guidanceSearching), GuidanceTestTags.SEARCHING)
      state.searchErrorRes != null -> {
        GuidanceMessage(stringResource(state.searchErrorRes), GuidanceTestTags.SEARCH_ERROR, true)
        DisplayPatientButton(
            buttonHeight = PATIENT_BUTTON_HEIGHT_SMALL,
            outlined = true,
            text = stringResource(R.string.guidanceTryAgain),
            textStyle = MaterialTheme.typography.titleLarge,
            onClick = onSearch,
            testTag = GuidanceTestTags.SEARCH_RETRY,
        )
      }
      state.noSearchResults ->
          GuidanceMessage(
              stringResource(R.string.guidanceNoSearchResults),
              GuidanceTestTags.NO_SEARCH_RESULTS,
          )
      state.searchResults.isNotEmpty() ->
          GuidancePlacesCard(
              places = state.searchResults,
              areSearchResults = true,
              onChoose = onChoose,
          )
    }
    Text(
        text = stringResource(R.string.guidanceYourPlaces),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = PATIENT_PADDING_SMALL),
    )
    if (state.isLoadingDestinations) {
      CircularProgressIndicator(
          modifier =
              Modifier.align(Alignment.CenterHorizontally)
                  .testTag(GuidanceTestTags.DESTINATIONS_LOADING)
      )
    } else if (state.destinations.isEmpty()) {
      GuidanceMessage(
          stringResource(R.string.guidanceNoDestinations),
          GuidanceTestTags.NO_DESTINATIONS,
      )
    }
    // Each kind of place under its heading. A kind without places has no heading: there is nothing
    // under it to choose. The memories scroll inside their card past MEMORY_ROWS_SHOWN of them.
    LISTED_DESTINATION_KINDS.forEach { kind ->
      val places = state.destinations.filter { it.kind == kind }
      if (places.isEmpty()) return@forEach
      Column(
          modifier = Modifier.testTag(GuidanceTestTags.group(kind)),
          verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_MINI),
      ) {
        Text(
            text = stringResource(GROUP_HEADINGS.getValue(kind)),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        if (kind == GuidanceDestinationKind.MEMORY) {
          GuidanceMemoriesCard(places, onChoose)
        } else {
          GuidancePlacesCard(
              modifier = Modifier.testTag(GuidanceTestTags.groupPlaces(kind)),
              places = places,
              onChoose = onChoose,
          )
        }
      }
    }
  }
}

/**
 * How tall the first [rowsShown] rows of a card are, dividers included: the whole rows, then that
 * part of the next one.
 *
 * @param rowHeights the heights of the rows, in the order shown.
 * @param rowsShown how many rows show, a part of a row included.
 * @return the height, or null when there aren't more rows than the whole ones: they all fit.
 */
internal fun shownRowsHeight(
    rowHeights: List<Dp> = emptyList(),
    rowsShown: Float = MEMORY_ROWS_SHOWN,
): Dp? {
  val wholeRows = rowsShown.toInt()
  if (rowHeights.size <= wholeRows) return null
  val wholeRowsHeight = rowHeights.take(wholeRows).fold(0.dp) { sum, height -> sum + height }
  // A divider comes before every row but the first, the part-shown one included: one per whole row
  val dividersHeight = DIVIDER_THICKNESS * wholeRows
  val partRowHeight = rowHeights[wholeRows] * (rowsShown - wholeRows)
  return wholeRowsHeight + dividersHeight + partRowHeight
}

/**
 * How tall a row of [GuidancePlacesCard] is with its name on one line: its icon box or its name and
 * kind together, whichever is taller, so the guess follows the patient's text size.
 */
@Composable
private fun oneLineRowHeight(): Dp {
  val typography = MaterialTheme.typography
  val text =
      with(LocalDensity.current) {
        typography.titleLarge.lineHeight.toDp() + typography.bodyLarge.lineHeight.toDp()
      }
  return maxOf(GUIDANCE_PLACE_ICON_SIZE, text) + GUIDANCE_PLACE_ROW_PADDING * 2
}

/**
 * The memories' card, which scrolls inside its frame past [MEMORY_ROWS_SHOWN] rows: the half row
 * shows there are more. The rows that set its height are measured as laid out, so a name on two
 * lines still leaves a half row at the bottom; until then each is guessed at one line. The rows
 * below don't change the height, so they aren't kept.
 *
 * @param memories the memory places, in the order shown.
 * @param onChoose called with the place the patient tapped.
 */
@Composable
private fun GuidanceMemoriesCard(
    memories: List<GuidanceDestination> = emptyList(),
    onChoose: (GuidanceDestination) -> Unit = {},
) {
  // The whole rows and the part-shown one
  val rowsSettingHeight = MEMORY_ROWS_SHOWN.toInt() + 1
  val rowHeights = remember { mutableStateMapOf<Int, Dp>() }
  val guess = oneLineRowHeight()
  val maxHeight =
      shownRowsHeight(memories.indices.take(rowsSettingHeight).map { rowHeights[it] ?: guess })
  // Few enough to all fit: nothing to scroll, and an unbounded scroll would not lay out
  val scroll =
      if (maxHeight == null) {
        Modifier
      } else {
        Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())
      }
  GuidancePlacesCard(
      modifier = scroll.testTag(GuidanceTestTags.groupPlaces(GuidanceDestinationKind.MEMORY)),
      places = memories,
      onChoose = onChoose,
      // Each write recomposes the card, so only the rows that set its height are kept
      onRowHeight = { index, height -> if (index < rowsSettingHeight) rowHeights[index] = height },
  )
}

/**
 * A card of places, one row each to tap to choose it: its icon in a yellow box, its name, and under
 * it the kind of place. An appointment also says when it starts ("Event at 10:00"), which tells
 * today's appointments apart, with its day when it started before today. Search results show their
 * address under their name instead, which tells apart places of the same name ("Migros"): they are
 * all of the same kind.
 *
 * @param modifier for the rows inside the card's frame, which stays put when they scroll.
 * @param places the places, in the order shown.
 * @param areSearchResults whether [places] were found by the address search.
 * @param onChoose called with the place the patient tapped.
 * @param onRowHeight called with each row's index and height, padding included, as laid out.
 */
@Composable
private fun GuidancePlacesCard(
    modifier: Modifier = Modifier,
    places: List<GuidanceDestination> = emptyList(),
    areSearchResults: Boolean = false,
    onChoose: (GuidanceDestination) -> Unit = {},
    onRowHeight: (Int, Dp) -> Unit = { _, _ -> },
) {
  val density = LocalDensity.current
  val locale = LocalConfiguration.current.locales[0]
  Card(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(ROUND_CORNER),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      elevation = CardDefaults.cardElevation(defaultElevation = PATIENT_PADDING_MINI),
  ) {
    Column(modifier = modifier) {
      places.forEachIndexed { index, place ->
        if (index > 0) HorizontalDivider(thickness = DIVIDER_THICKNESS)
        val (icon, kindRes) = place.kind.iconAndLabel()
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .clickable(role = Role.Button) { onChoose(place) }
                    .onSizeChanged { onRowHeight(index, with(density) { it.height.toDp() }) }
                    .padding(GUIDANCE_PLACE_ROW_PADDING)
                    .testTag(GuidanceTestTags.destination(place)),
            horizontalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          GuidanceIconBox(
              if (areSearchResults) Icons.Outlined.LocationOn else icon,
              GUIDANCE_PLACE_ICON_SIZE,
              isTappable = true,
          )
          Column(modifier = Modifier.weight(WEIGHT_ONE)) {
            Text(text = place.name, style = MaterialTheme.typography.titleLarge)
            Text(
                text =
                    when {
                      areSearchResults -> place.address.orEmpty()
                      place.startTime != null ->
                          stringResource(
                              R.string.guidanceAppointmentAt,
                              appointmentTimeOnDayText(place.startTime, LocalDate.now(), locale),
                          )
                      else -> stringResource(kindRes)
                    },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

/** "Finding the way to …", while the position and then the route are found. */
@Composable
internal fun GuidanceLoading(destinationName: String = "") {
  Column(
      modifier = Modifier.fillMaxWidth().testTag(GuidanceTestTags.LOADING),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
  ) {
    CircularProgressIndicator()
    GuidanceMessage(stringResource(R.string.guidanceLoading, destinationName))
  }
}

/**
 * What to do next, in very large text with its arrow. While the guidance is paused, why it is takes
 * the step's place, in a grey box so it doesn't look like a button: an old step would send the
 * patient the wrong way.
 *
 * @param modifier where the card goes, over the map.
 * @param guiding the guidance going on.
 */
@Composable
internal fun GuidanceStepCard(
    modifier: Modifier = Modifier,
    guiding: GuidancePhase.Guiding = GuidancePhase.Guiding(emptyDestination, emptyRoute),
) {
  Card(
      modifier = modifier.fillMaxWidth().testTag(GuidanceTestTags.STEP),
      shape = RoundedCornerShape(ROUND_CORNER),
      colors =
          CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface,
          ),
      elevation = CardDefaults.cardElevation(defaultElevation = PATIENT_PADDING_MINI),
  ) {
    Row(
        modifier = Modifier.padding(PATIENT_PADDING_SMALL),
        horizontalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      val pause = guiding.pause()
      if (pause == null) {
        GuidanceIconBox(guiding.nextManeuver.icon())
        Text(
            text = guiding.stepText(),
            modifier = Modifier.weight(WEIGHT_ONE),
            style = MaterialTheme.typography.headlineLarge,
        )
      } else {
        val (textRes, icon) = pause
        GuidanceIconBox(icon)
        Text(
            text = stringResource(textRes),
            modifier = Modifier.weight(WEIGHT_ONE).testTag(GuidanceTestTags.STEP_STATUS),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

/**
 * The route as a line on the map, with the destination's pin and the patient's dot. The camera
 * starts at the route's start and follows [position] as the patient walks, keeping the zoom they
 * chose.
 *
 * The map is shown with a route already there, when guidance starts: the camera only starts at the
 * route if it has one the first time the map is drawn.
 *
 * @param modifier the map's size and place.
 * @param route the route to draw; null once guidance stopped, so no line, pin or dot.
 * @param position the patient's last position, which the camera follows; null before the first.
 * @param contentPadding the space the step card and the Stop button cover, kept clear of the
 *   patient's dot and Google's zoom buttons.
 */
@Composable
internal fun GuidanceRouteMap(
    modifier: Modifier = Modifier,
    route: Route? = null,
    position: RoutePoint? = null,
    contentPadding: PaddingValues = PaddingValues(),
) {
  val start = route?.points?.firstOrNull() ?: route?.destination
  val cameraPositionState = rememberCameraPositionState {
    start?.let { this.position = CameraPosition.fromLatLngZoom(it.toLatLng(), GUIDANCE_MAP_ZOOM) }
  }
  // Set, not animated: CameraUpdateFactory only works once the map has loaded, and the first
  // position can come before. The zoom the patient chose is kept
  LaunchedEffect(position) {
    position?.let {
      cameraPositionState.position =
          CameraPosition.fromLatLngZoom(it.toLatLng(), cameraPositionState.position.zoom)
    }
  }
  GoogleMap(
      modifier = modifier,
      cameraPositionState = cameraPositionState,
      // Guiding means the location is allowed: without it, guidance stops with a problem
      properties = MapProperties(isMyLocationEnabled = route != null),
      uiSettings = MapUiSettings(zoomControlsEnabled = true, myLocationButtonEnabled = false),
      contentPadding = contentPadding,
  ) {
    route?.let {
      Polyline(
          points = it.points.map(RoutePoint::toLatLng),
          color = MaterialTheme.colorScheme.primary,
          width = GUIDANCE_ROUTE_WIDTH,
      )
      Marker(state = rememberUpdatedMarkerState(it.destination.toLatLng()))
    }
  }
}

/**
 * "You're there!" with the place's name, and a button to finish.
 *
 * @param destinationName the name of the place the patient is at.
 * @param onDone called by the Done button.
 */
@Composable
internal fun GuidanceArrived(destinationName: String = "", onDone: () -> Unit = {}) {
  Column(
      modifier = Modifier.fillMaxWidth().testTag(GuidanceTestTags.ARRIVED),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
  ) {
    GuidanceIconBox(Icons.Outlined.Flag)
    Text(
        text = stringResource(R.string.guidanceArrivedTitle),
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.primary,
    )
    GuidanceMessage(destinationName)
    DisplayPatientButton(
        text = stringResource(R.string.guidanceDone),
        onClick = onDone,
        testTag = GuidanceTestTags.DONE,
    )
  }
}

/**
 * Why the patient can't be guided, with one button to fix it and one to choose another place.
 *
 * @param problem what went wrong.
 * @param onAction called by the main button: ask for the location, or try again.
 * @param onChooseAnother called by the outlined button.
 */
@Composable
internal fun GuidanceProblemContent(
    problem: GuidanceProblem = GuidanceProblem.UNKNOWN,
    onAction: () -> Unit = {},
    onChooseAnother: () -> Unit = {},
) {
  Column(
      modifier = Modifier.fillMaxWidth().testTag(GuidanceTestTags.PROBLEM),
      verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
  ) {
    GuidanceMessage(stringResource(problem.messageRes))
    val actionRes =
        if (problem == GuidanceProblem.NO_PERMISSION) R.string.guidanceAllowLocation
        else R.string.guidanceTryAgain
    DisplayPatientButton(
        text = stringResource(actionRes),
        onClick = onAction,
        testTag = GuidanceTestTags.PROBLEM_ACTION,
    )
    DisplayPatientButton(
        outlined = true,
        text = stringResource(R.string.guidanceChooseAnother),
        onClick = onChooseAnother,
        testTag = GuidanceTestTags.CHOOSE_ANOTHER,
    )
  }
}

/** A centered message in large text; in the error color when [isWarning]. */
@Composable
@NonRestartableComposable
private fun GuidanceMessage(text: String = "", testTag: String = "", isWarning: Boolean = false) {
  Text(
      text = text,
      modifier = Modifier.fillMaxWidth().testTag(testTag),
      style = MaterialTheme.typography.bodyLarge,
      color =
          if (isWarning) MaterialTheme.colorScheme.error
          else MaterialTheme.colorScheme.onBackground,
      textAlign = TextAlign.Center,
  )
}

/**
 * An icon in a box, grey so it doesn't look like one of the buttons, or in the button color when
 * [isTappable]. Decorative: the text next to it says the same.
 *
 * @param icon the icon in the box.
 * @param boxSize how wide and tall the box is.
 * @param isTappable whether the row around the box can be tapped, like a place to choose.
 */
@Composable
@NonRestartableComposable
private fun GuidanceIconBox(
    icon: ImageVector = Icons.Outlined.Flag,
    boxSize: Dp = SURFACE_BIG,
    isTappable: Boolean = false,
) {
  Box(
      modifier =
          Modifier.size(boxSize)
              .background(
                  if (isTappable) MaterialTheme.colorScheme.tertiary
                  else MaterialTheme.colorScheme.tertiaryContainer,
                  RoundedCornerShape(ROUND_CORNER),
              ),
      contentAlignment = Alignment.Center,
  ) {
    Icon(
        icon,
        contentDescription = null,
        modifier = Modifier.size(boxSize * ICON_IN_BOX),
        tint = MaterialTheme.colorScheme.onTertiary,
    )
  }
}

/**
 * Why the guidance is paused, with its icon; null while it goes on. The location being off comes
 * first: without it, being off the route or finding a new one can't be known.
 */
private fun GuidancePhase.Guiding.pause(): Pair<Int, ImageVector>? =
    when {
      isLocationOff -> R.string.guidanceLocationOff to Icons.Outlined.LocationOff
      isFindingNewRoute -> R.string.guidanceFindingNewRoute to Icons.Outlined.Sync
      isOffRoute -> R.string.guidanceOffRoute to Icons.Outlined.WrongLocation
      else -> null
    }

/** What to do next, with the distance: "Turn left in 50 m", or "Pharmacy is in 20 m". */
@Composable
private fun GuidancePhase.Guiding.stepText(): String {
  val meters = metersToNextManeuver
  return when (nextManeuver) {
    null -> stringResource(R.string.guidanceStepDestination, destination.name, meters)
    Maneuver.DEPART,
    Maneuver.STRAIGHT -> stringResource(R.string.guidanceStepStraight, meters)
    Maneuver.SLIGHT_LEFT -> stringResource(R.string.guidanceStepSlightLeft, meters)
    Maneuver.LEFT -> stringResource(R.string.guidanceStepLeft, meters)
    Maneuver.SHARP_LEFT -> stringResource(R.string.guidanceStepSharpLeft, meters)
    Maneuver.SLIGHT_RIGHT -> stringResource(R.string.guidanceStepSlightRight, meters)
    Maneuver.RIGHT -> stringResource(R.string.guidanceStepRight, meters)
    Maneuver.SHARP_RIGHT -> stringResource(R.string.guidanceStepSharpRight, meters)
    Maneuver.U_TURN -> stringResource(R.string.guidanceStepUTurn, meters)
    Maneuver.ROUNDABOUT -> stringResource(R.string.guidanceStepRoundabout, meters)
    Maneuver.UNKNOWN -> stringResource(R.string.guidanceStepKeepGoing, meters)
  }
}

/** The arrow for this maneuver; a flag when the destination comes next (null). */
@VisibleForTesting
internal fun Maneuver?.icon(): ImageVector =
    when (this) {
      null -> Icons.Outlined.Flag
      Maneuver.SLIGHT_LEFT -> Icons.Outlined.TurnSlightLeft
      Maneuver.LEFT -> Icons.Outlined.TurnLeft
      Maneuver.SHARP_LEFT -> Icons.Outlined.TurnSharpLeft
      Maneuver.SLIGHT_RIGHT -> Icons.Outlined.TurnSlightRight
      Maneuver.RIGHT -> Icons.Outlined.TurnRight
      Maneuver.SHARP_RIGHT -> Icons.Outlined.TurnSharpRight
      Maneuver.U_TURN -> Icons.Outlined.UTurnLeft
      Maneuver.ROUNDABOUT -> Icons.Outlined.RoundaboutRight
      Maneuver.DEPART,
      Maneuver.STRAIGHT,
      Maneuver.UNKNOWN -> Icons.Outlined.Straight
    }

/** The icon and the name, for screen readers, of where a destination comes from. */
private fun GuidanceDestinationKind.iconAndLabel(): Pair<ImageVector, Int> =
    when (this) {
      GuidanceDestinationKind.APPOINTMENT ->
          Icons.Outlined.Event to R.string.guidanceKindAppointment
      GuidanceDestinationKind.SAVED_PLACE ->
          Icons.Outlined.LocationOn to R.string.guidanceKindSavedPlace
      GuidanceDestinationKind.MEMORY -> Icons.Outlined.Photo to R.string.guidanceKindMemory
      GuidanceDestinationKind.SEARCH -> Icons.Outlined.Search to R.string.guidanceKindSearch
    }

/**
 * The heading of each kind in [LISTED_DESTINATION_KINDS]. Search results aren't listed there: they
 * have their own card, with no heading.
 */
private val GROUP_HEADINGS =
    mapOf(
        GuidanceDestinationKind.SAVED_PLACE to R.string.guidanceGroupSavedPlaces,
        GuidanceDestinationKind.APPOINTMENT to R.string.guidanceGroupAppointment,
        GuidanceDestinationKind.MEMORY to R.string.guidanceGroupMemories,
    )

private fun RoutePoint.toLatLng() = LatLng(lat, lng)

private const val PREVIEW_DOCTOR_HOUR = 10
private const val PREVIEW_PHYSIO_HOUR = 15

/** Sample places for the previews; the names are what a user would type. */
private val previewDestination = emptyDestination.copy(id = "pharmacy", name = "Pharmacy")
private val previewDestinations =
    listOf(
        previewDestination.copy(
            id = "doctor",
            name = "Dr. Martin",
            kind = GuidanceDestinationKind.APPOINTMENT,
            startTime = LocalDate.now().atTime(PREVIEW_DOCTOR_HOUR, 0),
        ),
        previewDestination.copy(
            id = "physio",
            name = "Physio",
            kind = GuidanceDestinationKind.APPOINTMENT,
            startTime = LocalDate.now().atTime(PREVIEW_PHYSIO_HOUR, 0),
        ),
        previewDestination,
        previewDestination.copy(
            id = "lake",
            name = "The lake",
            kind = GuidanceDestinationKind.MEMORY,
        ),
    )
private val previewChoosing =
    GuidanceUIState(
        destinations = previewDestinations,
        isLoadingDestinations = false,
        searchQuery = "EPFL",
        searchResults =
            listOf(
                previewDestination.copy(
                    name = "EPFL",
                    kind = GuidanceDestinationKind.SEARCH,
                    address = "EPFL, Lausanne",
                )
            ),
    )
private val previewGuiding =
    GuidancePhase.Guiding(
        previewDestination,
        emptyRoute,
        nextManeuver = Maneuver.LEFT,
        isOffRoute = true,
    )

/**
 * Preview of every part of the guidance screen, in light and dark mode. The map itself only shows
 * with Google Play services.
 */
@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun GuidanceUtilsPreview() {
  AmberAppTheme {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
    ) {
      GuidanceChoosing(previewChoosing)
      GuidanceStepCard(guiding = previewGuiding)
      GuidanceRouteMap(Modifier.fillMaxWidth().height(SURFACE_BIG))
      GuidanceLoading(previewDestination.name)
      GuidanceArrived(previewDestination.name)
      GuidanceProblemContent(GuidanceProblem.NO_PERMISSION)
    }
  }
}
