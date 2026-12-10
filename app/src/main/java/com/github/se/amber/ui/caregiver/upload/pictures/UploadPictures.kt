// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.pictures

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.github.se.amber.R
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconText
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayTextField
import com.github.se.amber.ui.caregiver.upload.media.AddPersonDialog
import com.github.se.amber.ui.caregiver.upload.media.DisplayLocation
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolved
import com.github.se.amber.ui.caregiver.upload.media.MediaEvent
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags.SELECT_DATE
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags.UPLOAD_BUTTON
import com.github.se.amber.ui.media.CameraConsentDialog
import com.github.se.amber.ui.media.CameraSettingsDialog
import com.github.se.amber.ui.media.rememberCameraActions
import com.github.se.amber.ui.navigation.CancelTopBar
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.HALF
import com.github.se.amber.ui.theme.MAX_CHAR_DESCRIPTION
import com.github.se.amber.ui.theme.MAX_LINE_DESCRIPTION
import com.github.se.amber.ui.theme.ROUND_CORNER
import com.github.se.amber.ui.theme.TEXT_FIELD_BIG
import com.github.se.amber.ui.theme.UPLOAD_PICTURE_PREVIEW_MIN_HEIGHT
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialogForErrors
import com.github.se.amber.ui.utils.androidWillAskPermission
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.clearPermissionAsked
import com.github.se.amber.ui.utils.openAppSettings
import com.github.se.amber.ui.utils.picker.DisplayScrollableDatePicker
import com.github.se.amber.ui.utils.rememberPermissionAnswer
import java.io.File
import java.time.LocalDate

/** Test tags used by the caregiver Upload Picture components. */
object UploadPictureScreenTestTags {
  const val TITLE = "upload_picture_title"
  const val TAKE_PICTURE = "upload_picture_take"
  const val SELECT_PICTURE = "upload_picture_select"
  const val PICTURE_SELECTED = "upload_picture_selected"
  const val PICTURE_FRAME = "upload_picture_frame"
  const val REPLACE_INFO = "upload_picture_replace_info"
  const val DESCRIPTION = "upload_picture_description"

  const val SELECT_DATE = "upload_picture_selected_date"
  const val UPLOAD_BUTTON = "upload_picture_button"
}

