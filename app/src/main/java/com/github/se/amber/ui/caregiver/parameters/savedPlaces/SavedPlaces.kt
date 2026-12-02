// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.savedPlaces

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MyLocation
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverIconButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.caregiver.DisplayTextField
import com.github.se.amber.ui.caregiver.upload.media.DisplayPlaceSuggestion
import com.github.se.amber.ui.navigation.TopNavigationAction
import com.github.se.amber.ui.navigation.TopNavigationMenu
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.MAX_CHAR_NAME
import com.github.se.amber.ui.theme.MAX_CHAR_PLACE_SEARCH
import com.github.se.amber.ui.theme.MIN_PLACE_QUERY_LENGTH
import com.github.se.amber.ui.theme.PADDING_BIG
import com.github.se.amber.ui.theme.PADDING_MEDIUM
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialog

/** Test tags of Saved Places screen and dialogs. */
object SavedPlacesTestTags {
  const val TITLE = "saved_places_title"
  const val LOADING = "saved_places_loading"
  const val ERROR = "saved_places_error"
  const val RETRY = "saved_places_retry"
  const val EMPTY = "saved_places_empty"
  const val LIST = "saved_places_list"
  const val FEED_LOST = "saved_places_feed_lost"
  const val ADD_BUTTON = "saved_places_add_button"
  const val ADD_DIALOG = "saved_places_add_dialog"
  const val ADD_NAME = "saved_places_add_name"
  const val ADD_ADDRESS = "saved_places_add_address"
  const val ADD_ADDRESS_HINT = "saved_places_add_address_hint"
  const val ADD_USE_HERE = "saved_places_add_use_here"
  const val ADD_HERE_STATUS = "saved_places_add_here_status"
  const val ADD_SUGGESTION = "saved_places_add_suggestion"
  const val ADD_SAVE = "saved_places_add_save"
  const val ADD_CLOSE = "saved_places_add_close"
  const val RENAME_DIALOG = "saved_places_rename_dialog"
  const val RENAME_NAME = "saved_places_rename_name"
  const val RENAME_SAVE = "saved_places_rename_save"
  const val RENAME_CLOSE = "saved_places_rename_close"
  const val DELETE_DIALOG = "saved_places_delete_dialog"
  const val DELETE_CONFIRM = "saved_places_delete_confirm"
  const val DELETE_CLOSE = "saved_places_delete_close"

  fun placeRow(placeId: String = "") = "saved_places_row_$placeId"

  fun renameButton(placeId: String) = "saved_places_rename_$placeId"

  fun deleteButton(placeId: String) = "saved_places_delete_$placeId"

  fun suggestion(index: Int) = "saved_places_suggestion_$index"
}

