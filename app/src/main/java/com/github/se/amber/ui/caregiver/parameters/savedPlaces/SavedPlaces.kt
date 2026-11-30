// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.navigation.TopNavigationAction
import com.github.se.amber.ui.navigation.TopNavigationMenu
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.PADDING_BIG
import com.github.se.amber.ui.theme.PADDING_MEDIUM
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.DisplayInformation

/** Test tags of [SavedPlacesScreen]. */
object SavedPlacesTestTags {
  const val TITLE = "saved_places_title"
  const val LOADING = "saved_places_loading"
  const val ERROR = "saved_places_error"
  const val RETRY = "saved_places_retry"
  const val EMPTY = "saved_places_empty"
  const val LIST = "saved_places_list"
  const val FEED_LOST = "saved_places_feed_lost"

  fun placeRow(placeId: String) = "saved_places_row_$placeId"
}

/**
 * Read-only caregiver screen for the active circle's saved places.
 *
 * Layout follows
 * [com.github.se.amber.ui.caregiver.parameters.changeCareCircle.ChangeCareCircleScreen]: cancel top
 * bar, then Loading / BlockingError / Content. Add, rename and delete belong to a follow-up PR;
 * this screen only lists places and recovers a stopped feed with Retry.
 *
 * @param viewModel Provides [SavedPlacesUIState].
 * @param onBackClick Called when the top-bar back control is pressed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPlacesScreen(
    viewModel: SavedPlacesViewModel = viewModel(),
    onBackClick: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val resources = LocalResources.current

  LaunchedEffect(uiState) {
    val content = uiState as? SavedPlacesUIState.Content ?: return@LaunchedEffect
    content.errorMsgRes?.let { errorMsgRes ->
      Toast.makeText(context, resources.getString(errorMsgRes), Toast.LENGTH_SHORT).show()
      viewModel.clearErrorMsg()
    }
  }

  Scaffold(
      topBar = {
        TopAppBar(
            title = {
              Column(modifier = Modifier.fillMaxWidth().padding(CAREGIVER_PADDING_SMALL)) {
                TopNavigationMenu(
                    action = TopNavigationAction.CANCEL,
                    onBackClick = onBackClick,
                )
                DisplayCaregiverTitle(
                    modifier = Modifier.testTag(SavedPlacesTestTags.TITLE),
                    title = stringResource(R.string.savedPlacesTitle),
                )
              }
            }
        )
      }
  ) { paddingValues ->
    SavedPlacesBody(
        uiState = uiState,
        modifier = Modifier.padding(paddingValues),
        onRetry = viewModel::retry,
    )
  }
}

@Composable
internal fun SavedPlacesBody(
    uiState: SavedPlacesUIState,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
  when (uiState) {
    SavedPlacesUIState.Loading -> {
      Box(
          modifier = modifier.fillMaxSize().padding(horizontal = CAREGIVER_PADDING_MEDIUM),
          contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(
            modifier = Modifier.testTag(SavedPlacesTestTags.LOADING),
            color = MaterialTheme.colorScheme.primary,
        )
      }
    }
    is SavedPlacesUIState.BlockingError -> {
      Column(
          modifier =
              modifier
                  .fillMaxSize()
                  .padding(CAREGIVER_PADDING_MEDIUM)
                  .verticalScroll(rememberScrollState()),
          verticalArrangement =
              Arrangement.spacedBy(CAREGIVER_PADDING_SMALL, Alignment.CenterVertically),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
            text = stringResource(uiState.errorMsgRes),
            modifier = Modifier.testTag(SavedPlacesTestTags.ERROR),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        DisplayCaregiverButton(
            text = stringResource(R.string.savedPlacesRetry),
            onClick = onRetry,
            buttonTestTag = SavedPlacesTestTags.RETRY,
        )
      }
    }
    is SavedPlacesUIState.Content -> {
      Column(
          modifier =
              modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(
                      horizontal = CAREGIVER_PADDING_MEDIUM,
                      vertical = CAREGIVER_PADDING_BIG,
                  ),
          verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_BIG),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        if (uiState.feedLost) {
          Column(
              modifier = Modifier.fillMaxWidth().testTag(SavedPlacesTestTags.FEED_LOST),
              verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            DisplayInformation(
                sentences = listOf(stringResource(R.string.savedPlacesErrorStopped)),
                color = MaterialTheme.colorScheme.error,
            )
            DisplayCaregiverButton(
                text = stringResource(R.string.savedPlacesRetry),
                onClick = onRetry,
                buttonTestTag = SavedPlacesTestTags.RETRY,
            )
          }
        }

        if (uiState.places.isEmpty()) {
          Text(
              text = stringResource(R.string.savedPlacesEmpty),
              modifier = Modifier.testTag(SavedPlacesTestTags.EMPTY),
              color = MaterialTheme.colorScheme.onBackground,
              style = MaterialTheme.typography.bodyLarge,
              textAlign = TextAlign.Center,
          )
        } else {
          Column(
              modifier = Modifier.fillMaxWidth().testTag(SavedPlacesTestTags.LIST),
              verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
          ) {
            uiState.places.forEach { place -> SavedPlaceRow(place = place) }
          }
        }
      }
    }
  }
}

/**
 * One saved place row: circle [Icons.Outlined.Place] plus name and optional address.
 *
 * Visual style matches [com.github.se.amber.ui.caregiver.DisplayBoxWithIconText], without a click
 * action in this read-only PR.
 */