/**
 * Displays the picture upload screen.
 *
 * @param viewModel The view model that manages the screen state and actions.
 * @param onUpload The callback invoked after the upload action is requested.
 * @param goBack The callback invoked when the user cancels the upload.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadPictureScreen(
    viewModel: UploadPictureViewModel = viewModel(factory = UploadPictureViewModel.Factory),
    onUpload: () -> Unit = {},
    goBack: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val options by viewModel.involvedOptions.collectAsStateWithLifecycle()
  val placeOptions by viewModel.placeOptions.collectAsStateWithLifecycle()
  val hasPicture = uiState.pictureFile != null
  // Configuration-aware resources, so the texts follow the app language
  val resources = LocalResources.current
  val context = LocalContext.current
  val activity = LocalActivity.current

  val galleryLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.selectPicture(it.toString()) }
      }
  val camera =
      rememberCameraActions(
          onPictureCaptured = viewModel::onPictureCaptured,
          onCaptureCancelled = viewModel::onCaptureCancelled,
          onCameraUnavailable = viewModel::onCameraUnavailable,
      )
  // The camera opens only once CAMERA is allowed. Before Android's popup, a popup explains why it
  // is needed. After two refusals Android stops asking: the ViewModel then opens a settings popup.
  val cameraPermissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        context.rememberPermissionAnswer(Manifest.permission.CAMERA, granted, activity)
        viewModel.onCameraPermissionResult(
            granted,
            context.androidWillAskPermission(Manifest.permission.CAMERA, activity),
        )
      }
  val onTakePictureClick = {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    if (granted) context.clearPermissionAsked(Manifest.permission.CAMERA)
    viewModel.onTakePictureClick(
        granted,
        context.androidWillAskPermission(Manifest.permission.CAMERA, activity),
    )
  }

  uiState.common.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = false,
    )
  }

  // The upload is over: leave the screen only once it really succeeded
  val currentOnUpload by rememberUpdatedState(onUpload)
  LaunchedEffect(Unit) {
    viewModel.events.collect { event ->
      when (event) {
        MediaEvent.Uploaded -> currentOnUpload()
      }
    }
  }
  LaunchedEffect(camera) { viewModel.cameraRequests.collect(camera.openCamera) }

  Scaffold(
      topBar = {
        CancelTopBar(
            title = stringResource(R.string.uploadPictureTitle),
            titleTestTag = UploadPictureScreenTestTags.TITLE,
            onBackClick = goBack,
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
                    .padding(CAREGIVER_PADDING_MEDIUM)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
        ) {
          // The picture buttons fill the width until a picture is picked, then share it with the
          // picture so the user sees which one will be uploaded
          // Once a picture is shown, the buttons grow so the picture beside them is big enough
          val pictureButtonModifier =
              if (hasPicture) {
                Modifier.heightIn(
                    min = (UPLOAD_PICTURE_PREVIEW_MIN_HEIGHT - CAREGIVER_PADDING_SMALL) * HALF
                )
              } else {
                Modifier
              }
          DisplayBesidePicture(picture = uiState.pictureFile) {
            // Display the "Take a new Picture with the camera"
            DisplayBoxWithIconText(
                modifier = pictureButtonModifier.testTag(UploadPictureScreenTestTags.TAKE_PICTURE),
                icon = Icons.Outlined.PhotoCamera,
                contentDescription = stringResource(R.string.uploadPictureIcon),
                text =
                    stringResource(
                        if (hasPicture) R.string.uploadPictureTakeAnother
                        else R.string.uploadPictureTake
                    ),
                onClick = onTakePictureClick,
                iconTextSpacing = CAREGIVER_PADDING_REGULAR,
            )

            // Display the "Choose a picture from the gallery"
            DisplayBoxWithIconText(
                modifier =
                    pictureButtonModifier.testTag(UploadPictureScreenTestTags.SELECT_PICTURE),
                icon = Icons.Outlined.Photo,
                contentDescription = stringResource(R.string.uploadPictureIcon),
                text =
                    stringResource(
                        if (hasPicture) R.string.uploadPictureChooseAnother
                        else R.string.uploadPictureChoose
                    ),
                onClick = {
                  galleryLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                  )
                },
                iconTextSpacing = CAREGIVER_PADDING_REGULAR,
            )
          }

          if (hasPicture) {
            DisplayInformation(
                modifier = Modifier.testTag(UploadPictureScreenTestTags.REPLACE_INFO),
                sentences = listOf(stringResource(R.string.uploadPictureReplaceInfo)),
            )
          }

          // Display the Description field
          DisplayTextField(
              modifier =
                  Modifier.height(TEXT_FIELD_BIG).testTag(UploadPictureScreenTestTags.DESCRIPTION),
              value = uiState.common.description,
              onValueChange = { viewModel.setDescription(it) },
              label = stringResource(R.string.uploadPictureDescriptionLabel),
              placeholder = stringResource(R.string.uploadPictureDescriptionPlaceholder),
              emptyErrorMessage = stringResource(R.string.uploadPictureDescriptionEmpty),
              maxLines = MAX_LINE_DESCRIPTION,
              maxChar = MAX_CHAR_DESCRIPTION,
          )

          DisplayWhoIsInvolved(
              options = options.mapValues { (_, label) -> label.asString(resources) },
              shownIds = uiState.common.shownIds,
              toggleShownId = viewModel::toggleShownId,
              onAddPerson = viewModel::onAddPerson,
          )

          DisplayLocation(
              savedPlaceNamesById = placeOptions,
              state = uiState.common.location,
              onSavedPlaceClick = viewModel::selectPlace,
              onQueryChange = viewModel::setPlaceQuery,
              onSuggestionClick = viewModel::selectPlace,
              onRetrySearch = viewModel::retryPlaceSearch,
          )

          DisplayScrollableDatePicker(
              modifier = Modifier.testTag(SELECT_DATE),
              initialDate = uiState.common.date ?: MemoryDate(LocalDate.now().year),
              onDateSelected = viewModel::setDate,
          )
        }
      },
      // Pinned below the form so it stays reachable however long the form grows
      bottomBar = {
        DisplayCaregiverButton(
            onClick = { viewModel.uploadMedia() },
            modifier =
                Modifier.navigationBarsPadding()
                    .padding(CAREGIVER_PADDING_MEDIUM)
                    .testTag(UPLOAD_BUTTON),
            enabled = uiState.canUpload,
            text =
                stringResource(
                    if (uiState.common.isUploading) R.string.uploadPictureUploading
                    else R.string.uploadPictureUpload
                ),
            widthPercentage = CAREGIVER_BUTTON_WIDTH_ENORMOUS,
        )
      },
  )

  AddPersonDialog(
      isOpen = uiState.common.isAddPersonOpen,
      isAddingPerson = uiState.common.isAddingPerson,
      canAddPerson = uiState.common.canAddPerson,
      firstName = uiState.common.personFirstName,
      lastName = uiState.common.personLastName,
      nickname = uiState.common.personNickname,
      firstNameError = uiState.common.personFirstNameError?.asString(resources),
      lastNameError = uiState.common.personLastNameError?.asString(resources),
      nicknameError = uiState.common.personNicknameError?.asString(resources),
      onFirstNameChange = viewModel::setPersonFirstName,
      onLastNameChange = viewModel::setPersonLastName,
      onNicknameChange = viewModel::setPersonNickname,
      onDismiss = viewModel::dismissAddPerson,
      onSave = viewModel::addPerson,
  )

  CameraConsentDialog(
      isOpen = uiState.isCameraConsentOpen,
      onDismiss = viewModel::dismissCameraConsent,
      onAction = {
        viewModel.dismissCameraConsent()
        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
      },
  )

  CameraSettingsDialog(
      isOpen = uiState.isCameraSettingsOpen,
      onDismiss = viewModel::dismissCameraSettings,
      onOpenSettings = {
        viewModel.dismissCameraSettings()
        context.openAppSettings()
      },
  )
}

/**
 * Displays [content] over the whole width, or on the left half when there is a [picture], which is
 * then shown on the right half.
 *
 * The content is measured first, at its real width, so it is always as tall as its text needs; the
 * picture is then given exactly that height. Measuring heights in advance (`IntrinsicSize`) would
 * assume the text fits on one line and cut it when it wraps.
 *
 * @param modifier The modifier applied to the layout.
 * @param picture The local picture file shown beside the content, or null to give the content the
 *   whole width.
 * @param content The content shown on the left. Its elements are stacked in a column, so the caller
 *   does not need to wrap them in one.
 */
