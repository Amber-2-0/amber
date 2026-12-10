// Written by Alaabrine with the aid of an AI coding agent
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.onboarding.createProfile

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PendingPhotoUploadScope
import com.github.se.amber.data.media.picture.PendingProfilePhoto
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
 * @param errorMsgRes actionable repository failure message, or null when there is none. Shown under
 *   the role buttons. The photo popup uses [photoErrorMsgRes], so the two messages don't share a
 *   field.
 * @param isPhotoBusy true while a profile photo is being chosen, taken or saved.
 * @param photoPreviewPath pending photo shown in the photo circle, or null when there is none.
 * @param photoVersion goes up each time the photo changes. The pending photo keeps the same path,
 *   so the circle uses this to load the new picture instead of the one it already has.
 * @param photoErrorMsgRes popup message for the last photo failure, or null when there is none.
 * @param isCameraConsentOpen Whether the popup explaining why the camera is needed is open.
 * @param isCameraSettingsOpen Whether the popup telling the user to allow the camera in the phone's
 *   settings is open.
 */
data class CreateProfileUIState(
    val name: String = "",
    val surname: String = "",
    val nickname: String = "",
    val validationAttempted: Boolean = false,
    val isSaving: Boolean = false,
    val isLoading: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
    val isPhotoBusy: Boolean = false,
    val photoPreviewPath: String? = null,
    val photoVersion: Int = 0,
    @param:StringRes val photoErrorMsgRes: Int? = null,
    val isCameraConsentOpen: Boolean = false,
    val isCameraSettingsOpen: Boolean = false,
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
 * that read ends. It also shows the pending photo picked before the relaunch, which is still
 * uploaded with the circle.
 *
 * @param profileRepository source of profile create/read operations.
 * @param photoRepository pending-photo store that keeps the optional profile photo.
 * @param pictureReader reads a picture chosen in the gallery.
 * @param capturedPictureSource creates, reads and discards the files the camera app writes to.
 * @param cleanupScope scope that outlives this screen, used to discard a capture the camera has not
 *   returned once the screen is gone.
 * @param ioDispatcher dispatcher on which a gallery copy is deleted.
 */
class CreateProfileViewModel(
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val photoRepository: PersonPhotoRepository =
        PersonPhotoRepositoryProvider.default.repository,
    private val pictureReader: SelectedPictureReader = reader,
    private val capturedPictureSource: CapturedPictureSource = capturedPictures,
    private val cleanupScope: CoroutineScope = PendingPhotoUploadScope.default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

  /** The pending photo shown in the circle. Busy and the error message live on [uiState]. */
  private val pendingPhoto =
      PendingProfilePhoto(
          photos = photoRepository,
          camera = capturedPictureSource,
          ioDispatcher = ioDispatcher,
      )

  private val captureRequestsChannel = Channel<String>(Channel.BUFFERED)

  /** Capture URIs the camera app should write to; the screen launches the camera for each. */
  val captureRequests: Flow<String> = captureRequestsChannel.receiveAsFlow()

  /**
   * The capture URI handed to the camera that has not come back yet.
   *
   * The screen remembers the same URI, so a result still arrives if Android kills the app. This
   * copy exists so [onCleared] can discard the file when the screen goes away before that result.
   */
  private var inFlightCapture: String? = null

  /** Mutable form state; [uiState] is its read-only view. */
  private val _uiState = MutableStateFlow(CreateProfileUIState(isLoading = true))

  /** Form state: the typed fields, their errors, and the saving and loading flags. */
  val uiState: StateFlow<CreateProfileUIState> = _uiState.asStateFlow()

  /** The profile read on start or saved by this screen, or null while there is none. */
  private var savedProfile: SavedOnboardingProfile? = null

  // Each is set once the user types in that field, even if they delete it again: the saved value
  // must not replace what they chose to clear, but the fields they left alone still get filled
  private var nameTyped = false
  private var surnameTyped = false
  private var nicknameTyped = false

  init {
    viewModelScope.launch { loadSavedProfile() }
    viewModelScope.launch { loadPendingPhoto() }
  }

  /**
   * Shows the pending photo kept from before a relaunch. Keeps the initial when there is none or
   * the read fails. Ignores the result when the user picked or removed a photo in the meantime.
   */
  private suspend fun loadPendingPhoto() {
    val file =
        try {
          photoRepository.pendingPhoto()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Couldn't read the pending photo", e)
          null
        } ?: return
    if (pendingPhoto.showPending(file)) showPreview()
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

  /**
   * Marks the photo busy so the gallery can open.
   *
   * @return false, changing nothing, when a picture is already being chosen or saved. The screen
   *   opens the picker only when this returns true.
   */
  fun onOpenGallery(): Boolean = tryStartBusy()

  /** The gallery picker could not be opened. Clears [CreateProfileUIState.isPhotoBusy]. */
  fun onGalleryUnavailable() {
    Log.e(TAG, "Couldn't open the gallery")
    _uiState.update { it.copy(isPhotoBusy = false) }
  }

  /**
   * The gallery picker came back.
   *
   * [uri] null means the user dismissed it: only [CreateProfileUIState.isPhotoBusy] is cleared. A
   * URI is saved as the pending photo.
   */
  fun onGalleryResult(uri: String?) {
    if (uri == null) {
      _uiState.update { it.copy(isPhotoBusy = false) }
      return
    }
    // No-op when already busy; covers a result after Android killed the app while the picker was
    // open
    tryStartBusy()
    viewModelScope.launch {
      try {
        val file = pictureReader.read(uri).file
        pendingPhoto
            .saveGalleryFile(file)
            .fold(
                onSuccess = { showPreview() },
                onFailure = { showPhotoError(it) },
            )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        showPhotoError(e)
      } finally {
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  /**
   * Handles a tap on Take a photo. If the camera is allowed, a capture file is prepared. Otherwise,
   * if Android will show its popup, the popup explaining why the camera is needed opens first; if
   * Android will not (it was refused twice), only the popup pointing to the phone's settings opens.
   *
   * @param granted Whether the camera is already allowed.
   * @param androidWillAsk Whether Android would still show its permission popup.
   */
  fun onTakePhotoClick(granted: Boolean = false, androidWillAsk: Boolean = true) {
    if (_uiState.value.isPhotoBusy || _uiState.value.isSaving) return
    when {
      granted -> onTakePhoto()
      androidWillAsk -> _uiState.update { it.copy(isCameraConsentOpen = true) }
      else -> _uiState.update { it.copy(isCameraSettingsOpen = true) }
    }
  }

  /** Closes the popup that explains why the camera is needed. */
  fun dismissCameraConsent() {
    _uiState.update { it.copy(isCameraConsentOpen = false) }
  }

  /** Closes the popup telling the user to allow the camera in the phone's settings. */
  fun dismissCameraSettings() {
    _uiState.update { it.copy(isCameraSettingsOpen = false) }
  }

  /**
   * Handles the answer of the Android camera popup. A capture is prepared if the camera was
   * allowed. If it was refused and Android will not ask again (it was refused twice), the popup
   * telling the user to go to the phone's settings is opened.
   *
   * @param granted Whether the user allowed the camera.
   * @param canAskAgain Whether Android would still show its popup; only used when not [granted].
   */
  fun onCameraPermissionResult(granted: Boolean = false, canAskAgain: Boolean = true) {
    if (granted) onTakePhoto()
    else if (!canAskAgain) _uiState.update { it.copy(isCameraSettingsOpen = true) }
  }

  /**
   * Prepares a capture file for the camera. [captureRequests] emits its URI. Ignored while a
   * picture is already being chosen or saved.
   */
  fun onTakePhoto() {
    if (!tryStartBusy()) return
    viewModelScope.launch {
      try {
        val uri = capturedPictureSource.newCaptureUri()
        inFlightCapture = uri
        captureRequestsChannel.send(uri)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isPhotoBusy = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Preparing a file for the camera failed", e)
        _uiState.update {
          it.copy(isPhotoBusy = false, photoErrorMsgRes = R.string.createProfileErrorPhoto)
        }
      }
    }
  }

  /**
   * Stores the picture the camera app just saved.
   *
   * @param uri a URI sent through [captureRequests].
   */
  fun onPictureCaptured(uri: String) {
    if (inFlightCapture == uri) inFlightCapture = null
    // No-op when already busy; covers a result after Android killed the app while the camera was
    // open
    tryStartBusy()
    viewModelScope.launch {
      try {
        val file = capturedPictureSource.read(uri).file
        pendingPhoto
            .saveCapture(uri, file)
            .fold(onSuccess = { showPreview() }, onFailure = { showPhotoError(it) })
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        pendingPhoto.discard(uri)
        showPhotoError(e)
      } finally {
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  /**
   * Deletes the file of a capture the user cancelled. The current photo stays.
   *
   * @param uri a URI sent through [captureRequests].
   */
  fun onCaptureCancelled(uri: String) {
    if (inFlightCapture == uri) inFlightCapture = null
    viewModelScope.launch {
      try {
        pendingPhoto.discard(uri)
      } finally {
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  /**
   * Tells the user that no camera app could be opened and deletes the file prepared for it.
   *
   * @param uri a URI sent through [captureRequests].
   */
  fun onCameraUnavailable(uri: String) {
    Log.e(TAG, "Couldn't open the camera")
    _uiState.update { it.copy(photoErrorMsgRes = R.string.createProfileErrorCamera) }
    onCaptureCancelled(uri)
  }

  /**
   * Removes the chosen photo, so nothing is uploaded with the circle, and shows the initial again.
   * A failure keeps the photo and shows the error popup. Ignored while a picture is being chosen or
   * saved. A remove button on the screen might come later.
   */
  fun onRemovePhoto() {
    if (!tryStartBusy()) return
    viewModelScope.launch {
      try {
        pendingPhoto
            .removePending()
            .fold(
                onSuccess = { showPreview() },
                onFailure = { showPhotoError(it, R.string.createProfileErrorRemovePhoto) },
            )
      } finally {
        _uiState.update { it.copy(isPhotoBusy = false) }
      }
    }
  }

  /**
   * Clears [CreateProfileUIState.photoErrorMsgRes] once the popup showing the error was dismissed.
   */
  fun clearPhotoErrorMsg() {
    _uiState.update { it.copy(photoErrorMsgRes = null) }
  }

  /**
   * Marks the photo busy and clears the last photo error.
   *
   * @return false, changing nothing, when a picture is already being chosen or saved.
   */
  private fun tryStartBusy(): Boolean {
    if (_uiState.value.isPhotoBusy) return false
    _uiState.update { it.copy(isPhotoBusy = true, photoErrorMsgRes = null) }
    return true
  }

  /** Copies the photo shown onto [uiState] after a photo was saved, shown or removed. */
  private fun showPreview() {
    _uiState.update {
      it.copy(
          photoPreviewPath = pendingPhoto.shown?.path,
          photoVersion = pendingPhoto.version,
          photoErrorMsgRes = null,
      )
    }
  }

  /**
   * Shows the popup [messageRes] for [error] and logs it, so a failure on a phone leaves a trace.
   */
  private fun showPhotoError(
      error: Throwable,
      @StringRes messageRes: Int = error.photoErrorMessage(),
  ) {
    Log.e(TAG, "The profile photo operation failed", error)
    _uiState.update { it.copy(photoErrorMsgRes = messageRes) }
  }

  /**
   * Discards the capture the camera has not returned yet. The pending photo stays, so it is still
   * uploaded with the circle.
   */
  override fun onCleared() {
    val inFlight = inFlightCapture ?: return
    cleanupScope.launch { pendingPhoto.discard(inFlight) }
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

private const val TAG = "CreateProfileViewModel"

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
      is ProfileReadError.Network -> R.string.errorOffline
      else -> R.string.createProfileErrorUnknown
    }

/** Maps a photo failure to the popup shown on the create-profile screen. */
@StringRes
private fun Throwable.photoErrorMessage(): Int =
    if (this is PersonPhotoError.CannotPreparePhoto) {
      R.string.createProfileErrorCannotPreparePhoto
    } else {
      R.string.createProfileErrorPhoto
    }