/**
 * Caregiver screen for the active circle's saved places.
 *
 * Layout follows
 * [com.github.se.amber.ui.caregiver.parameters.changeCareCircle.ChangeCareCircleScreen]: cancel top
 * bar, then Loading / BlockingError / Content. Caregivers can add a place (address search or
 * current position), rename, or delete; when [SavedPlacesUIState.Content.feedLost] is true those
 * edits stay disabled until Retry restores a live list.
 *
 * @param viewModel Provides [SavedPlacesUIState].
 * @param onBackClick Called when the top-bar back control is pressed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPlacesScreen(viewModel: SavedPlacesViewModel = viewModel(), onBackClick: () -> Unit = {}) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val resources = LocalResources.current
  var showAddDialog by rememberSaveable { mutableStateOf(false) }
  var addName by rememberSaveable { mutableStateOf("") }
  var addQuery by rememberSaveable { mutableStateOf("") }
  var pickedLocation by remember { mutableStateOf<GeoLocation?>(null) }
  var renamingPlace by remember { mutableStateOf<Place?>(null) }
  var renameName by rememberSaveable { mutableStateOf("") }
  var deletingPlace by remember { mutableStateOf<Place?>(null) }
  val permissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (it.values.any { granted -> granted }) viewModel.locateHere()
      }

  LaunchedEffect(uiState) {
    val content = uiState as? SavedPlacesUIState.Content ?: return@LaunchedEffect
    content.errorMsgRes?.let { errorMsgRes ->
      Toast.makeText(context, resources.getString(errorMsgRes), Toast.LENGTH_SHORT).show()
      viewModel.clearErrorMsg()
    }
  }
  val content = uiState as? SavedPlacesUIState.Content
  val canEdit = content?.feedLost == false
  fun closeAddDialog() {
    showAddDialog = false
    addName = ""
    addQuery = ""
    pickedLocation = null
    viewModel.closeForm()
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
    val contentModifier = Modifier.padding(paddingValues)
    // Local copy so `when` can smart-cast the delegated uiState.
    when (val state = uiState) {
      SavedPlacesUIState.Loading -> {
        Box(
            modifier = contentModifier.fillMaxSize().padding(horizontal = CAREGIVER_PADDING_MEDIUM),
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
                contentModifier
                    .fillMaxSize()
                    .padding(CAREGIVER_PADDING_MEDIUM)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement =
                Arrangement.spacedBy(CAREGIVER_PADDING_SMALL, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
              text = stringResource(state.errorMsgRes),
              modifier = Modifier.testTag(SavedPlacesTestTags.ERROR),
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center,
          )
          DisplayCaregiverButton(
              text = stringResource(R.string.savedPlacesRetry),
              onClick = viewModel::retry,
              buttonTestTag = SavedPlacesTestTags.RETRY,
          )
        }
      }
      is SavedPlacesUIState.Content -> {
        Column(
            modifier =
                contentModifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = CAREGIVER_PADDING_MEDIUM,
                        vertical = CAREGIVER_PADDING_BIG,
                    ),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_BIG),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          DisplayCaregiverButton(
              text = stringResource(R.string.savedPlacesAddButton),
              onClick = { showAddDialog = true },
              enabled = !state.feedLost,
              buttonTestTag = SavedPlacesTestTags.ADD_BUTTON,
          )
          if (state.feedLost) {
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
                  onClick = viewModel::retry,
                  buttonTestTag = SavedPlacesTestTags.RETRY,
              )
            }
          }

          if (state.places.isEmpty()) {
            DisplayInformation(
                modifier = Modifier.testTag(SavedPlacesTestTags.EMPTY),
                sentences = listOf(stringResource(R.string.savedPlacesEmpty)),
            )
          } else {
            Column(
                modifier = Modifier.fillMaxWidth().testTag(SavedPlacesTestTags.LIST),
                verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
            ) {
              state.places.forEach { place ->
                SavedPlaceRow(
                    place = place,
                    actionsEnabled = !state.feedLost,
                    onRenameClick = {
                      renamingPlace = place
                      renameName = place.name
                    },
                    onDeleteClick = { deletingPlace = place },
                )
              }
            }
          }
        }
      }
    }
  }
  if (showAddDialog && content != null) {
    AddSavedPlaceDialog(
        name = addName,
        query = addQuery,
        suggestions = content.searchResults,
        isSearching = content.isSearching,
        hereState = content.here,
        canSave =
            canEdit &&
                addName.trim().isNotBlank() &&
                selectedLocationToSave(pickedLocation, content.here) != null,
        onNameChange = { addName = it },
        onQueryChange = { query ->
          addQuery = query
          pickedLocation = null
          // Typing means the GPS pick is no longer the place to save.
          viewModel.clearHere()
          viewModel.searchAddress(query)
        },
        onSuggestionClick = { location ->
          pickedLocation = location
          addQuery = location.placeName.orEmpty()
          viewModel.clearHere()
          // Drop the list once a suggestion is chosen.
          viewModel.searchAddress("")
        },
        onLocateHereClick = {
          pickedLocation = null
          addQuery = ""
          viewModel.searchAddress("")
          if (content.here == HereState.NoPermission) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            )
          } else {
            viewModel.locateHere()
          }
        },
        onDismiss = { closeAddDialog() },
        onSave = {
          selectedLocationToSave(pickedLocation, content.here)?.let { location ->
            viewModel.addPlace(addName.trim(), location)
            closeAddDialog()
          }
        },
    )
  }
  val placeToRename = renamingPlace
  if (placeToRename != null) {
    RenameSavedPlaceDialog(
        value = renameName,
        canSave =
            canEdit && renameName.trim().isNotBlank() && renameName.trim() != placeToRename.name,
        onValueChange = { renameName = it },
        onDismiss = { renamingPlace = null },
        onSave = {
          viewModel.renamePlace(placeToRename, renameName.trim())
          renamingPlace = null
        },
    )
  }
  val placeToDelete = deletingPlace
  if (placeToDelete != null) {
    DeleteSavedPlaceDialog(
        placeName = placeToDelete.name,
        onDismiss = { deletingPlace = null },
        onConfirm = {
          viewModel.deletePlace(placeToDelete.id)
          deletingPlace = null
        },
    )
  }
}

/**
 * One saved place row: circle [Icons.Outlined.Place] plus name and optional address.
 *
 * Visual style matches [com.github.se.amber.ui.caregiver.DisplayBoxWithIconText].
 */