@Composable
internal fun DisplayBesidePicture(
    modifier: Modifier = Modifier,
    picture: File? = null,
    content: @Composable () -> Unit = {},
) {
  val pictureContent: @Composable () -> Unit = {
    picture?.let { DisplaySelectedPicture(picture = it) }
  }
  // Stacked here, so the layout always has exactly one content to place, whatever the caller passes
  val stackedContent: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL)) { content() }
  }
  Layout(contents = listOf(stackedContent, pictureContent), modifier = modifier) {
      measurables,
      constraints ->
    val (contentMeasurables, pictureMeasurables) = measurables
    val width = constraints.maxWidth
    val gap =
        if (pictureMeasurables.isEmpty()) 0
        else CAREGIVER_PADDING_SMALL.roundToPx().coerceAtMost((width * HALF).toInt())
    val contentWidth = if (pictureMeasurables.isEmpty()) width else ((width - gap) * HALF).toInt()
    val contentPlaceable =
        contentMeasurables
            .single()
            .measure(
                constraints.copy(minWidth = contentWidth, maxWidth = contentWidth, minHeight = 0)
            )
    val height = contentPlaceable.height
    val picturePlaceables = pictureMeasurables.map {
      it.measure(Constraints.fixed(width - contentWidth - gap, height))
    }
    layout(width, height) {
      contentPlaceable.placeRelative(0, 0)
      picturePlaceables.forEach { it.placeRelative(contentWidth + gap, 0) }
    }
  }
}

/**
 * Displays the picture the user picked, cropped to fill an orange box like the picture buttons.
 *
 * [AsyncImage] asks Coil for the picture at the size of the box rather than at full resolution, so
 * the preview only keeps a small bitmap in memory. The uploaded file itself is unchanged.
 *
 * @param modifier The modifier applied to the box.
 * @param picture The local picture file to display, or null to display an empty box.
 */
@Composable
private fun DisplaySelectedPicture(modifier: Modifier = Modifier, picture: File? = null) {
  val description = stringResource(R.string.uploadPictureSelected)
  val shape = RoundedCornerShape(ROUND_CORNER)
  Box(
      modifier =
          modifier
              // First, so the tag covers the whole box, border included
              .testTag(UploadPictureScreenTestTags.PICTURE_FRAME)
              .border(
                  width = BORDER_THICKNESS,
                  color = MaterialTheme.colorScheme.tertiary,
                  shape = shape,
              )
              .padding(BORDER_THICKNESS)
              .clip(shape)
  ) {
    // AsyncImage already announces the picture as an image with its description
    AsyncImage(
        model = picture,
        contentDescription = description,
        modifier = Modifier.fillMaxSize().testTag(UploadPictureScreenTestTags.PICTURE_SELECTED),
        contentScale = ContentScale.Crop,
    )
  }
}

/** Preview of [UploadPictureScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun UploadPictureScreenPreview() {

  AmberAppTheme(dynamicColor = false) { UploadPictureScreen() }
}
