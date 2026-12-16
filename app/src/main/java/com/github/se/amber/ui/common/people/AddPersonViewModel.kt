// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.media.picture.capturedPersonPictures
import com.github.se.amber.data.media.picture.reader
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State for the add-person dialog.
 *
 * @param isAddPersonOpen Whether the add-person dialog is open.
 * @param isAddingPerson Whether the person typed in the add-person dialog is being saved.
 * @param personFirstName The first name typed in the add-person dialog.
 * @param personLastName The last name typed in the add-person dialog.
 * @param personNickname The nickname typed in the add-person dialog.
 * @param isAddPersonSubmitted Whether the user tapped Add in the add-person dialog, after which an
 *   unfinished name like "Anne-" shows its error too.
 * @param isPersonPhotoBusy Whether an add-person profile photo is being chosen, taken or read.
 * @param personPhotoPreviewPath Local preview file for the optional add-person photo, or null.
 * @param personPhotoErrorMsgRes Toast for the last add-person photo failure, or null when none.
 * @param errorMsgRes Dialog/validation error to show, or null when none.
 */
data class AddPersonUIState(
    val isAddPersonOpen: Boolean = false,
    val isAddingPerson: Boolean = false,
    val personFirstName: String = "",
    val personLastName: String = "",
    val personNickname: String = "",
    val isAddPersonSubmitted: Boolean = false,
    val isPersonPhotoBusy: Boolean = false,
    val personPhotoPreviewPath: String? = null,
    @param:StringRes val personPhotoErrorMsgRes: Int? = null,
    @param:StringRes val errorMsgRes: Int? = null,
) {
  /** Why the first name typed in the add-person dialog is refused; null while it is blank. */
  val personFirstNameError: UiText?
    get() =
        InputValidation.NAME.errorText(
            personFirstName,
            submitted = isAddPersonSubmitted,
            blankRes = null,
            formatRes = R.string.inputErrorNameFormat,
        )

  /** Why the surname typed in the add-person dialog is refused, or null. */
  val personLastNameError: UiText?
    get() =
        InputValidation.OPTIONAL_NAME.errorText(
            personLastName,
            submitted = isAddPersonSubmitted,
            formatRes = R.string.inputErrorNameFormat,
        )

  /** Why the nickname typed in the add-person dialog is refused, or null. */
  val personNicknameError: UiText?
    get() =
        InputValidation.OPTIONAL_NAME.errorText(
            personNickname,
            submitted = isAddPersonSubmitted,
            formatRes = R.string.inputErrorNameFormat,
        )

  /**
   * Whether the add-person dialog's Add button is enabled: a first name is typed, no field shows an
   * error, and no person is being saved. An unfinished name keeps it enabled until it is tapped, so
   * that its error shows then instead of while the user is still typing.
   */
  val canAddPerson: Boolean
    get() =
        !isAddingPerson &&
            personFirstName.isNotBlank() &&
            personFirstNameError == null &&
            personLastNameError == null &&
            personNicknameError == null

  /** Whether the names typed in the add-person dialog can be saved as they are. */
  val arePersonNamesValid: Boolean
    get() =
        InputValidation.NAME.isValid(personFirstName) &&
            InputValidation.OPTIONAL_NAME.isValid(personLastName) &&
            InputValidation.OPTIONAL_NAME.isValid(personNickname)
}

/**
 * Owns add-person dialog state and actions so upload screens can use it without a media ViewModel.
 *
 * @param circleRepo Saves the new person into the care circle.
 * @param photoRepository Uploads an optional add-person profile photo after the person is created.
 * @param pictureReader Reads a picture chosen in the gallery for the add-person draft.
 * @param capturedPictureSource Creates, reads and discards camera files for the add-person draft.
 * @param connectivityMonitor Tells whether an add-person photo can be sent.
 * @param cleanupScope Where draft photo cleanup finishes after the screen is left.
 * @param ioDispatcher Dispatcher used to delete a gallery draft file that is no longer needed.
 */
