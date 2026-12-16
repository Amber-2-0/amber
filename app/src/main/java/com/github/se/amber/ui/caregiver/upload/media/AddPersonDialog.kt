// Written by MeiliV with assistance from OpenAI Codex
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import android.content.res.Resources
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.se.amber.R
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.ui.caregiver.DisplayTextField
import com.github.se.amber.ui.common.people.AddPersonViewModel
import com.github.se.amber.ui.media.ProfilePhotoField
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.MAX_CHAR_NAME
import com.github.se.amber.ui.utils.PopupDialog
import com.github.se.amber.ui.utils.PopupDialogForErrors
import com.github.se.amber.ui.utils.asString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Test tags for the dialog container, its close button, its fields and its save button. */
object AddPersonDialogTestTags {
  const val DIALOG = "add_person_dialog"
  const val CLOSE = "add_person_dialog_close"
  const val FIRST_NAME = "add_person_dialog_first_name"
  const val SURNAME = "add_person_dialog_surname"
  const val NICKNAME = "add_person_dialog_nickname"
  const val SAVE = "add_person_dialog_save"
  const val PHOTO_PREVIEW = "add_person_dialog_photo_preview"
  const val PHOTO_BUSY = "add_person_dialog_photo_busy"
  const val TAKE_PHOTO = "add_person_dialog_take_photo"
  const val CHOOSE_PHOTO = "add_person_dialog_choose_photo"
}

/**
 * Wires [AddPersonDialog] to an [AddPersonViewModel]. Keeps the three upload screens from repeating
 * the same argument list. The screen creates the ViewModel and also listens to
 * [AddPersonViewModel.personAdded].
 *
 * @param viewModel the add-person ViewModel that owns the draft and photo actions.
 * @param circle the care circle to save into, or null while it is still loading.
 * @param resources resolves name-field error texts in the current app language.
 */
@Composable
fun AddPersonDialog(
    viewModel: AddPersonViewModel,
    circle: CareCircle?,
    resources: Resources,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  state.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = false,
    )
  }
  AddPersonDialog(
      isOpen = state.isAddPersonOpen,
      isAddingPerson = state.isAddingPerson,
      canAddPerson = state.canAddPerson,
      firstName = state.personFirstName,
      lastName = state.personLastName,
      nickname = state.personNickname,
      firstNameError = state.personFirstNameError?.asString(resources),
      lastNameError = state.personLastNameError?.asString(resources),
      nicknameError = state.personNicknameError?.asString(resources),
      isPersonPhotoBusy = state.isPersonPhotoBusy,
      personPhotoPreviewPath = state.personPhotoPreviewPath,
      personPhotoErrorMsgRes = state.personPhotoErrorMsgRes,
      onFirstNameChange = viewModel::setPersonFirstName,
      onLastNameChange = viewModel::setPersonLastName,
      onNicknameChange = viewModel::setPersonNickname,
      onTakePersonPhoto = viewModel::onTakePersonPhoto,
      onOpenPersonGallery = viewModel::onOpenPersonGallery,
      onPersonGalleryResult = viewModel::onPersonGalleryResult,
      onPersonGalleryUnavailable = viewModel::onPersonGalleryUnavailable,
      onPersonPictureCaptured = viewModel::onPersonPictureCaptured,
      onPersonCaptureCancelled = viewModel::onPersonCaptureCancelled,
      onPersonCameraUnavailable = viewModel::onPersonCameraUnavailable,
      onClearPersonPhotoErrorMsg = viewModel::clearPersonPhotoErrorMsg,
      personCaptureRequests = viewModel.personCaptureRequests,
      onDismiss = viewModel::dismissAddPerson,
      onSave = { viewModel.addPerson(circle) },
  )
}

/**
 * Displays a controlled add-person form inside [PopupDialog] when [isOpen] is true.
 *
 * The action is enabled when [canAddPerson] is true; the ViewModel decides it, so the rule lives in
 * one place. On action, trimmed field values are sent through their change callbacks before
 * [onSave] runs. An optional profile photo sits above the name fields and hosts its own gallery and
 * camera launchers through [ProfilePhotoField], separate from any media camera on the parent
 * screen.
 *
 * @param isOpen whether the dialog is visible.
 * @param isAddingPerson whether an add operation is in progress.
 * @param canAddPerson whether the action is enabled.
 * @param firstName current required first name.
 * @param lastName current optional surname.
 * @param nickname current optional nickname.
 * @param firstNameError why [firstName] is refused, or null.
 * @param lastNameError why [lastName] is refused, or null.
 * @param nicknameError why [nickname] is refused, or null.
 * @param isPersonPhotoBusy whether an optional profile photo is being chosen, taken or read.
 * @param personPhotoPreviewPath local preview file for the optional photo, or null.
 * @param personPhotoErrorMsgRes toast for the last photo failure, or null when none.
 * @param onFirstNameChange receives first name edits and its trimmed value on save.
 * @param onLastNameChange receives surname edits and its trimmed value on save.
 * @param onNicknameChange receives nickname edits and its trimmed value on save.
 * @param onTakePersonPhoto called when the user picks Take a photo.
 * @param onOpenPersonGallery marks the photo busy and returns true when the gallery may open.
 * @param onPersonGalleryResult called with the chosen URI string, or null when cancelled.
 * @param onPersonGalleryUnavailable called when no gallery app could be opened.
 * @param onPersonPictureCaptured the camera wrote the picture at this URI.
 * @param onPersonCaptureCancelled the user left the camera without a picture, at this URI.
 * @param onPersonCameraUnavailable no camera app could be opened for this URI.
 * @param onClearPersonPhotoErrorMsg clears [personPhotoErrorMsgRes] after the toast was shown.
 * @param personCaptureRequests emits capture URIs that should open the camera.
 * @param onDismiss called when the dialog is dismissed or closed.
 * @param onSave called after the trimmed values have been sent to their callbacks.
 */
