// Written by MeiliV with assistance from OpenAI Codex
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import android.content.res.Resources
import androidx.compose.runtime.Composable
import com.github.se.amber.ui.common.people.AddPersonDialog as SharedAddPersonDialog
import com.github.se.amber.ui.common.people.AddPersonDialogTestTags as SharedAddPersonDialogTestTags
import com.github.se.amber.ui.utils.asString
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Upload-package alias for the shared add-person dialog test tags. */
typealias AddPersonDialogTestTags = SharedAddPersonDialogTestTags

/**
 * Wires the shared [AddPersonDialog] to a [MediaViewModel] from the common fields already collected
 * by the upload screen. Keeps the three upload screens from repeating the same argument list.
 *
 * @param common the shared upload fields that drive the dialog.
 * @param viewModel the media ViewModel that owns add-person actions and the photo draft.
 * @param resources resolves name-field error texts in the current app language.
 */
@Composable
fun <S : MediaUIState<S>> AddPersonDialog(
    common: CommonMediaUIState,
    viewModel: MediaViewModel<S>,
    resources: Resources,
) {
  SharedAddPersonDialog(
      isOpen = common.isAddPersonOpen,
      isAddingPerson = common.isAddingPerson,
      canAddPerson = common.canAddPerson,
      firstName = common.personFirstName,
      lastName = common.personLastName,
      nickname = common.personNickname,
      firstNameError = common.personFirstNameError?.asString(resources),
      lastNameError = common.personLastNameError?.asString(resources),
      nicknameError = common.personNicknameError?.asString(resources),
      isPersonPhotoBusy = common.isPersonPhotoBusy,
      personPhotoPreviewPath = common.personPhotoPreviewPath,
      personPhotoErrorMsgRes = common.personPhotoErrorMsgRes,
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
      onSave = viewModel::addPerson,
  )
}

/**
 * Controlled add-person dialog: delegates to the shared implementation so existing call sites and
 * default-argument tests keep compiling.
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
    personPhotoErrorMsgRes: Int? = null,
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
  SharedAddPersonDialog(
      isOpen = isOpen,
      isAddingPerson = isAddingPerson,
      canAddPerson = canAddPerson,
      firstName = firstName,
      lastName = lastName,
      nickname = nickname,
      firstNameError = firstNameError,
      lastNameError = lastNameError,
      nicknameError = nicknameError,
      isPersonPhotoBusy = isPersonPhotoBusy,
      personPhotoPreviewPath = personPhotoPreviewPath,
      personPhotoErrorMsgRes = personPhotoErrorMsgRes,
      onFirstNameChange = onFirstNameChange,
      onLastNameChange = onLastNameChange,
      onNicknameChange = onNicknameChange,
      onTakePersonPhoto = onTakePersonPhoto,
      onOpenPersonGallery = onOpenPersonGallery,
      onPersonGalleryResult = onPersonGalleryResult,
      onPersonGalleryUnavailable = onPersonGalleryUnavailable,
      onPersonPictureCaptured = onPersonPictureCaptured,
      onPersonCaptureCancelled = onPersonCaptureCancelled,
      onPersonCameraUnavailable = onPersonCameraUnavailable,
      onClearPersonPhotoErrorMsg = onClearPersonPhotoErrorMsg,
      personCaptureRequests = personCaptureRequests,
      onDismiss = onDismiss,
      onSave = onSave,
  )
}
