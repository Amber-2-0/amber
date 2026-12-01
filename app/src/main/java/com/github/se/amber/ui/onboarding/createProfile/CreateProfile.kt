// Written by Alaabrine with the aid of AI coding agent
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.authentication.signOut.PreviewActiveCircleRepository
import com.github.se.amber.ui.authentication.signOut.PreviewSignOutAuthRepository
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
import com.github.se.amber.ui.media.PersonPhoto
import com.github.se.amber.ui.navigation.TopNavigationAction
import com.github.se.amber.ui.navigation.TopNavigationMenu
import com.github.se.amber.ui.onboarding.AmberHeader
import com.github.se.amber.ui.onboarding.OnboardingOutlinedTextField
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.SURFACE_BIG
import com.github.se.amber.ui.utils.asString
import java.io.File

/** Stable tags for locating the form controls and validation messages in UI tests. */
object CreateProfileTestTags {
  const val NAME_INPUT = "CreateProfile_test_tag_name_input"
  const val SURNAME_INPUT = "CreateProfile_test_tag_surname_input"
  const val NICKNAME_INPUT = "CreateProfile_test_tag_nickname_input"
  const val NAME_ERROR = "CreateProfile_test_tag_name_error"
  const val SURNAME_ERROR = "CreateProfile_test_tag_surname_error"
  const val NICKNAME_ERROR = "CreateProfile_test_tag_nickname_error"
  const val CAREGIVER_BUTTON = "CreateProfile_test_tag_caregiver_button"
  const val SUBMIT_ERROR = "CreateProfile_test_tag_submit_error"
  const val PHOTO_PREVIEW = "CreateProfile_test_tag_photo_preview"
  const val PHOTO_BUSY = "CreateProfile_test_tag_photo_busy"
  const val TAKE_PHOTO = "CreateProfile_test_tag_take_photo"
  const val CHOOSE_PHOTO = "CreateProfile_test_tag_choose_photo"
}

