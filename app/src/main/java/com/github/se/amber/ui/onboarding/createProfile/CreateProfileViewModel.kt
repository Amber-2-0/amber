// Written by Alaabrine with the aid of an AI coding agent
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor

package com.github.se.amber.ui.onboarding.createProfile

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.media.picture.capturedPictures
import com.github.se.amber.data.media.picture.reader
import com.github.se.amber.data.profile.ProfileCreationError
import com.github.se.amber.data.profile.ProfileReadError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.data.profile.ProfileUpdateError
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * UI state for the create-profile step.
 *
 * Field errors are derived from the value: a name with characters a name can't have shows its error
 * at once, while a blank required one only does once validation has been attempted, matching the
 * bootcamp B2 pattern. [nickname] is optional. [errorMsgRes] carries mapped repository failures.
 *
 * @param name first name entered by the user.
 * @param surname last name entered by the user.
 * @param nickname optional nickname entered by the user.
 * @param validationAttempted true after the user has pressed Patient or Caregiver at least once.
 * @param isSaving true while a create-profile request is in flight.
 * @param isLoading true while the saved profile is being read, before the role buttons can be used.
 * @param errorMsgRes actionable repository failure message, or null when there is none.
 * @param photoPreviewPath local preview file, or null. Not the repository's pending copy.
 * @param isPhotoBusy true while the camera capture is open or a photo is being saved. The gallery
 *   picker is another screen, so this stays false until the chosen picture comes back. The photo
 *   circle shows progress and ignores taps while this is true.
 * @param photoErrorRes why the last photo attempt failed, or null.
 */
data class CreateProfileUIState(
    val name: String = "",
    val surname: String = "",
    val nickname: String = "",
    val validationAttempted: Boolean = false,
    val isSaving: Boolean = false,
    val isLoading: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
    val photoPreviewPath: String? = null,
    val isPhotoBusy: Boolean = false,
    @param:StringRes val photoErrorRes: Int? = null,
) {
  /** Why [name] is refused, or null; a blank or unfinished one only once validation ran. */
  val nameError: UiText?
    get() = requiredNameError(name)

  /** Why [surname] is refused, or null; a blank or unfinished one only once validation ran. */
  val surnameError: UiText?
    get() = requiredNameError(surname)

  /** Why [nickname] is refused, or null; blank is allowed, format errors show at once. */
  val nicknameError: UiText?
    get() =
        InputValidation.OPTIONAL_NAME.errorText(
            nickname,
            submitted = validationAttempted,
            formatRes = R.string.inputErrorNameFormat,
        )

  /** Whether the role buttons can be pressed: nothing loading or saving, and no error shown. */
  val canSubmit: Boolean
    get() =
        !isSaving &&
            !isLoading &&
            nameError == null &&
            surnameError == null &&
            nicknameError == null

  private fun requiredNameError(value: String): UiText? =
      InputValidation.NAME.errorText(
          value,
          submitted = validationAttempted,
          blankRes = R.string.createProfileFillOut,
          formatRes = R.string.inputErrorNameFormat,
      )
}

/**
 * ViewModel for [CreateProfileScreen]: validates name/surname/nickname and persists the profile on
 * role choice.
 *
 * On start it reads the saved profile, so after a relaunch the form shows the saved name and
 * nickname, and choosing the same role again only navigates. The role buttons stay disabled until
 * that read ends.
 *
 * @param profileRepository source of profile create/read operations.
 * @param photoRepository pending-photo store. Null uses the app one, created on the first pick.
 * @param ioDispatcher runs preview deletion after this screen is gone. Tests pass their own.
 */
