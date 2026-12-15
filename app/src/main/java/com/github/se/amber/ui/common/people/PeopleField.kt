// Written by Alaabrine, with assistance from Cursor.
// Extracted from MediaViewModel (LaMaier, MeiliV, Viktor Jurczenko, Yuhan YANG, Neha Chakraborty).

package com.github.se.amber.ui.common.people

import android.util.Log
import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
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
 * Who is picked, and the add-person dialog fields when that flow is used. Any ViewModel can hold a
 * [PeopleField] and show its [PeopleField.state].
 *
 * @param selectedIds The IDs currently selected (tagged people, attendees, …).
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
 */
data class PeopleUIState(
    val selectedIds: Set<String> = emptySet(),
    val isAddPersonOpen: Boolean = false,
    val isAddingPerson: Boolean = false,
    val personFirstName: String = "",
    val personLastName: String = "",
    val personNickname: String = "",
    val isAddPersonSubmitted: Boolean = false,
    val isPersonPhotoBusy: Boolean = false,
    val personPhotoPreviewPath: String? = null,
    @param:StringRes val personPhotoErrorMsgRes: Int? = null,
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
 * A people picker: who is selected, and optionally the add-person dialog (names + photo). Any
 * ViewModel can hold one and show its [state]. Appointments can use selection only and never open
 * the dialog.
 *
 * @param circleRepo Saves a new person into the care circle.
 * @param scope Where add-person and photo work runs, usually the holder's `viewModelScope`.
 * @param getCircle The care circle to add a person to; null while it is still loading.
 * @param onPersonSaved Called after [circleRepo] saved a person, so the holder can put them in its
 *   local circle copy (e.g. for tagging chips).
 * @param onError Shows a user-visible error, as a string resource (e.g. on the host screen).
 * @param photoRepository Uploads an optional add-person profile photo after the person is created.
 * @param pictureReader Reads a picture chosen in the gallery for the add-person draft.
 * @param capturedPictureSource Creates, reads and discards camera files for the add-person draft.
 * @param cleanupScope Where draft cleanup finishes after the holder is cleared.
 * @param ioDispatcher Dispatcher used to delete a gallery draft file that is no longer needed.
 * @param connectivityMonitor Tells whether an add-person photo can be sent. Null uses the app's.
 * @param initial The state the field starts with, e.g. restored selected IDs.
 * @param stillLoadingErrorRes Shown when [addPerson] runs before [getCircle] returns a circle.
 */
class PeopleField(
    private val circleRepo: CareCircleRepository,
    private val scope: CoroutineScope,
    private val getCircle: () -> CareCircle?,
    private val onPersonSaved: (Person) -> Unit,
    private val onError: (Int) -> Unit,
    photoRepository: PersonPhotoRepository? = null,
    pictureReader: SelectedPictureReader? = null,
    capturedPictureSource: CapturedPictureSource? = null,
    private val cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    connectivityMonitor: ConnectivityMonitor? = null,
    initial: PeopleUIState = PeopleUIState(),
    @param:StringRes private val stillLoadingErrorRes: Int = R.string.uploadMediaErrorStillLoading,
) {
  /**
   * Resolved only when an add-person photo is chosen or uploaded, so holders that never touch that
   * path do not need Firebase.
   */
  private val photos by lazy { photoRepository ?: PersonPhotoRepositoryProvider.default.repository }
  private val connectivity by lazy {
    connectivityMonitor ?: ConnectivityMonitorProvider.default.monitor
  }
  private val personPictureReader by lazy { pictureReader ?: reader }
  private val personCaptures by lazy { capturedPictureSource ?: capturedPersonPictures }

  private val _state = MutableStateFlow(initial)
  val state: StateFlow<PeopleUIState> = _state.asStateFlow()

  private val personCaptureRequestsChannel = Channel<String>(Channel.BUFFERED)

  /**
   * Capture URIs the camera app should write to for the add-person draft; the dialog launches the
   * camera for each.
   */
  val personCaptureRequests: Flow<String> = personCaptureRequestsChannel.receiveAsFlow()

  /**
   * Local file kept as the optional add-person photo until [addPerson] uploads it with
   * [PersonPhotoRepository.setPhoto].
   */
  private var personPhotoDraftFile: File? = null

  /**
   * Capture URI whose picture is the current add-person draft, or null when it is a gallery file.
   */
  private var personPhotoDraftCaptureUri: String? = null

  /**
   * Capture URI handed to the camera that has not come back yet, so [onCleared] can discard it if
   * the holder goes away before the result.
   */
  private var personPhotoInFlightCapture: String? = null

  /** Adds [id] to the selection, or removes it if already selected. */
  fun toggle(id: String) {
    _state.update { state ->
      val updated = if (id in state.selectedIds) state.selectedIds - id else state.selectedIds + id
      state.copy(selectedIds = updated)
    }
  }

  /** Ensures [id] is selected. */
  fun select(id: String) {
    _state.update { it.copy(selectedIds = it.selectedIds + id) }
  }

  /** Opens the add-person dialog. */
  fun openAddPerson() {
    _state.update { it.copy(isAddPersonOpen = true) }
  }

  /** Closes the add-person dialog and clears its fields and photo draft. */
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

  /**
   * Closes the dialog in state only, without clearing the photo draft. Used by tests that simulate
   * a closed UI while a capture is still in flight.
   */
  internal fun markClosedWithoutCleanup() {
    _state.update { it.copy(isAddPersonOpen = false) }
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

  /** The gallery picker could not be opened. Clears [PeopleUIState.isPersonPhotoBusy]. */
  fun onPersonGalleryUnavailable() {
    Log.e(TAG, "Couldn't open the gallery for the add-person photo")
    _state.update { it.copy(isPersonPhotoBusy = false) }
  }

  /**
   * The gallery picker came back for the add-person draft.
   *
   * [uri] null means the user dismissed it: only [PeopleUIState.isPersonPhotoBusy] is cleared. A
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
        val file = personPictureReader.read(uri).file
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
        val uri = personCaptures.newCaptureUri(keeping = personPhotoDraftCaptureUri)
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
        val file = personCaptures.read(uri).file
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

  /** Clears [PeopleUIState.personPhotoErrorMsgRes] once the toast was shown. */
  fun clearPersonPhotoErrorMsg() {
    _state.update { it.copy(personPhotoErrorMsgRes = null) }
  }

  /**
   * Saves a person in the care circle and selects them. Offline, a person without a photo is saved
   * and sent once back online; one with a photo isn't saved, and the dialog keeps the photo.
   */
  fun addPerson() {
    val loaded =
        getCircle()
            ?: run {
              onError(stillLoadingErrorRes)
              return
            }
    val state = _state.value
    if (state.isAddingPerson || state.isPersonPhotoBusy) return
    if (state.personFirstName.isBlank()) {
      onError(R.string.uploadMediaErrorFirstNameRequired)
      return
    }
    if (!state.arePersonNamesValid) {
      _state.update { it.copy(isAddPersonSubmitted = true) }
      onError(R.string.uploadMediaErrorInvalidPersonName)
      return
    }
    // The photo upload waits for the server and can't be queued. Offline it would fail after a
    // minute, once the person is saved, and its draft would be lost. Keep the dialog as it is.
    if (personPhotoDraftFile != null && !connectivity.isOnline.value) {
      onError(R.string.uploadMediaErrorPersonPhotoOffline)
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
              onPersonSaved(person)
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
                    selectedIds = it.selectedIds + person.id,
                )
              }
            }
            .onFailure {
              Log.e(TAG, "Adding the person failed", it)
              onError(R.string.uploadMediaErrorAddPerson)
            }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Adding the person failed", e)
        onError(R.string.uploadMediaErrorAddPerson)
      } finally {
        _state.update { it.copy(isAddingPerson = false) }
      }
    }
  }

  /** Deletes the optional add-person draft when the holder leaves. */
  fun onCleared() {
    clearPersonPhotoDraft()
  }

  /**
   * Marks the add-person photo busy and clears the last photo error.
   *
   * @return false, changing nothing, when a picture is already being chosen, a person is being
   *   saved, or the dialog is closed.
   */
  private fun tryStartPersonPhotoBusy(): Boolean {
    val current = _state.value
    if (current.isPersonPhotoBusy || current.isAddingPerson || !current.isAddPersonOpen) {
      return false
    }
    _state.update { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
    return true
  }

  /**
   * Accepts a gallery or camera result for the add-person draft. Marks busy when it was not
   * already, and ignores the result when the dialog is closed or a person is being saved.
   */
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

  /**
   * Uploads the optional draft with [PersonPhotoRepository.setPhoto]. Person creation already
   * succeeded: a photo failure, returned or thrown, only yields a toastable resource.
   *
   * @param circle the care circle the new person belongs to.
   * @param personId the id of the person that was just created.
   * @return toastable string resource id, or null when there is no draft or upload succeeded.
   */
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

  /**
   * Keeps a picture as the local draft preview, replacing any previous draft. The previous draft is
   * deleted on [cleanupScope].
   *
   * @param file the local copy of the picture, shown as the preview.
   * @param captureUri the add-person capture behind [file], or null when it came from the gallery.
   */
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

  /** Clears draft references and deletes the local files on [cleanupScope]. */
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

  /**
   * Deletes an add-person capture. A failure is only logged: the user can't act.
   *
   * @param uri the capture URI returned by [CapturedPictureSource.newCaptureUri].
   */
  private suspend fun discardPersonCapture(uri: String) {
    try {
      personCaptures.discard(uri)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Couldn't discard the add-person capture", e)
    }
  }

  /**
   * Deletes a gallery draft on [ioDispatcher].
   *
   * @param file the local copy of the gallery picture to delete.
   */
  private suspend fun deletePersonPhotoFile(file: File) {
    withContext(ioDispatcher) { file.delete() }
  }

  /**
   * Logs an error and shows the generic add-person photo toast.
   *
   * @param error the failure that prevented the picture from being kept.
   */
  private fun showPersonPhotoError(error: Throwable) {
    Log.e(TAG, "Couldn't keep the add-person photo", error)
    _state.update { it.copy(personPhotoErrorMsgRes = error.personPhotoErrorMessage()) }
  }

  private companion object {
    const val TAG = "PeopleField"
  }
}

/** Maps an add-person photo failure to the toast shown with the add-person dialog. */
@StringRes
private fun Throwable.personPhotoErrorMessage(): Int =
    if (this is PersonPhotoError.CannotPreparePhoto) {
      R.string.createProfileErrorCannotPreparePhoto
    } else {
      R.string.createProfileErrorPhoto
    }