/**
 * First onboarding screen after sign-in: the user creates their Amber profile.
 *
 * Amber users are either a Patient or a Caregiver. This screen collects a first name, last name and
 * optional nickname, then persists the profile when the user taps one of those role buttons.
 * Validation and the repository write live in [CreateProfileViewModel]; this composable only
 * renders [viewModel] state and forwards user actions. [onProfileCreated] should navigate to the
 * next onboarding step. The top Sign out action ends the session without saving a profile.
 * [onSignedOut] runs after that succeeds. Sign out does nothing while a profile save or a photo
 * save is in progress, and the role buttons do nothing while sign-out is in progress. A photo is
 * optional. The circle sits under the title, before the name fields, and shows the initial of the
 * typed name, or the picked photo. Tapping it offers taking a photo or choosing one from the
 * gallery. Those actions do nothing while the profile is saving, a photo is saving, or sign-out is
 * in progress.
 *
 * @param modifier Modifier applied to the root profile layout.
 * @param onProfileCreated called with the saved [Role] after a successful create.
 * @param onSignedOut called after the top Sign out action ends the session.
 * @param viewModel UI state and events for this screen. Defaults to a ViewModel scoped to the
 *   composition; tests can pass a custom instance with a fake profile repository.
 * @param signOutViewModel shared sign-out action used by the top bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateProfileScreen(
    modifier: Modifier = Modifier,
    onProfileCreated: (Role) -> Unit = {},
    onSignedOut: () -> Unit = {},
    viewModel: CreateProfileViewModel = viewModel(),
    signOutViewModel: SignOutViewModel = viewModel(),
) {
  val context = LocalContext.current
  val resources = LocalResources.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val signOutState by signOutViewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(signOutState.errorMsgRes) {
    signOutState.errorMsgRes?.let { errorMsgRes ->
      Toast.makeText(context, resources.getString(errorMsgRes), Toast.LENGTH_SHORT).show()
      signOutViewModel.clearErrorMsg()
    }
  }

  LaunchedEffect(uiState.photoErrorRes) {
    uiState.photoErrorRes?.let { photoErrorRes ->
      Toast.makeText(context, resources.getString(photoErrorRes), Toast.LENGTH_SHORT).show()
      viewModel.clearPhotoError()
    }
  }

  val currentOnSignedOut by rememberUpdatedState(onSignedOut)
  LaunchedEffect(signOutState.signedOut) { if (signOutState.signedOut) currentOnSignedOut() }

  var photoMenuOpen by remember { mutableStateOf(false) }
  val photoLaunchers = rememberPhotoLaunchers(viewModel, signOutViewModel)

  Scaffold(
      modifier = modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentColor = MaterialTheme.colorScheme.onBackground,
      topBar = {
        TopAppBar(
            title = {
              TopNavigationMenu(
                  action = TopNavigationAction.SIGN_OUT,
                  onBackClick = {
                    if (!uiState.isSaving && !uiState.isPhotoBusy) signOutViewModel.signOut()
                  },
              )
            }
        )
      },
  ) { innerPadding ->
    Column(
        modifier =
            Modifier.fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CAREGIVER_PADDING_BIG, vertical = CAREGIVER_PADDING_BIG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_BIG),
    ) {
      AmberHeader()

      Text(
          text = stringResource(R.string.createProfileTitle),
          modifier = Modifier.fillMaxWidth().padding(top = CAREGIVER_PADDING_MEDIUM),
          style = MaterialTheme.typography.headlineMedium,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.primary,
      )
      Text(
          text = stringResource(R.string.createProfileQuestion),
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.secondary,
      )

      val canPickPhoto = !uiState.isPhotoBusy && !uiState.isSaving && !signOutState.isSigningOut
      ProfilePhotoPicker(
          uiState = uiState,
          canPickPhoto = canPickPhoto,
          menuOpen = photoMenuOpen,
          onMenuOpenChange = { photoMenuOpen = it },
          onTakePhoto = viewModel::onTakePicture,
          onChooseFromGallery = photoLaunchers.launchGallery,
      )

      ProfileNameField(
          value = uiState.name,
          onValueChange = viewModel::onNameChange,
          label = stringResource(R.string.createProfileName),
          fieldTag = CreateProfileTestTags.NAME_INPUT,
          error = uiState.nameError?.asString(LocalResources.current),
          errorTag = CreateProfileTestTags.NAME_ERROR,
      )
      ProfileNameField(
          value = uiState.surname,
          onValueChange = viewModel::onSurnameChange,
          label = stringResource(R.string.createProfileSurname),
          fieldTag = CreateProfileTestTags.SURNAME_INPUT,
          error = uiState.surnameError?.asString(LocalResources.current),
          errorTag = CreateProfileTestTags.SURNAME_ERROR,
      )
      ProfileNameField(
          value = uiState.nickname,
          onValueChange = viewModel::onNicknameChange,
          label = stringResource(R.string.createProfileNickname),
          fieldTag = CreateProfileTestTags.NICKNAME_INPUT,
          error = uiState.nicknameError?.asString(LocalResources.current),
          errorTag = CreateProfileTestTags.NICKNAME_ERROR,
      )

      Text(
          text = stringResource(R.string.createProfileSelectRole),
          modifier = Modifier.fillMaxWidth().padding(top = CAREGIVER_PADDING_MEDIUM),
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.secondary,
      )

      val canChooseRole = uiState.canSubmit && !signOutState.isSigningOut
      DisplayPatientButton(
          text = stringResource(R.string.createProfilePatient),
          enabled = canChooseRole,
          onClick = { viewModel.onRoleSelected(Role.PATIENT, onProfileCreated) },
      )
      DisplayPatientButton(
          text = stringResource(R.string.createProfileCaregiver),
          enabled = canChooseRole,
          testTag = CreateProfileTestTags.CAREGIVER_BUTTON,
          onClick = { viewModel.onRoleSelected(Role.CAREGIVER, onProfileCreated) },
      )

      uiState.errorMsgRes?.let { errorMsgRes ->
        Text(
            text = stringResource(errorMsgRes),
            modifier =
                Modifier.fillMaxWidth()
                    .padding(top = CAREGIVER_PADDING_SMALL)
                    .testTag(CreateProfileTestTags.SUBMIT_ERROR),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.error,
        )
      }
    }
  }
}

/**
 * Circle for the optional profile photo. It sits under the title, before the name fields.
 *
 * Shows the initial of the typed name, or the picked photo. Tapping it offers taking a photo or
 * choosing one. Taps do nothing while [canPickPhoto] is false, and a spinner shows while a save is
 * in progress.
 */
@Composable
private fun ProfilePhotoPicker(
    uiState: CreateProfileUIState,
    canPickPhoto: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onTakePhoto: () -> Unit,
    onChooseFromGallery: () -> Unit,
) {
  val photoPath = uiState.photoPreviewPath
  val takePhoto = stringResource(R.string.createProfileTakePhoto)
  val choosePhoto = stringResource(R.string.createProfileChoosePhoto)
  val addPhoto = stringResource(R.string.createProfileAddPhoto)
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(contentAlignment = Alignment.Center) {
      PersonPhoto(
          name = uiState.name,
          previewFile = photoPath?.let(::File),
          contentDescription =
              stringResource(
                  if (photoPath != null) R.string.createProfilePhoto
                  else R.string.createProfilePhotoEmpty
              ),
          onClick = if (canPickPhoto) ({ onMenuOpenChange(true) }) else null,
          onClickLabel = addPhoto,
          modifier = Modifier.size(SURFACE_BIG).testTag(CreateProfileTestTags.PHOTO_PREVIEW),
      )
      if (uiState.isPhotoBusy) {
        CircularProgressIndicator(Modifier.testTag(CreateProfileTestTags.PHOTO_BUSY))
      }
      DropdownMenu(expanded = menuOpen, onDismissRequest = { onMenuOpenChange(false) }) {
        DropdownMenuItem(
            text = { Text(takePhoto) },
            onClick = {
              onMenuOpenChange(false)
              if (canPickPhoto) onTakePhoto()
            },
            leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null) },
            modifier = Modifier.testTag(CreateProfileTestTags.TAKE_PHOTO),
        )
        DropdownMenuItem(
            text = { Text(choosePhoto) },
            onClick = {
              onMenuOpenChange(false)
              if (canPickPhoto) onChooseFromGallery()
            },
            leadingIcon = { Icon(Icons.Outlined.Photo, contentDescription = null) },
            modifier = Modifier.testTag(CreateProfileTestTags.CHOOSE_PHOTO),
        )
      }
    }
    Text(
        text = stringResource(R.string.createProfileAddPhotoOptional),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.outline,
    )
  }
}