class CreateProfileViewModel(
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    photoRepository: PersonPhotoRepository? = null,
    pictureReader: SelectedPictureReader? = null,
    capturedPictureSource: CapturedPictureSource? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

  private val cleanupScope = CoroutineScope(ioDispatcher)

  private val personPhotoRepository by lazy {
    photoRepository ?: PersonPhotoRepositoryProvider.default.repository
  }
  private val selectedPictureReader by lazy { pictureReader ?: reader }
  private val cameraPictures by lazy { capturedPictureSource ?: capturedPictures }

  private val _uiState = MutableStateFlow(CreateProfileUIState(isLoading = true))
  val uiState: StateFlow<CreateProfileUIState> = _uiState.asStateFlow()

  private val _cameraRequests = Channel<String>(Channel.BUFFERED)
  val cameraRequests: Flow<String> = _cameraRequests.receiveAsFlow()

  private var selectedCaptureUri: String? = null
  private var pendingCaptureUri: String? = null

  private var savedProfile: SavedOnboardingProfile? = null

  // Each is set once the user types in that field, even if they delete it again: the saved value
  // must not replace what they chose to clear, but the fields they left alone still get filled
  private var nameTyped = false
  private var surnameTyped = false
  private var nicknameTyped = false

  init {
    viewModelScope.launch { loadSavedProfile() }
  }

  /**
   * Remembers the saved profile and fills each field the user hasn't typed in yet with its saved
   * value. Keeps the empty form when there is no profile, the read fails, or it takes longer than
   * [PROFILE_LOAD_TIMEOUT]. [CreateProfileUIState.isLoading] is cleared however the read ends.
   */
  private suspend fun loadSavedProfile() {
    try {
      val profile =
          withTimeoutOrNull(PROFILE_LOAD_TIMEOUT) { profileRepository.getCurrentProfile() }
              ?.getOrNull() ?: return
      val name = profile.person.firstName
      val surname = profile.person.lastName
      val nickname = profile.person.nickname?.takeIf { it.isNotBlank() }
      savedProfile =
          SavedOnboardingProfile(
              name = name,
              surname = surname,
              nickname = nickname,
              role = profile.role,
          )
      _uiState.update {
        it.copy(
            name = if (nameTyped) it.name else name,
            surname = if (surnameTyped) it.surname else surname,
            nickname = if (nicknameTyped) it.nickname else nickname.orEmpty(),
        )
      }
    } finally {
      _uiState.update { it.copy(isLoading = false) }
    }
  }

  /**
   * Updates [CreateProfileUIState.name], cut at [InputValidation.NAME_MAX_LENGTH]; field error
   * clears automatically once the name is valid.
   */
  fun onNameChange(value: String) {
    updateNameField(name = InputValidation.NAME.clean(value))
  }

  /**
   * Updates [CreateProfileUIState.surname], cut at [InputValidation.NAME_MAX_LENGTH]; field error
   * clears automatically once the surname is valid.
   */
  fun onSurnameChange(value: String) {
    updateNameField(surname = InputValidation.NAME.clean(value))
  }

  /**
   * Updates [CreateProfileUIState.nickname], cut at [InputValidation.NAME_MAX_LENGTH]; field error
   * clears automatically once the nickname is valid or blank.
   */
  fun onNicknameChange(value: String) {
    updateNameField(nickname = InputValidation.NAME.clean(value))
  }

  /**
   * Validates name, surname and optional nickname, then saves the profile with [role].
   *
   * The first successful choice creates the profile. Pressing the same role again with the same
   * name, including after a relaunch, only navigates. Pressing the other role updates the stored
   * onboarding profile, so a wrong choice can be corrected after Cancel. If the saved profile
   * couldn't be read on start and it exists with no care circle, the selected role is written over
   * that profile instead of failing with "already exists".
   *
   * [onSuccess] runs after the profile matches [role], so the navigation owner can move forward
   * without observing UI state. Does nothing while the saved profile is loading or a save is
   * already in progress. Does not call the repository when a required field is blank after trim or
   * isn't a valid name.
   */
  fun onRoleSelected(role: Role, onSuccess: (Role) -> Unit = {}) {
    if (_uiState.value.isSaving || _uiState.value.isLoading) return

    val trimmedName = _uiState.value.name.trim()
    val trimmedSurname = _uiState.value.surname.trim()
    val trimmedNickname = _uiState.value.nickname.trim()

    _uiState.update {
      it.copy(
          name = trimmedName,
          surname = trimmedSurname,
          nickname = trimmedNickname,
          validationAttempted = true,
          errorMsgRes = null,
      )
    }

    if (
        !InputValidation.NAME.isValid(trimmedName) ||
            !InputValidation.NAME.isValid(trimmedSurname) ||
            !InputValidation.OPTIONAL_NAME.isValid(trimmedNickname)
    ) {
      return
    }

    val nicknameOrNull = trimmedNickname.takeIf { it.isNotEmpty() }
    val saved = savedProfile
    if (
        saved != null &&
            saved.name == trimmedName &&
            saved.surname == trimmedSurname &&
            saved.nickname == nicknameOrNull &&
            saved.role == role
    ) {
      onSuccess(role)
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isSaving = true, errorMsgRes = null) }
      val person =
          Person(firstName = trimmedName, lastName = trimmedSurname, nickname = nicknameOrNull)
      val result =
          if (saved == null) {
            profileRepository.createProfile(person = person, role = role)
          } else {
            profileRepository.updateOnboardingProfile(person = person, role = role)
          }
      result.fold(
          onSuccess = {
            rememberAndContinue(trimmedName, trimmedSurname, nicknameOrNull, role, onSuccess)
          },
          onFailure = { error ->
            if (saved == null && error is ProfileCreationError.ProfileAlreadyExists) {
              correctExistingProfile(person, role, onSuccess)
            } else {
              showFailure(error)
            }
          },
      )
    }
  }

  private suspend fun correctExistingProfile(
      person: Person,
      role: Role,
      onSuccess: (Role) -> Unit,
  ) {
    val current: UserProfile? =
        profileRepository.getCurrentProfile().getOrElse { error ->
          showFailure(error)
          return
        }
    // already in a care circle: the role can't be changed anymore
    if (current == null || current.circleIds.any { it.isNotBlank() }) {
      showFailure(ProfileCreationError.ProfileAlreadyExists)
      return
    }
    if (
        current.role == role &&
            current.person.firstName == person.firstName &&
            current.person.lastName == person.lastName &&
            current.person.nickname == person.nickname
    ) {
      rememberAndContinue(
          person.firstName,
          person.lastName,
          person.nickname,
          role,
          onSuccess,
      )
      return
    }
    profileRepository
        .updateOnboardingProfile(person = person, role = role)
        .fold(
            onSuccess = {
              rememberAndContinue(
                  person.firstName,
                  person.lastName,
                  person.nickname,
                  role,
                  onSuccess,
              )
            },
            onFailure = { showFailure(it) },
        )
  }

  private fun rememberAndContinue(
      name: String,
      surname: String,
      nickname: String?,
      role: Role,
      onSuccess: (Role) -> Unit,
  ) {
    savedProfile =
        SavedOnboardingProfile(name = name, surname = surname, nickname = nickname, role = role)
    _uiState.update { it.copy(isSaving = false, errorMsgRes = null) }
    onSuccess(role)
  }

  private fun showFailure(error: Throwable) {
    _uiState.update { it.copy(isSaving = false, errorMsgRes = error.errorMessage()) }
  }

  private fun updateNameField(
      name: String? = null,
      surname: String? = null,
      nickname: String? = null,
  ) {
    if (name != null) nameTyped = true
    if (surname != null) surnameTyped = true
    if (nickname != null) nicknameTyped = true
    _uiState.update {
      it.copy(
          name = name ?: it.name,
          surname = surname ?: it.surname,
          nickname = nickname ?: it.nickname,
          errorMsgRes = null,
      )
    }
  }

  /** Copies the gallery picture at [uri] into the pending profile photo and shows that file. */
  fun selectPicture(uri: String) {
    if (_uiState.value.isPhotoBusy || _uiState.value.isSaving) return
    saveReadPicture(capturedUri = null) { selectedPictureReader.read(uri).file }
  }

  /** Prepares a camera file and emits its URI on [cameraRequests]. Ignored while busy or saving. */
  fun onTakePicture() {
    if (_uiState.value.isPhotoBusy || _uiState.value.isSaving) return
    _uiState.update { it.copy(isPhotoBusy = true, photoErrorRes = null) }
    viewModelScope.launch {
      try {
        val uri = cameraPictures.newCaptureUri(keeping = selectedCaptureUri)
        pendingCaptureUri = uri
        _cameraRequests.send(uri)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isPhotoBusy = false) }
        throw e
      } catch (e: Exception) {
        pendingCaptureUri?.let { failed ->
          pendingCaptureUri = null
          cameraPictures.discard(failed)
        }
        showPhotoError(e)
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  /** Saves the camera picture at [uri]. A profile save, or another attempt, drops the file. */
  fun onPictureCaptured(uri: String) {
    val ours = pendingCaptureUri == uri
    if (_uiState.value.isSaving || (_uiState.value.isPhotoBusy && !ours)) {
      if (ours) pendingCaptureUri = null
      viewModelScope.launch { cameraPictures.discard(uri) }
      if (ours) _uiState.update { it.copy(isPhotoBusy = false) }
      return
    }
    pendingCaptureUri = null
    saveReadPicture(uri) { cameraPictures.read(uri).file }
  }

  fun onCaptureCancelled(uri: String) {
    if (pendingCaptureUri == uri) pendingCaptureUri = null
    viewModelScope.launch {
      try {
        cameraPictures.discard(uri)
      } finally {
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  fun onCameraUnavailable(uri: String) {
    _uiState.update { it.copy(photoErrorRes = R.string.createProfileErrorCamera) }
    onCaptureCancelled(uri)
  }

  /**
   * The camera came back without the URI this screen launched. Drops that capture so the buttons
   * work again. Does nothing while a photo is already being saved: that save is not this capture.
   */
  fun onCameraResultLost() {
    val uri = pendingCaptureUri ?: return
    onCaptureCancelled(uri)
  }

  /** Clears [CreateProfileUIState.photoErrorRes] once its toast has been shown. */
  fun clearPhotoError() {
    _uiState.update { it.copy(photoErrorRes = null) }
  }

  /** Deletes this screen's preview file. The repository's pending copy stays. */
  override fun onCleared() {
    val previewPath = _uiState.value.photoPreviewPath
    val savedCapture = selectedCaptureUri
    val pendingCapture = pendingCaptureUri
    if (previewPath != null || savedCapture != null || pendingCapture != null) {
      cleanupScope.launch {
        if (savedCapture != null) cameraPictures.discard(savedCapture)
        if (pendingCapture != null && pendingCapture != savedCapture) {
          cameraPictures.discard(pendingCapture)
        }
        if (savedCapture == null && previewPath != null) deleteSessionFile(previewPath)
      }
    }
  }

  private fun saveReadPicture(capturedUri: String?, read: suspend () -> File) {
    _uiState.update { it.copy(isPhotoBusy = true, photoErrorRes = null) }
    viewModelScope.launch {
      try {
        val file = read()
        personPhotoRepository
            .savePendingPhoto(file)
            .fold(
                onSuccess = { keepPreview(file, capturedUri) },
                onFailure = { error ->
                  if (capturedUri != null) cameraPictures.discard(capturedUri)
                  else if (file.path != _uiState.value.photoPreviewPath)
                      deleteSessionFile(file.path)
                  showPhotoError(error)
                },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        if (capturedUri != null) cameraPictures.discard(capturedUri)
        showPhotoError(e)
      } finally {
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  private suspend fun keepPreview(file: File, capturedUri: String?) {
    val previousPath = _uiState.value.photoPreviewPath
    val previousCapture = selectedCaptureUri
    selectedCaptureUri = capturedUri
    _uiState.update { it.copy(photoPreviewPath = file.path, photoErrorRes = null) }
    if (previousCapture != null && previousCapture != capturedUri) {
      cameraPictures.discard(previousCapture)
    } else if (previousPath != null && previousCapture == null && previousPath != file.path) {
      deleteSessionFile(previousPath)
    }
  }

  private suspend fun deleteSessionFile(path: String) {
    withContext(ioDispatcher) { File(path).delete() }
  }

  private fun showPhotoError(error: Throwable) {
    _uiState.update { it.copy(photoErrorRes = error.toPhotoErrorRes()) }
  }
}

/**
 * How long the start-up read of the saved profile may take before the empty form is used. Long
 * enough for a slow network; short enough that the role buttons don't stay disabled for good.
 */
internal val PROFILE_LOAD_TIMEOUT = 5.seconds

private data class SavedOnboardingProfile(
    val name: String,
    val surname: String,
    val nickname: String?,
    val role: Role,
)

/** Maps a repository failure to the string resource of the message shown to the user. */
@StringRes
private fun Throwable.errorMessage(): Int =
    when (this) {
      is ProfileCreationError.InvalidPersonDetails,
      is ProfileUpdateError.InvalidPersonDetails -> R.string.createProfileErrorInvalidName
      is ProfileCreationError.NotAuthenticated,
      is ProfileUpdateError.NotAuthenticated,
      is ProfileReadError.NotAuthenticated -> R.string.createProfileErrorSessionExpired
      is ProfileCreationError.ProfileAlreadyExists -> R.string.createProfileErrorExists
      is ProfileUpdateError.AlreadyInCareCircle -> R.string.createProfileErrorAlreadyInCircle
      is ProfileCreationError.PermissionDenied,
      is ProfileUpdateError.PermissionDenied,
      is ProfileReadError.PermissionDenied -> R.string.createProfileErrorPermissionDenied
      is ProfileCreationError.Network,
      is ProfileUpdateError.Network,
      is ProfileReadError.Network -> R.string.createProfileErrorOffline
      else -> R.string.createProfileErrorUnknown
    }

@StringRes
private fun Throwable.toPhotoErrorRes(): Int =
    if (this is PersonPhotoError.CannotPreparePhoto) R.string.createProfileErrorCannotPreparePhoto
    else R.string.createProfileErrorPhoto