@Composable
private fun SavedPlaceRow(place: Place) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .border(
                  width = BORDER_THICKNESS,
                  color = MaterialTheme.colorScheme.tertiary,
                  shape = RoundedCornerShape(ROUND_CORNER),
              )
              .clip(RoundedCornerShape(ROUND_CORNER))
              .padding(PADDING_MEDIUM)
              .testTag(SavedPlacesTestTags.placeRow(place.id)),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(PADDING_BIG),
  ) {
    Box(
        modifier =
            Modifier.size(SURFACE_MEDIUM)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiary),
        contentAlignment = Alignment.Center,
    ) {
      Icon(
          imageVector = Icons.Outlined.Place,
          contentDescription = stringResource(R.string.savedPlacesPlaceIcon),
          tint = MaterialTheme.colorScheme.onTertiary,
      )
    }
    Column(modifier = Modifier.weight(WEIGHT_ONE)) {
      Text(
          text = place.name,
          color = MaterialTheme.colorScheme.onBackground,
          style = MaterialTheme.typography.bodyLarge,
      )
      val address = place.location.placeName.orEmpty()
      if (address.isNotBlank() && address != place.name) {
        Text(
            text = address,
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

private val previewPlaces =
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
        Place(
            id = "pharmacy",
            name = "Pharmacy",
            location = GeoLocation(lat = 46.51, lng = 6.62, placeName = "Place Bel-Air"),
        ),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedPlacesPreviewShell(
    uiState: SavedPlacesUIState,
    onBackClick: () -> Unit = {},
) {
  AmberAppTheme(dynamicColor = false) {
    Scaffold(
        topBar = {
          TopAppBar(
              title = {
                Column(modifier = Modifier.fillMaxWidth().padding(CAREGIVER_PADDING_SMALL)) {
                  TopNavigationMenu(
                      action = TopNavigationAction.CANCEL,
                      onBackClick = onBackClick,
                  )
                  DisplayCaregiverTitle(
                      modifier = Modifier.testTag(SavedPlacesTestTags.TITLE),
                      title = stringResource(R.string.savedPlacesTitle),
                  )
                }
              }
          )
        }
    ) { padding ->
      SavedPlacesBody(uiState = uiState, modifier = Modifier.padding(padding))
    }
  }
}

@Preview(name = "Saved places", showBackground = true, showSystemUi = true)
@Composable
internal fun SavedPlacesContentPreview() {
  SavedPlacesPreviewShell(SavedPlacesUIState.Content(places = previewPlaces))
}

@Preview(name = "Saved places empty", showBackground = true, showSystemUi = true)
@Composable
internal fun SavedPlacesEmptyPreview() {
  SavedPlacesPreviewShell(SavedPlacesUIState.Content(places = emptyList()))
}

@Preview(name = "Saved places loading", showBackground = true, showSystemUi = true)
@Composable
internal fun SavedPlacesLoadingPreview() {
  SavedPlacesPreviewShell(SavedPlacesUIState.Loading)
}

@Preview(name = "Saved places error", showBackground = true, showSystemUi = true)
@Composable
internal fun SavedPlacesErrorPreview() {
  SavedPlacesPreviewShell(SavedPlacesUIState.BlockingError(R.string.savedPlacesErrorLoad))
}

@Preview(name = "Saved places feed lost", showBackground = true, showSystemUi = true)
@Composable
internal fun SavedPlacesFeedLostPreview() {
  SavedPlacesPreviewShell(SavedPlacesUIState.Content(places = previewPlaces, feedLost = true))
}