/**
 * Camera and gallery launchers for [CreateProfileScreen]. Kept out of that function so its
 * complexity stays within the Sonar limit. The pending capture URI lives here because the camera
 * result only says whether it saved, not which file that was.
 */
private class PhotoLaunchers(val launchGallery: () -> Unit)

@Composable
private fun rememberPhotoLaunchers(
    viewModel: CreateProfileViewModel,
    signOutViewModel: SignOutViewModel,
): PhotoLaunchers {
  fun photoActionsBlocked(): Boolean =
      viewModel.uiState.value.isSaving || signOutViewModel.uiState.value.isSigningOut

  // Kept because the camera result only says whether it saved, not which file that was for.
  var pendingCaptureUri by rememberSaveable { mutableStateOf<String?>(null) }
  val cameraLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        deliverCameraResult(uri, saved, photoActionsBlocked(), viewModel)
      }
  val galleryLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !photoActionsBlocked()) viewModel.selectPicture(uri.toString())
      }
  LaunchedEffect(cameraLauncher) {
    viewModel.cameraRequests.collect { uri ->
      fun cameraUnavailable() {
        pendingCaptureUri = null
        viewModel.onCameraUnavailable(uri)
      }
      if (photoActionsBlocked()) {
        viewModel.onCaptureCancelled(uri)
        return@collect
      }
      pendingCaptureUri = uri
      try {
        cameraLauncher.launch(uri.toUri())
      } catch (_: ActivityNotFoundException) {
        cameraUnavailable()
      } catch (_: SecurityException) {
        cameraUnavailable()
      }
    }
  }
  return PhotoLaunchers(
      launchGallery = {
        galleryLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
      }
  )
}

/**
 * Forwards one camera result. A missing [pendingUri] means the screen no longer knows which file
 * the camera saved, so the capture waiting in [viewModel] is dropped.
 */
internal fun deliverCameraResult(
    pendingUri: String?,
    saved: Boolean,
    blocked: Boolean,
    viewModel: CreateProfileViewModel,
) {
  if (pendingUri == null) {
    viewModel.onCameraResultLost()
    return
  }
  if (saved && !blocked) viewModel.onPictureCaptured(pendingUri)
  else viewModel.onCaptureCancelled(pendingUri)
}

/**
 * Name field used by [CreateProfileScreen].
 *
 * @param value current text.
 * @param onValueChange called when the text changes.
 * @param label label shown on the field.
 * @param fieldTag test tag of the field.
 * @param error supporting error text, or null when the field is valid.
 * @param errorTag test tag of the supporting error text.
 */
@Composable
private fun ProfileNameField(
    value: String = "",
    onValueChange: (String) -> Unit = {},
    label: String = "",
    fieldTag: String = "",
    error: String? = null,
    errorTag: String = "",
) {
  OnboardingOutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = label,
      modifier = Modifier.testTag(fieldTag),
      error = error,
      errorTestTag = errorTag,
  )
}

@Preview(showBackground = true)
@Composable
internal fun CreateProfilePreview() {
  val profileRepository =
      object : ProfileRepository {
        override suspend fun createProfile(person: Person, role: Role): Result<Unit> =
            Result.success(Unit)

        override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> =
            Result.success(Unit)

        override suspend fun getCurrentProfile(): Result<UserProfile?> = Result.success(null)

        override suspend fun getProfile(uid: String): Result<UserProfile?> = Result.success(null)
      }
  val profileViewModel = remember { CreateProfileViewModel(profileRepository) }
  val signOutViewModel = remember {
    SignOutViewModel(
        authRepository = PreviewSignOutAuthRepository,
        activeCircleRepository = PreviewActiveCircleRepository,
    )
  }
  AmberAppTheme {
    CreateProfileScreen(viewModel = profileViewModel, signOutViewModel = signOutViewModel)
  }
}
