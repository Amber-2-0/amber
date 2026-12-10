// Written by Alaabrine with the aid of AI coding agent
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.onboarding.createProfile

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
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
import com.github.se.amber.ui.media.CameraConsentDialog
import com.github.se.amber.ui.media.CameraSettingsDialog
import com.github.se.amber.ui.media.rememberCameraActions
import com.github.se.amber.ui.navigation.TopNavigationAction
import com.github.se.amber.ui.navigation.TopNavigationMenu
import com.github.se.amber.ui.onboarding.AmberHeader
import com.github.se.amber.ui.onboarding.OnboardingOutlinedTextField
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.utils.PopupDialogForErrors
import com.github.se.amber.ui.utils.androidWillAskPermission
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.clearPermissionAsked
import com.github.se.amber.ui.utils.openAppSettings
import com.github.se.amber.ui.utils.rememberPermissionAnswer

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
 * [onSignedOut] runs after that succeeds. Sign out and the role buttons do nothing while a profile
 * is saving or a photo is being chosen. A photo is optional: the circle under the title opens a
 * menu to take a photo with the camera or choose one in the gallery, unless a save or sign-out is
 * already running.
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
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val signOutState by signOutViewModel.uiState.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val activity = LocalActivity.current

  signOutState.errorMsgRes?.let {
    PopupDialogForErrors(
        errorMsgRes = it,
        onDismiss = signOutViewModel::clearErrorMsg,
    )
  }

  val currentOnSignedOut by rememberUpdatedState(onSignedOut)
  LaunchedEffect(signOutState.signedOut) { if (signOutState.signedOut) currentOnSignedOut() }

  uiState.photoErrorMsgRes?.let {
    PopupDialogForErrors(
        errorMsgRes = it,
        onDismiss = viewModel::clearPhotoErrorMsg,
    )
  }
  val galleryLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        viewModel.onGalleryResult(uri?.toString())
      }
  val camera =
      rememberCameraActions(
          onPictureCaptured = viewModel::onPictureCaptured,
          onCaptureCancelled = viewModel::onCaptureCancelled,
          onCameraUnavailable = viewModel::onCameraUnavailable,
      )
  val cameraPermissionLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        context.rememberPermissionAnswer(Manifest.permission.CAMERA, granted, activity)
        viewModel.onCameraPermissionResult(
            granted,
            context.androidWillAskPermission(Manifest.permission.CAMERA, activity),
        )
      }
  val onTakePhotoClick = {
    val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    if (granted) context.clearPermissionAsked(Manifest.permission.CAMERA)
    viewModel.onTakePhotoClick(
        granted,
        context.androidWillAskPermission(Manifest.permission.CAMERA, activity),
    )
  }
  LaunchedEffect(camera) { viewModel.captureRequests.collect(camera.openCamera) }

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

      ProfilePhotoPicker(
          name = uiState.name,
          previewPath = uiState.photoPreviewPath,
          previewVersion = uiState.photoVersion,
          isBusy = uiState.isPhotoBusy,
          enabled = !uiState.isSaving && !signOutState.isSigningOut,
          onTake = onTakePhotoClick,
          onChoose = {
            if (viewModel.onOpenGallery()) {
              try {
                galleryLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              } catch (_: ActivityNotFoundException) {
                viewModel.onGalleryUnavailable()
              } catch (_: SecurityException) {
                viewModel.onGalleryUnavailable()
              }
            }
          },
      )

      Text(
          text = stringResource(R.string.createProfileQuestion),
          modifier = Modifier.fillMaxWidth(),
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
          color = MaterialTheme.colorScheme.secondary,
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

      val canChooseRole = uiState.canSubmit && !signOutState.isSigningOut && !uiState.isPhotoBusy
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

/** Preview of [CreateProfileScreen] backed by in-memory fakes. */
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
  val profileViewModel = remember {
    CreateProfileViewModel(
        profileRepository = profileRepository,
        photoRepository = PreviewPersonPhotoRepository,
        pictureReader = PreviewPictureReader,
        capturedPictureSource = PreviewCapturedPictureSource,
    )
  }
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