class AddPersonViewModel(
    private val circleRepo: CareCircleRepository = CareCircleRepositoryProvider.default.repository,
    photoRepository: PersonPhotoRepository? = null,
    pictureReader: SelectedPictureReader? = null,
    capturedPictureSource: CapturedPictureSource? = null,
    connectivityMonitor: ConnectivityMonitor? = null,
    private val cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
  private val photos by lazy { photoRepository ?: PersonPhotoRepositoryProvider.default.repository }
  private val connectivity by lazy {
    connectivityMonitor ?: ConnectivityMonitorProvider.default.monitor
  }
  private val personPictureReader by lazy { pictureReader ?: reader }
  private val personCaptures by lazy { capturedPictureSource ?: capturedPersonPictures }

  private val _uiState = MutableStateFlow(AddPersonUIState())
  val uiState: StateFlow<AddPersonUIState> = _uiState.asStateFlow()

  private val personAddedChannel = Channel<Person>(Channel.BUFFERED)

  /** Emits each person once they are saved, for the screen to tag them. */
  val personAdded: Flow<Person> = personAddedChannel.receiveAsFlow()

  private val personCaptureRequestsChannel = Channel<String>(Channel.BUFFERED)

  /**
   * Capture URIs the camera app should write to for the add-person draft; the dialog launches the
   * camera for each.
   */
  val personCaptureRequests: Flow<String> = personCaptureRequestsChannel.receiveAsFlow()

  /** Local file kept as the optional add-person photo until [addPerson] uploads it. */
  private var personPhotoDraftFile: File? = null

  /**
   * Capture URI whose picture is the current add-person draft, or null when it is a gallery file.
   */
  private var personPhotoDraftCaptureUri: String? = null

  /**
   * Capture URI handed to the camera that has not come back yet, so [onCleared] can discard it if
   * the screen goes away before the result.
   */
  private var personPhotoInFlightCapture: String? = null

  fun onAddPerson() {
    _uiState.update { it.copy(isAddPersonOpen = true) }
  }

  /**
   * Marks the dialog closed without discarding the photo draft. Used by tests that send a late
   * camera result after the dialog was already closed another way.
   */
  fun markClosedWithoutCleanup() {
    _uiState.update { it.copy(isAddPersonOpen = false) }
  }

  fun dismissAddPerson() {
    if (_uiState.value.isAddingPerson) return
    clearPersonPhotoDraft()
    _uiState.update {
      it.copy(
          isAddPersonOpen = false,
          personFirstName = "",
          personLastName = "",
          personNickname = "",
          isAddPersonSubmitted = false,
          isPersonPhotoBusy = false,
          personPhotoPreviewPath = null,
          personPhotoErrorMsgRes = null,
          errorMsgRes = null,
      )
    }
  }

  fun clearErrorMsg() {
    _uiState.update { it.copy(errorMsgRes = null) }
  }

  /** Updates the first name typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonFirstName(firstName: String) {
    _uiState.update { it.copy(personFirstName = InputValidation.NAME.clean(firstName)) }
  }

  /** Updates the surname typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonLastName(lastName: String) {
    _uiState.update { it.copy(personLastName = InputValidation.NAME.clean(lastName)) }
  }

  /** Updates the nickname typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonNickname(nickname: String) {
    _uiState.update { it.copy(personNickname = InputValidation.NAME.clean(nickname)) }
  }

  /**
   * Marks the add-person photo busy so the gallery can open.
   *
   * @return false, changing nothing, when a picture is already being chosen, a person is being
   *   saved, or the dialog is closed. The dialog opens the picker only when this returns true.
   */
  fun onOpenPersonGallery(): Boolean = tryStartPersonPhotoBusy()

  /** The gallery picker could not be opened. Clears [AddPersonUIState.isPersonPhotoBusy]. */
  fun onPersonGalleryUnavailable() {
    Log.e(TAG, "Couldn't open the gallery for the add-person photo")
    _uiState.update { it.copy(isPersonPhotoBusy = false) }
  }

  /**
   * The gallery picker came back for the add-person draft.
   *
   * [uri] null means the user dismissed it: only [AddPersonUIState.isPersonPhotoBusy] is cleared. A
   * URI is kept locally as the draft until [addPerson] uploads it with setPhoto.
   */
  fun onPersonGalleryResult(uri: String?) {
    if (uri == null) {
      _uiState.update { it.copy(isPersonPhotoBusy = false) }
      return
    }
    if (!acceptPersonPhotoResult()) return
    viewModelScope.launch {
      try {
        val file = personPictureReader.read(uri).file
        if (!_uiState.value.isAddPersonOpen) {
          deletePersonPhotoFile(file)
          return@launch
        }
        rememberPersonPhotoDraft(file = file, captureUri = null)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        showPersonPhotoError(e)
      } finally {
        _uiState.update { it.copy(isPersonPhotoBusy = false) }
      }
    }
  }

  /**
   * Prepares a capture file for the add-person camera. [personCaptureRequests] emits its URI.
   * Ignored while a picture is already being chosen, a person is being saved, or the dialog is
   * closed.
   */
  fun onTakePersonPhoto() {
    if (!tryStartPersonPhotoBusy()) return
    viewModelScope.launch {
      try {
        val uri = personCaptures.newCaptureUri(keeping = personPhotoDraftCaptureUri)
        if (!_uiState.value.isAddPersonOpen) {
          cleanupScope.launch { discardPersonCapture(uri) }
          return@launch
        }
        personPhotoInFlightCapture = uri
        personCaptureRequestsChannel.send(uri)
      } catch (e: CancellationException) {
        _uiState.update { it.copy(isPersonPhotoBusy = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Preparing a file for the add-person camera failed", e)
        _uiState.update {
          it.copy(
              isPersonPhotoBusy = false,
              personPhotoErrorMsgRes = R.string.createProfileErrorPhoto,
          )
        }
      }
    }
  }

  /**
   * Stores the picture the camera app just saved as the add-person draft. Ignored unless [uri] is
   * the capture the camera was last launched with.
   *
   * @param uri a URI sent through [personCaptureRequests].
   */
  fun onPersonPictureCaptured(uri: String) {
    if (personPhotoInFlightCapture != uri) return
    personPhotoInFlightCapture = null
    if (!acceptPersonPhotoResult()) {
      viewModelScope.launch { discardPersonCapture(uri) }
      return
    }
    viewModelScope.launch {
      try {
        val file = personCaptures.read(uri).file
        if (!_uiState.value.isAddPersonOpen) {
          cleanupScope.launch { discardPersonCapture(uri) }
          return@launch
        }
        rememberPersonPhotoDraft(file = file, captureUri = uri)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        discardPersonCapture(uri)
        showPersonPhotoError(e)
      } finally {
        _uiState.update { it.copy(isPersonPhotoBusy = false) }
      }
    }
  }

  /**
   * Deletes the file of an add-person capture the user cancelled. The current draft stays. Ignored
   * unless [uri] is the capture the camera was last launched with.
   *
   * @param uri a URI sent through [personCaptureRequests].
   */
  fun onPersonCaptureCancelled(uri: String) {
    if (personPhotoInFlightCapture != uri) return
    personPhotoInFlightCapture = null
    viewModelScope.launch {
      try {
        discardPersonCapture(uri)
      } finally {
        _uiState.update { it.copy(isPersonPhotoBusy = false) }
      }
    }
  }

  /**
   * Tells the user that no camera app could be opened and deletes the file prepared for it.
   *
   * @param uri a URI sent through [personCaptureRequests].
   */
  fun onPersonCameraUnavailable(uri: String) {
    if (personPhotoInFlightCapture != uri) return
    Log.e(TAG, "Couldn't open the camera for the add-person photo")
    _uiState.update { it.copy(personPhotoErrorMsgRes = R.string.createProfileErrorCamera) }
    onPersonCaptureCancelled(uri)
  }

  /** Clears [AddPersonUIState.personPhotoErrorMsgRes] once the toast was shown. */
  fun clearPersonPhotoErrorMsg() {
    _uiState.update { it.copy(personPhotoErrorMsgRes = null) }
  }

  /**
   * Saves a person in the care circle and emits them on [personAdded] for the screen to tag.
   * Offline, a person without a photo is saved and sent once back online; one with a photo isn't
   * saved, and the dialog keeps the photo.
   *
   * @param circle the care circle to add into, or null when it is still loading.
   */
  fun addPerson(circle: CareCircle?) {
    val loaded =
        circle
            ?: run {
              setErrorMsg(R.string.uploadMediaErrorStillLoading)
              return
            }
    val state = _uiState.value
    if (state.isAddingPerson || state.isPersonPhotoBusy) return
    if (state.personFirstName.isBlank()) {
      setErrorMsg(R.string.uploadMediaErrorFirstNameRequired)
      return
    }
    if (!state.arePersonNamesValid) {
      _uiState.update { it.copy(isAddPersonSubmitted = true) }
      setErrorMsg(R.string.uploadMediaErrorInvalidPersonName)
      return
    }
    if (personPhotoDraftFile != null && !connectivity.isOnline.value) {
      setErrorMsg(R.string.uploadMediaErrorPersonPhotoOffline)
      return
    }
    _uiState.update { it.copy(isAddingPerson = true) }
    viewModelScope.launch {
      try {
        circleRepo
            .addPerson(
                loaded.id,
                Person(
                    firstName = state.personFirstName.trim(),
                    lastName = state.personLastName.trim(),
                    nickname = state.personNickname.trim(),
                ),
            )
            .onSuccess { person ->
              personAddedChannel.send(person)
              val photoErrorMsgRes = uploadPersonPhotoDraft(loaded, person.id)
              clearPersonPhotoDraft()
              _uiState.update {
                it.copy(
                    isAddPersonOpen = false,
                    isAddingPerson = false,
                    personFirstName = "",
                    personLastName = "",
                    personNickname = "",
                    isAddPersonSubmitted = false,
                    isPersonPhotoBusy = false,
                    personPhotoPreviewPath = null,
                    personPhotoErrorMsgRes = photoErrorMsgRes,
                    errorMsgRes = null,
                )
              }
            }
            .onFailure {
              Log.e(TAG, "Adding the person failed", it)
              setErrorMsg(R.string.uploadMediaErrorAddPerson)
            }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Adding the person failed", e)
        setErrorMsg(R.string.uploadMediaErrorAddPerson)
      } finally {
        _uiState.update { it.copy(isAddingPerson = false) }
      }
    }
  }

  override fun onCleared() {
    clearPersonPhotoDraft()
  }

  private fun setErrorMsg(@StringRes errorMsgRes: Int) {
    _uiState.update { it.copy(errorMsgRes = errorMsgRes) }
  }

  private fun tryStartPersonPhotoBusy(): Boolean {
    val current = _uiState.value
    if (current.isPersonPhotoBusy || current.isAddingPerson || !current.isAddPersonOpen)
        return false
    _uiState.update { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
    return true
  }

  private fun acceptPersonPhotoResult(): Boolean {
    val current = _uiState.value
    if (current.isAddingPerson || !current.isAddPersonOpen) {
      _uiState.update { it.copy(isPersonPhotoBusy = false) }
      return false
    }
    if (!current.isPersonPhotoBusy) {
      _uiState.update { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
    }
    return true
  }

  private suspend fun uploadPersonPhotoDraft(circle: CareCircle, personId: String): Int? {
    val draft = personPhotoDraftFile ?: return null
    val error =
        try {
          photos.setPhoto(circle, personId, draft).exceptionOrNull()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          e
        }
    error ?: return null
    Log.e(TAG, "Setting the person's photo failed", error)
    return error.personPhotoErrorMessage()
  }

  private fun rememberPersonPhotoDraft(file: File, captureUri: String?) {
    val previousCapture = personPhotoDraftCaptureUri
    val previousFile = personPhotoDraftFile
    personPhotoDraftCaptureUri = captureUri
    personPhotoDraftFile = file
    _uiState.update { it.copy(personPhotoPreviewPath = file.path, personPhotoErrorMsgRes = null) }
    cleanupScope.launch {
      if (previousCapture != null && previousCapture != captureUri) {
        discardPersonCapture(previousCapture)
      } else if (previousCapture == null && previousFile != null && previousFile != file) {
        deletePersonPhotoFile(previousFile)
      }
    }
  }

  private fun clearPersonPhotoDraft() {
    val inFlight = personPhotoInFlightCapture
    val capture = personPhotoDraftCaptureUri
    val file = personPhotoDraftFile
    personPhotoInFlightCapture = null
    personPhotoDraftCaptureUri = null
    personPhotoDraftFile = null
    cleanupScope.launch {
      if (inFlight != null && inFlight != capture) discardPersonCapture(inFlight)
      if (capture != null) discardPersonCapture(capture)
      else if (file != null) deletePersonPhotoFile(file)
    }
  }

  private suspend fun discardPersonCapture(uri: String) {
    try {
      personCaptures.discard(uri)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Couldn't discard the add-person capture", e)
    }
  }

  private suspend fun deletePersonPhotoFile(file: File) {
    withContext(ioDispatcher) { file.delete() }
  }

  private fun showPersonPhotoError(error: Throwable) {
    Log.e(TAG, "Couldn't keep the add-person photo", error)
    _uiState.update { it.copy(personPhotoErrorMsgRes = error.personPhotoErrorMessage()) }
  }

  private companion object {
    const val TAG = "AddPersonViewModel"
  }
}

/** Maps an add-person photo failure to the toast shown on the upload screens. */
@StringRes
private fun Throwable.personPhotoErrorMessage(): Int =
    if (this is PersonPhotoError.CannotPreparePhoto) {
      R.string.createProfileErrorCannotPreparePhoto
    } else {
      R.string.createProfileErrorPhoto
    }