@Composable
private fun SavedPlaceRow(
    place: Place = Place(),
    actionsEnabled: Boolean = true,
    onRenameClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
) {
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
    Column(
        verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
        horizontalAlignment = Alignment.End,
    ) {
      DisplayCaregiverIconButton(
          icon = Icons.Outlined.Edit,
          description = stringResource(R.string.savedPlacesRename),
          enabled = actionsEnabled,
          onClick = onRenameClick,
          testTag = SavedPlacesTestTags.renameButton(place.id),
      )
      DisplayCaregiverIconButton(
          icon = Icons.Outlined.Delete,
          description = stringResource(R.string.savedPlacesDelete),
          enabled = actionsEnabled,
          onClick = onDeleteClick,
          testTag = SavedPlacesTestTags.deleteButton(place.id),
      )
    }
  }
}

@Composable
private fun AddSavedPlaceDialog(
    name: String = "",
    query: String = "",
    suggestions: List<GeoLocation> = emptyList(),
    isSearching: Boolean = false,
    hereState: HereState = HereState.Idle,
    canSave: Boolean = false,
    onNameChange: (String) -> Unit = {},
    onQueryChange: (String) -> Unit = {},
    onSuggestionClick: (GeoLocation) -> Unit = {},
    onLocateHereClick: () -> Unit = {},
    onDismiss: () -> Unit = {},
    onSave: () -> Unit = {},
) {
  PopupDialog(
      title = stringResource(R.string.savedPlacesAddTitle),
      onDismiss = onDismiss,
      actionText = stringResource(R.string.savedPlacesSave),
      onAction = onSave,
      actionEnabled = canSave,
      dialogTestTag = SavedPlacesTestTags.ADD_DIALOG,
      dismissTestTag = SavedPlacesTestTags.ADD_CLOSE,
      actionTestTag = SavedPlacesTestTags.ADD_SAVE,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL)) {
      Box(modifier = Modifier.testTag(SavedPlacesTestTags.ADD_NAME)) {
        DisplayTextField(
            value = name,
            onValueChange = onNameChange,
            label = stringResource(R.string.savedPlacesNameLabel),
            maxChar = MAX_CHAR_NAME,
            singleLine = true,
        )
      }
      Box(modifier = Modifier.testTag(SavedPlacesTestTags.ADD_ADDRESS)) {
        DisplayTextField(
            value = query,
            onValueChange = onQueryChange,
            label = stringResource(R.string.savedPlacesAddressLabel),
            placeholder = stringResource(R.string.savedPlacesAddressPlaceholder),
            maxChar = MAX_CHAR_PLACE_SEARCH,
            singleLine = true,
        )
      }
      Text(
          text = stringResource(R.string.savedPlacesAddressHint),
          modifier = Modifier.testTag(SavedPlacesTestTags.ADD_ADDRESS_HINT),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
      )
      DisplayCaregiverButton(
          modifier = Modifier.align(Alignment.CenterHorizontally),
          text = stringResource(R.string.savedPlacesUseHere),
          icon = Icons.Outlined.MyLocation,
          description = stringResource(R.string.savedPlacesUseHere),
          onClick = onLocateHereClick,
          buttonTestTag = SavedPlacesTestTags.ADD_USE_HERE,
      )
      when (hereState) {
        HereState.Idle -> Unit
        HereState.Locating ->
            Text(
                text = stringResource(R.string.savedPlacesHereLocating),
                modifier = Modifier.testTag(SavedPlacesTestTags.ADD_HERE_STATUS),
                style = MaterialTheme.typography.bodySmall,
            )
        is HereState.Found ->
            Text(
                text = stringResource(R.string.savedPlacesHereFound),
                modifier = Modifier.testTag(SavedPlacesTestTags.ADD_HERE_STATUS),
                style = MaterialTheme.typography.bodySmall,
            )
        HereState.NoPermission ->
            Text(
                text = stringResource(R.string.savedPlacesHereNoPermission),
                modifier = Modifier.testTag(SavedPlacesTestTags.ADD_HERE_STATUS),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        HereState.LocationOff ->
            Text(
                text = stringResource(R.string.savedPlacesHereLocationOff),
                modifier = Modifier.testTag(SavedPlacesTestTags.ADD_HERE_STATUS),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        HereState.NotFound ->
            Text(
                text = stringResource(R.string.savedPlacesHereNotFound),
                modifier = Modifier.testTag(SavedPlacesTestTags.ADD_HERE_STATUS),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
      }
      if (query.isNotBlank()) {
        when {
          query.length < MIN_PLACE_QUERY_LENGTH ->
              Text(
                  text =
                      pluralStringResource(
                          R.plurals.savedPlacesSearchTooShort,
                          MIN_PLACE_QUERY_LENGTH,
                          MIN_PLACE_QUERY_LENGTH,
                      ),
                  style = MaterialTheme.typography.bodySmall,
              )
          isSearching ->
              Text(
                  text = stringResource(R.string.locationSearching),
                  style = MaterialTheme.typography.bodySmall,
              )
          suggestions.isEmpty() ->
              Text(
                  text = stringResource(R.string.locationNoPlaceFound),
                  style = MaterialTheme.typography.bodySmall,
              )
          else ->
              Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL)) {
                suggestions.forEachIndexed { index, place ->
                  Box(modifier = Modifier.testTag(SavedPlacesTestTags.suggestion(index))) {
                    DisplayPlaceSuggestion(
                        place = place,
                        onClick = { onSuggestionClick(place) },
                    )
                  }
                }
              }
        }
      }
    }
  }
}