@Composable
fun AddPersonDialog(
    isOpen: Boolean = false,
    isAddingPerson: Boolean = false,
    canAddPerson: Boolean = false,
    firstName: String = "",
    lastName: String = "",
    nickname: String = "",
    firstNameError: String? = null,
    lastNameError: String? = null,
    nicknameError: String? = null,
    isPersonPhotoBusy: Boolean = false,
    personPhotoPreviewPath: String? = null,
    @StringRes personPhotoErrorMsgRes: Int? = null,
    onFirstNameChange: (String) -> Unit = {},
    onLastNameChange: (String) -> Unit = {},
    onNicknameChange: (String) -> Unit = {},
    onTakePersonPhoto: () -> Unit = {},
    onOpenPersonGallery: () -> Boolean = { false },
    onPersonGalleryResult: (String?) -> Unit = {},
    onPersonGalleryUnavailable: () -> Unit = {},
    onPersonPictureCaptured: (String) -> Unit = {},
    onPersonCaptureCancelled: (String) -> Unit = {},
    onPersonCameraUnavailable: (String) -> Unit = {},
    onClearPersonPhotoErrorMsg: () -> Unit = {},
    personCaptureRequests: Flow<String> = emptyFlow(),
    onDismiss: () -> Unit = {},
    onSave: () -> Unit = {},
) {
  val context = LocalContext.current
  val resources = LocalResources.current
  LaunchedEffect(personPhotoErrorMsgRes) {
    personPhotoErrorMsgRes?.let { errorMsgRes ->
      Toast.makeText(context, resources.getString(errorMsgRes), Toast.LENGTH_SHORT).show()
      onClearPersonPhotoErrorMsg()
    }
  }

  if (!isOpen) return

  PopupDialog(
      isPatient = false,
      title = stringResource(R.string.addPersonTitle),
      onDismiss = onDismiss,
      actionText =
          stringResource(if (isAddingPerson) R.string.addPersonAdding else R.string.addPersonAdd),
      onAction = {
        onFirstNameChange(firstName.trim())
        onLastNameChange(lastName.trim())
        onNicknameChange(nickname.trim())
        onSave()
      },
      actionEnabled = canAddPerson,
      dialogTestTag = AddPersonDialogTestTags.DIALOG,
      dismissTestTag = AddPersonDialogTestTags.CLOSE,
      actionTestTag = AddPersonDialogTestTags.SAVE,
  ) {
    Column(
        verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      ProfilePhotoField(
          name = firstName,
          previewPath = personPhotoPreviewPath,
          isBusy = isPersonPhotoBusy,
          enabled = !isAddingPerson,
          onTake = onTakePersonPhoto,
          onOpenGallery = onOpenPersonGallery,
          onGalleryResult = onPersonGalleryResult,
          onGalleryUnavailable = onPersonGalleryUnavailable,
          onPictureCaptured = onPersonPictureCaptured,
          onCaptureCancelled = onPersonCaptureCancelled,
          onCameraUnavailable = onPersonCameraUnavailable,
          captureRequests = personCaptureRequests,
          previewTestTag = AddPersonDialogTestTags.PHOTO_PREVIEW,
          busyTestTag = AddPersonDialogTestTags.PHOTO_BUSY,
          takePhotoTestTag = AddPersonDialogTestTags.TAKE_PHOTO,
          choosePhotoTestTag = AddPersonDialogTestTags.CHOOSE_PHOTO,
      )
      NameField(
          modifier = Modifier.testTag(AddPersonDialogTestTags.FIRST_NAME),
          value = firstName,
          onValueChange = onFirstNameChange,
          label = stringResource(R.string.addPersonFirstName),
          error = firstNameError,
      )
      NameField(
          modifier = Modifier.testTag(AddPersonDialogTestTags.SURNAME),
          value = lastName,
          onValueChange = onLastNameChange,
          label = stringResource(R.string.addPersonSurname),
          error = lastNameError,
      )
      NameField(
          modifier = Modifier.testTag(AddPersonDialogTestTags.NICKNAME),
          value = nickname,
          onValueChange = onNicknameChange,
          label = stringResource(R.string.addPersonNickname),
          error = nicknameError,
      )
    }
  }
}

/**
 * One single-line name field of [AddPersonDialog], with the names' length limit.
 *
 * @param modifier the modifier of the text field, for example its test tag.
 * @param value the current text.
 * @param onValueChange receives each edit.
 * @param label the label shown on the field.
 * @param error why [value] is refused, or null.
 */
@Composable
private fun NameField(
    modifier: Modifier = Modifier,
    value: String = "",
    onValueChange: (String) -> Unit = {},
    label: String = "",
    error: String? = null,
) {
  DisplayTextField(
      modifier = modifier,
      value = value,
      onValueChange = onValueChange,
      label = label,
      maxChar = MAX_CHAR_NAME,
      singleLine = true,
      error = error,
  )
}
