// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import android.util.Log
import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.validation.InputValidation
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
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
 * Owns add-person dialog state and actions so upload ViewModels do not hold that draft themselves.
 */
class AddPersonController(
    private val scope: CoroutineScope,
    private val cleanupScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val circleRepo: CareCircleRepository,
    private val photos: Lazy<PersonPhotoRepository>,
    private val connectivity: Lazy<ConnectivityMonitor>,
    private val personPictureReader: Lazy<SelectedPictureReader>,
    private val personCaptures: Lazy<CapturedPictureSource>,
    private val getCircle: () -> CareCircle?,
    private val setErrorMsg: (Int) -> Unit,
    private val onPersonCreated: (Person) -> Unit,
) {
  private val _state = MutableStateFlow(AddPersonUIState())
  val state: StateFlow<AddPersonUIState> = _state.asStateFlow()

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
    _state.update { it.copy(isAddPersonOpen = true) }
  }

  /**
   * Marks the dialog closed without discarding the photo draft. Used by tests that send a late
   * camera result after the dialog was already closed another way.
   */
  fun markClosedWithoutCleanup() {
    _state.update { it.copy(isAddPersonOpen = false) }
  }

  fun dismissAddPerson() {
    if (_state.value.isAddingPerson) return
    clearPersonPhotoDraft()
    _state.update {
      it.copy(
          isAddPersonOpen = false,
          personFirstName = "",
          personLastName = "",
          personNickname = "",
          isAddPersonSubmitted = false,
          isPersonPhotoBusy = false,
          personPhotoPreviewPath = null,
          personPhotoErrorMsgRes = null,
      )
    }
  }

  /** Updates the first name typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonFirstName(firstName: String) {
    _state.update { it.copy(personFirstName = InputValidation.NAME.clean(firstName)) }
  }

  /** Updates the surname typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonLastName(lastName: String) {
    _state.update { it.copy(personLastName = InputValidation.NAME.clean(lastName)) }
  }

  /** Updates the nickname typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonNickname(nickname: String) {
    _state.update { it.copy(personNickname = InputValidation.NAME.clean(nickname)) }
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
    _state.update { it.copy(isPersonPhotoBusy = false) }
  }

  /**
   * The gallery picker came back for the add-person draft.
   *
   * [uri] null means the user dismissed it: only [AddPersonUIState.isPersonPhotoBusy] is cleared. A
   * URI is kept locally as the draft until [addPerson] uploads it with setPhoto.
   */
  fun onPersonGalleryResult(uri: String?) {
    if (uri == null) {
      _state.update { it.copy(isPersonPhotoBusy = false) }
      return
    }
    if (!acceptPersonPhotoResult()) return
    scope.launch {
      try {
        val file = personPictureReader.value.read(uri).file
        if (!_state.value.isAddPersonOpen) {
          deletePersonPhotoFile(file)
          return@launch
        }
        rememberPersonPhotoDraft(file = file, captureUri = null)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        showPersonPhotoError(e)
      } finally {
        _state.update { it.copy(isPersonPhotoBusy = false) }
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
    scope.launch {
      try {
        val uri = personCaptures.value.newCaptureUri(keeping = personPhotoDraftCaptureUri)
        if (!_state.value.isAddPersonOpen) {
          cleanupScope.launch { discardPersonCapture(uri) }
          return@launch
        }
        personPhotoInFlightCapture = uri
        personCaptureRequestsChannel.send(uri)
      } catch (e: CancellationException) {
        _state.update { it.copy(isPersonPhotoBusy = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Preparing a file for the add-person camera failed", e)
        _state.update {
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
      scope.launch { discardPersonCapture(uri) }
      return
    }
    scope.launch {
      try {
        val file = personCaptures.value.read(uri).file
        if (!_state.value.isAddPersonOpen) {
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
        _state.update { it.copy(isPersonPhotoBusy = false) }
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
    scope.launch {
      try {
        discardPersonCapture(uri)
      } finally {
        _state.update { it.copy(isPersonPhotoBusy = false) }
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
    _state.update { it.copy(personPhotoErrorMsgRes = R.string.createProfileErrorCamera) }
    onPersonCaptureCancelled(uri)
  }

  /** Clears [AddPersonUIState.personPhotoErrorMsgRes] once the toast was shown. */
  fun clearPersonPhotoErrorMsg() {
    _state.update { it.copy(personPhotoErrorMsgRes = null) }
  }

  /**
   * Saves a person in the care circle and makes them available for media tagging. Offline, a person
   * without a photo is saved and sent once back online; one with a photo isn't saved, and the
   * dialog keeps the photo.
   */
  fun addPerson() {
    val loaded =
        getCircle()
            ?: run {
              setErrorMsg(R.string.uploadMediaErrorStillLoading)
              return
            }
    val state = _state.value
    if (state.isAddingPerson || state.isPersonPhotoBusy) return
    if (state.personFirstName.isBlank()) {
      setErrorMsg(R.string.uploadMediaErrorFirstNameRequired)
      return
    }
    if (!state.arePersonNamesValid) {
      _state.update { it.copy(isAddPersonSubmitted = true) }
      setErrorMsg(R.string.uploadMediaErrorInvalidPersonName)
      return
    }
    if (personPhotoDraftFile != null && !connectivity.value.isOnline.value) {
      setErrorMsg(R.string.uploadMediaErrorPersonPhotoOffline)
      return
    }
    _state.update { it.copy(isAddingPerson = true) }
    scope.launch {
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
              onPersonCreated(person)
              val photoErrorMsgRes = uploadPersonPhotoDraft(loaded, person.id)
              clearPersonPhotoDraft()
              _state.update {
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
        _state.update { it.copy(isAddingPerson = false) }
      }
    }
  }

  /** Deletes the optional add-person draft when the screen leaves. */
  fun onCleared() {
    clearPersonPhotoDraft()
  }

  private fun tryStartPersonPhotoBusy(): Boolean {
    val current = _state.value
    if (current.isPersonPhotoBusy || current.isAddingPerson || !current.isAddPersonOpen)
        return false
    _state.update { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
    return true
  }

  private fun acceptPersonPhotoResult(): Boolean {
    val current = _state.value
    if (current.isAddingPerson || !current.isAddPersonOpen) {
      _state.update { it.copy(isPersonPhotoBusy = false) }
      return false
    }
    if (!current.isPersonPhotoBusy) {
      _state.update { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
    }
    return true
  }

  private suspend fun uploadPersonPhotoDraft(circle: CareCircle, personId: String): Int? {
    val draft = personPhotoDraftFile ?: return null
    val error =
        try {
          photos.value.setPhoto(circle, personId, draft).exceptionOrNull()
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
    _state.update { it.copy(personPhotoPreviewPath = file.path, personPhotoErrorMsgRes = null) }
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
      personCaptures.value.discard(uri)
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
    _state.update { it.copy(personPhotoErrorMsgRes = error.personPhotoErrorMessage()) }
  }

  private companion object {
    const val TAG = "AddPersonController"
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