@Composable
private fun RenameSavedPlaceDialog(
    value: String = "",
    canSave: Boolean = false,
    onValueChange: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
    onSave: () -> Unit = {},
) {
  PopupDialog(
      title = stringResource(R.string.savedPlacesRenameTitle),
      onDismiss = onDismiss,
      actionText = stringResource(R.string.savedPlacesSave),
      onAction = onSave,
      actionEnabled = canSave,
      dialogTestTag = SavedPlacesTestTags.RENAME_DIALOG,
      dismissTestTag = SavedPlacesTestTags.RENAME_CLOSE,
      actionTestTag = SavedPlacesTestTags.RENAME_SAVE,
  ) {
    Box(modifier = Modifier.testTag(SavedPlacesTestTags.RENAME_NAME)) {
      DisplayTextField(
          value = value,
          onValueChange = onValueChange,
          label = stringResource(R.string.savedPlacesNameLabel),
          maxChar = MAX_CHAR_NAME,
          singleLine = true,
      )
    }
  }
}

@Composable
private fun DeleteSavedPlaceDialog(
    placeName: String = "",
    onDismiss: () -> Unit = {},
    onConfirm: () -> Unit = {},
) {
  PopupDialog(
      title = stringResource(R.string.savedPlacesDeleteTitle),
      onDismiss = onDismiss,
      actionText = stringResource(R.string.savedPlacesDelete),
      onAction = onConfirm,
      actionEnabled = true,
      dialogTestTag = SavedPlacesTestTags.DELETE_DIALOG,
      dismissTestTag = SavedPlacesTestTags.DELETE_CLOSE,
      actionTestTag = SavedPlacesTestTags.DELETE_CONFIRM,
  ) {
    Text(
        text = stringResource(R.string.savedPlacesDeleteMessage, placeName),
        style = MaterialTheme.typography.bodyMedium,
    )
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
    )

@Preview(showBackground = true)
@Composable
private fun SavedPlacesScreenPreview() {
  val previewViewModel = remember {
    SavedPlacesViewModel(initialState = SavedPlacesUIState.Content(places = previewPlaces))
  }
  AmberAppTheme(dynamicColor = false) { SavedPlacesScreen(viewModel = previewViewModel) }
}

@Preview(showBackground = true)
@Composable
private fun SavedPlacesEmptyScreenPreview() {
  val previewViewModel = remember {
    SavedPlacesViewModel(initialState = SavedPlacesUIState.Content(places = emptyList()))
  }
  AmberAppTheme(dynamicColor = false) { SavedPlacesScreen(viewModel = previewViewModel) }
}

@Preview(showBackground = true)
@Composable
private fun SavedPlacesFeedLostScreenPreview() {
  val previewViewModel = remember {
    SavedPlacesViewModel(
        initialState = SavedPlacesUIState.Content(places = previewPlaces, feedLost = true)
    )
  }
  AmberAppTheme(dynamicColor = false) { SavedPlacesScreen(viewModel = previewViewModel) }
}
