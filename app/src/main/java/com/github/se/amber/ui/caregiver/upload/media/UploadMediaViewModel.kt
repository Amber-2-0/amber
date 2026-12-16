// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.location.PlaceSearchRepositoryProvider
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.media.picture.capturedPersonPictures
import com.github.se.amber.data.media.picture.reader
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.displayNameOf
import com.github.se.amber.model.circle.taggableIds
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.common.location.LocationField
import com.github.se.amber.ui.common.location.pickablePlaces
import com.github.se.amber.ui.utils.UiText
import java.io.File
import java.time.Clock
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The date a new media starts with: the current year, without a month or a day.
 *
 * @param clock gives the current year. Defaults to the phone's.
 */
internal fun currentYearDate(clock: Clock = Clock.systemDefaultZone()): MemoryDate =
    MemoryDate(LocalDate.now(clock).year)

/**
 * Manages the state and user actions common to every upload screen (text, picture, audio): loading
 * the care circle and its members, the description, the date, the place, the people shown, the
 * add-person dialog and the upload itself.
 *
 * A subclass supplies what depends on the kind of media: its initial state ([initialState]), what
 * its content must contain ([checkContent]), its file ([fileOf]) and its [MediaItem]
 * ([createItem]). It adds its own functions and state fields (e.g. selecting a picture).
 *
 * @param S The state type of the screen.
 * @param initialState The state the screen starts with.
 * @param mediaRepo The repository used to create and upload media items.
 * @param authRepo The repository used to access the currently authenticated user.
 * @param profileRepo The repository used to load the authenticated user's profile.
 * @param circleRepo The repository used to load the user's care circle.
 * @param placeRepo The repository used to find real places from what the user types.
 * @param photoRepository Uploads an optional add-person profile photo after the person is created.
 * @param pictureReader Reads a picture chosen in the gallery for the add-person draft.
 * @param capturedPictureSource Creates, reads and discards camera files for the add-person draft.
 * @param cleanupScope Where [cancel] finishes its cleanup. It is not the ViewModel's own scope,
 *   which ends as soon as the screen is left, and cancel is usually followed by leaving the screen.
 * @param clock Gives the current time and time zone, e.g. for [defaultDate] and the creation time
 *   of a media. Defaults to the phone's.
 * @param ioDispatcher Dispatcher used to delete a gallery draft file that is no longer needed.
 * @param connectivityMonitor Tells whether an add-person photo can be sent. Null uses the app's,
 *   built only when a person with a photo is added.
 */
abstract class MediaViewModel<S : MediaUIState<S>>(
    initialState: S,
    protected val mediaRepo: MediaRepository = MediaRepositoryProvider.default.repository,
    protected val authRepo: AuthRepository = AuthRepositoryProvider.default.repository,
    protected val profileRepo: ProfileRepository = ProfileRepositoryProvider.default.repository,
    protected val circleRepo: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
    protected val activeCircleRepo: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    protected val placeRepo: PlaceSearchRepository =
        PlaceSearchRepositoryProvider.default.repository,
    photoRepository: PersonPhotoRepository? = null,
    pictureReader: SelectedPictureReader? = null,
    capturedPictureSource: CapturedPictureSource? = null,
    private val cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    protected val clock: Clock = Clock.systemDefaultZone(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    connectivityMonitor: ConnectivityMonitor? = null,
) : ViewModel() {
  /** The date shown when none is picked: the current year. */
  val defaultDate: MemoryDate
    get() = currentYearDate(clock)

  /**
   * Resolved only when an add-person photo is chosen or uploaded, so subclass unit tests that never
   * touch that path do not need Firebase.
   */
  private val photos by lazy { photoRepository ?: PersonPhotoRepositoryProvider.default.repository }
  private val connectivity by lazy {
    connectivityMonitor ?: ConnectivityMonitorProvider.default.monitor
  }
  private val personPictureReader by lazy { pictureReader ?: reader }
  private val personCaptures by lazy { capturedPictureSource ?: capturedPersonPictures }

  /** Writable state, for the subclass to update its own fields. */
  protected val _uiState = MutableStateFlow(initialState)
  val uiState: StateFlow<S> = _uiState.asStateFlow()
  private val uploadCircle =
      UploadCircle(authRepo, profileRepo, activeCircleRepo, circleRepo, viewModelScope) {
        setErrorMsg(it)
      }
  val careCircle: StateFlow<CareCircle?> = uploadCircle.circle
  /**
   * Whether the people who can be tagged are still loading (the circle, then its members'
   * profiles). False once they are loaded or the circle failed to load.
   */
  val isLoadingPeople: StateFlow<Boolean> = uploadCircle.isLoading
  /**
   * “Upload finished, navigate away” is an event: it should happen once and then be gone. A Channel
   * is built for that.
   */
  private val _events = Channel<MediaEvent>(Channel.BUFFERED)
  val events: Flow<MediaEvent> = _events.receiveAsFlow()
  /** The place field: what the user types, the places it matches, and the place picked. */
  private val locationField = LocationField(placeRepo, viewModelScope, initialState.common.location)

  private val personCaptureRequestsChannel = Channel<String>(Channel.BUFFERED)

  /**
   * Capture URIs the camera app should write to for the add-person draft; the dialog launches the
   * camera for each.
   */
  val personCaptureRequests: Flow<String> = personCaptureRequestsChannel.receiveAsFlow()

  /**
   * Local file kept as the optional add-person photo until [addPerson] uploads it with
   * [PersonPhotoRepository.setPhoto]. Not the signed-in user's pending onboarding photo.
   */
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

  // id -> label shown on the "who is involved" chips.
  // All the names in the care circle are clickable, using chips.
  // This prevents spelling mistakes and the omission of separators, making the code more robust.
  /**
   * People available for tagging, keyed by person ID and displayed by name. Empty until both the
   * circle and its members' profiles are loaded, so no chip shows a placeholder while loading.
   *
   * A name is user data ([UiText.Dynamic]); a member whose profile can't be read is labelled with
   * [unknownMemberLabel], which is app text.
   */
  val involvedOptions: StateFlow<Map<String, UiText>> =
      combine(careCircle, uploadCircle.members) { circle, members ->
            if (circle == null || members == null) emptyMap()
            else {
              val viewerUid = authRepo.currentUser?.uid
              var unknownCount = 0
              circle.taggableIds().associateWith { id ->
                circle.displayNameOf(id, viewerUid, members)?.let { UiText.Dynamic(it) }
                    ?: unknownMemberLabel(++unknownCount)
              }
            }
          }
          .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

  /**
   * The circle's saved places that can be picked as where the media was made, keyed by place ID and
   * displayed by name. A place without coordinates is left out: only real places are saved.
   */
  val placeOptions: StateFlow<Map<String, String>> =
      careCircle
          .map { circle -> circle?.pickablePlaces().orEmpty().mapValues { it.value.name } }
          .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

  init {
    uploadCircle.load()
    viewModelScope.launch {
      locationField.state.collect { location -> updateCommon { it.copy(location = location) } }
    }
  }

  /**
   * Whether [uploadMedia] requires a non-blank [CommonMediaUIState.description]. Picture and audio
   * keep the default. A text story stores its body in its own state and leaves
   * [MediaItem.description] null, so its ViewModel returns false.
   */
  protected open val requiresCommonDescription: Boolean
    get() = true

  /**
   * Checks the part of the state that depends on the kind of media (e.g. a picture was selected).
   * Run by [uploadMedia] after the care circle is known and before the common fields are checked.
   *
   * @param state The screen state to upload.
   * @return The error to show if the content is missing, as a string resource, or null if it is
   *   there.
   */
  @StringRes protected abstract fun checkContent(state: S): Int?

  /**
   * The local file holding the media's bytes.
   *
   * @param state The screen state to upload.
   * @return The file to upload, or null for a media without a file (a text).
   */
  protected abstract fun fileOf(state: S): File?

  /**
   * Builds the media to upload, once [checkContent] and the common checks have passed.
   *
   * @param id The new media ID, from [MediaRepository.newMediaId].
   * @param state The screen state to upload.
   * @param authorId The uid of the signed-in user.
   * @param circle The care circle the media is added to.
   * @param date The date of the media.
   * @param shownIds The people shown, already restricted to those still in the circle.
   * @return The [MediaItem] subclass matching this kind of media.
   */
  protected abstract fun createItem(
      id: String,
      state: S,
      authorId: String,
      circle: CareCircle,
      date: MemoryDate,
      shownIds: List<String>,
  ): MediaItem

  /** Called once the repository has saved the media, before the screen is told it was uploaded. */
  protected open fun onUploaded() {
    // Nothing to do by default: only a screen that keeps files of its own (the picture's camera
    // captures) needs to know the upload took its file
  }

  /** The upload in progress, kept so [cancel] can stop it. */
  private var uploadJob: Job? = null

  /**
   * Care circle id and media id of the upload in progress, from the moment its id is known until it
   * is saved. If [cancel] comes in between, the media may already be in the outbox.
   */
  @Volatile private var savedMedia: Pair<String, String>? = null

  /**
   * The user cancels: stops the upload in progress, if any, and throws away what the screen holds
   * (see [discardContent]). Always possible, also during an upload.
   *
   * It takes the media back as far as it can, without guaranteeing it: the media may reach the
   * outbox just before the upload stops, and is then taken out of it. But it may still be sent if
   * it was already saved (the upload is over), if its send had already begun
   * ([MediaRepository.discardUnsent]), or if taking it out of the outbox fails (only logged).
   */
  fun cancel() {
    val job = uploadJob
    uploadJob = null
    updateCommon { it.copy(isUploading = false) }
    val leftover = discardContent()
    // cleanupScope, not viewModelScope: the screen is left right after cancel(), which ends
    // viewModelScope and would cut this cleanup short
    // Waiting for the upload to stop first: it must not add the media after it was taken out, nor
    // lose its file while still using it
    cleanupScope.launch {
      job?.cancelAndJoin()
      savedMedia?.let { (circleId, mediaId) ->
        mediaRepo.discardUnsent(circleId, mediaId).onFailure {
          Log.e(TAG, "Could not take the canceled media out of the outbox", it)
        }
      }
      savedMedia = null
      leftover?.let(::deleteOrWarn)
    }
  }

  /**
   * Deletes [file], and logs a warning if it is still there. A file left behind only wastes space
   * in the cache, and the recorder or the picker deletes its leftovers later.
   *
   * @param file The file to delete.
   */
  protected fun deleteOrWarn(file: File) {
    if (!file.delete() && file.exists()) {
      Log.w(TAG, "Couldn't delete ${file.name}; it stays in the cache until it is cleaned up")
    }
  }

  /**
   * Throws away what the screen holds for the media, for [cancel]: stops what uses it and clears it
   * from the UI state, without deleting its file yet.
   *
   * @return The file to delete once the upload has stopped, or null if there is none. Nothing by
   *   default.
   */
  protected open fun discardContent(): File? = null

  /** Uploads the media currently stored in the UI state. */
  fun uploadMedia() {
    val state = _uiState.value
    if (state.common.isUploading) return
    when (val check = checkUpload(state)) {
      is UploadCheck.Blocked -> setErrorMsg(check.errorMsgRes)
      is UploadCheck.Ready -> upload(state, check)
    }
  }

  /**
   * Checks that everything needed to upload is there, in the order the user should fix it.
   *
   * @param state The screen state to upload.
   * @return [UploadCheck.Ready] with what the upload needs, or the first missing thing.
   */
  private fun checkUpload(state: S): UploadCheck =
      uploadCheckOf(state, authRepo.currentUser?.uid, careCircle.value, requiresCommonDescription) {
        checkContent(it)
      }

  /**
   * Uploads the media once [checkUpload] found everything needed.
   *
   * @param state The screen state to upload.
   * @param ready What [checkUpload] found.
   */
  private fun upload(state: S, ready: UploadCheck.Ready) {
    val circle = ready.circle
    // only people still in the circle can be tagged
    val taggableIds = circle.taggableIds()
    val shownIds = state.common.shownIds.filter { it in taggableIds }

    // Saved without the spaces and blank lines around it
    val saved = state.withCommon(state.common.copy(description = state.common.description.trim()))

    updateCommon { it.copy(isUploading = true) }
    uploadJob = viewModelScope.launch {
      try {
        val id = mediaRepo.newMediaId(circle.id)
        savedMedia = circle.id to id
        val item = createItem(id, saved, ready.authorId, circle, ready.date, shownIds)
        // a failure is handled below, with the others
        mediaRepo.addMedia(circle, item, fileOf(state)).getOrThrow()
        // addMedia can't always be stopped halfway: if the user canceled meanwhile, the media is in
        // the outbox all the same. Stopping here keeps savedMedia, so cancel takes it out.
        ensureActive()
        // Saved for good: cancel no longer has anything to take back
        savedMedia = null
        onUploaded()
        updateCommon { it.copy(isUploading = false) }
        _events.send(MediaEvent.Uploaded)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Uploading the media failed", e)
        savedMedia = null
        updateCommon { it.copy(isUploading = false) }
        setErrorMsg(MediaViewModelErrorMessage.UNKNOWN_ERROR.messageRes)
      }
    }
  }

  /**
   * Updates the fields all upload screens share, keeping those specific to the media.
   *
   * @param transform Gives the new common fields from the current ones.
   */
  protected fun updateCommon(transform: (CommonMediaUIState) -> CommonMediaUIState) {
    _uiState.update { it.withCommon(transform(it.common)) }
  }

  /** Clears the current error message from the UI state. */
  fun clearErrorMsg() {
    updateCommon { it.copy(errorMsgRes = null) }
  }

  /**
   * Sets the error message shown by the upload screen.
   *
   * @param errorMsgRes The error to display, as a string resource.
   */
  internal fun setErrorMsg(@StringRes errorMsgRes: Int) {
    updateCommon { it.copy(errorMsgRes = errorMsgRes) }
  }

  /**
   * Updates the media description in the UI state, cut at [InputValidation.DESCRIPTION_MAX_LENGTH]
   * and without control characters other than line breaks.
   *
   * @param description The new media description.
   */
  fun setDescription(description: String) {
    updateCommon { it.copy(description = InputValidation.DESCRIPTION.clean(description)) }
  }

  /**
   * Updates the media date in the UI state.
   *
   * @param date The date associated with the media.
   */
  fun setDate(date: MemoryDate?) {
    updateCommon { it.copy(date = date) }
  }

  /**
   * Updates the place search typed by the user; it is looked up once they stop typing. Any place
   * picked before is dropped: the text no longer names it.
   *
   * @param query The text typed in the place field, cut at
   *   [InputValidation.PLACE_QUERY_MAX_LENGTH].
   */
  fun setPlaceQuery(query: String) {
    locationField.setQuery(query)
  }

  /**
   * Searches the place text again after its search failed, e.g. once the network is back: the text
   * didn't change, so [setPlaceQuery] doesn't search it again.
   */
  fun retryPlaceSearch() {
    locationField.retry()
  }

  /**
   * Picks one of the suggested real places as where the media was made. The media stores the
   * address as the place name, so [FoundPlace.withAddressAsName] is applied here.
   *
   * @param place One of [MediaLocationUIState.suggestions].
   */
  fun selectPlace(place: FoundPlace) {
    locationField.select(place.withAddressAsName())
  }

  /**
   * Picks one of the circle's saved places as where the media was made, or drops it if it was
   * already picked.
   *
   * @param placeId One of the keys of [placeOptions].
   */
  fun selectPlace(placeId: String) {
    val place = careCircle.value?.pickablePlaces()?.get(placeId) ?: return
    locationField.toggleSaved(placeId, place.location.copy(placeName = place.name))
  }

  /**
   * Shows a person who was just added to the care circle and tags them in the media, since they
   * were added while uploading it. Call it once the repository has saved [person] with its id. This
   * only updates the screen: the repository's addPerson is what writes them to Firestore.
   *
   * If the circle is still loading, [person] is kept and added to it once it arrives.
   *
   * @param person The saved person, with the id the repository generated.
   * @return A [PersonNotTaggedException], with the message the dialog can show, if [person] has no
   *   id or the circle could not be loaded.
   */
  fun onPersonAdded(person: Person): Result<Unit> {
    if (person.id.isBlank()) {
      return Result.failure(PersonNotTaggedException(MediaViewModelErrorMessage.PERSON_WITHOUT_ID))
    }
    if (!uploadCircle.tag(person)) {
      return Result.failure(PersonNotTaggedException(MediaViewModelErrorMessage.CANNOT_TAG_PERSON))
    }
    updateCommon { it.copy(shownIds = it.shownIds + person.id) }
    return Result.success(Unit)
  }

  /**
   * Adds a person to the tagged people, or removes them if already tagged.
   *
   * @param id The ID of the person to select or deselect.
   */
  fun toggleShownId(id: String) {
    updateCommon { state ->
      val updated = if (id in state.shownIds) state.shownIds - id else state.shownIds + id
      state.copy(shownIds = updated)
    }
  }

  fun onAddPerson() {
    updateCommon { it.copy(isAddPersonOpen = true) }
  }

  fun dismissAddPerson() {
    if (_uiState.value.common.isAddingPerson) return
    clearPersonPhotoDraft()
    updateCommon {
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
    updateCommon { it.copy(personFirstName = InputValidation.NAME.clean(firstName)) }
  }

  /** Updates the surname typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonLastName(lastName: String) {
    updateCommon { it.copy(personLastName = InputValidation.NAME.clean(lastName)) }
  }

  /** Updates the nickname typed in the add-person dialog, cut at the names' maximum length. */
  fun setPersonNickname(nickname: String) {
    updateCommon { it.copy(personNickname = InputValidation.NAME.clean(nickname)) }
  }

  /**
   * Marks the add-person photo busy so the gallery can open.
   *
   * @return false, changing nothing, when a picture is already being chosen, a person is being
   *   saved, or the dialog is closed. The dialog opens the picker only when this returns true.
   */
  fun onOpenPersonGallery(): Boolean = tryStartPersonPhotoBusy()

  /** The gallery picker could not be opened. Clears [CommonMediaUIState.isPersonPhotoBusy]. */
  fun onPersonGalleryUnavailable() {
    Log.e(TAG, "Couldn't open the gallery for the add-person photo")
    updateCommon { it.copy(isPersonPhotoBusy = false) }
  }

  /**
   * The gallery picker came back for the add-person draft.
   *
   * [uri] null means the user dismissed it: only [CommonMediaUIState.isPersonPhotoBusy] is cleared.
   * A URI is kept locally as the draft until [addPerson] uploads it with setPhoto.
   */
  fun onPersonGalleryResult(uri: String?) {
    if (uri == null) {
      updateCommon { it.copy(isPersonPhotoBusy = false) }
      return
    }
    if (!acceptPersonPhotoResult()) return
    viewModelScope.launch {
      try {
        val file = personPictureReader.read(uri).file
        if (!_uiState.value.common.isAddPersonOpen) {
          deletePersonPhotoFile(file)
          return@launch
        }
        rememberPersonPhotoDraft(file = file, captureUri = null)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        showPersonPhotoError(e)
      } finally {
        updateCommon { it.copy(isPersonPhotoBusy = false) }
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
        if (!_uiState.value.common.isAddPersonOpen) {
          cleanupScope.launch { discardPersonCapture(uri) }
          return@launch
        }
        personPhotoInFlightCapture = uri
        personCaptureRequestsChannel.send(uri)
      } catch (e: CancellationException) {
        updateCommon { it.copy(isPersonPhotoBusy = false) }
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Preparing a file for the add-person camera failed", e)
        updateCommon {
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
        if (!_uiState.value.common.isAddPersonOpen) {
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
        updateCommon { it.copy(isPersonPhotoBusy = false) }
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
        updateCommon { it.copy(isPersonPhotoBusy = false) }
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
    updateCommon { it.copy(personPhotoErrorMsgRes = R.string.createProfileErrorCamera) }
    onPersonCaptureCancelled(uri)
  }

  /** Clears [CommonMediaUIState.personPhotoErrorMsgRes] once the toast was shown. */
  fun clearPersonPhotoErrorMsg() {
    updateCommon { it.copy(personPhotoErrorMsgRes = null) }
  }

  /**
   * Saves a person in the care circle and makes them available for media tagging. Offline, a person
   * without a photo is saved and sent once back online; one with a photo isn't saved, and the
   * dialog keeps the photo.
   */
  fun addPerson() {
    val loaded =
        careCircle.value
            ?: run {
              setErrorMsg(MediaViewModelErrorMessage.STILL_LOADING.messageRes)
              return
            }
    val state = _uiState.value.common
    if (state.isAddingPerson || state.isPersonPhotoBusy) return
    if (state.personFirstName.isBlank()) {
      setErrorMsg(MediaViewModelErrorMessage.FIRST_NAME_REQUIRED.messageRes)
      return
    }
    if (!state.arePersonNamesValid) {
      updateCommon { it.copy(isAddPersonSubmitted = true) }
      setErrorMsg(MediaViewModelErrorMessage.INVALID_PERSON_NAME.messageRes)
      return
    }
    // The photo upload waits for the server and can't be queued. Offline it would fail after a
    // minute, once the person is saved, and its draft would be lost. Keep the dialog as it is.
    if (personPhotoDraftFile != null && !connectivity.isOnline.value) {
      setErrorMsg(MediaViewModelErrorMessage.PERSON_PHOTO_OFFLINE.messageRes)
      return
    }
    updateCommon { it.copy(isAddingPerson = true) }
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
              uploadCircle.addSaved(person)
              val photoErrorMsgRes = uploadPersonPhotoDraft(loaded, person.id)
              clearPersonPhotoDraft()
              updateCommon {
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
                    shownIds = it.shownIds + person.id,
                )
              }
            }
            .onFailure {
              Log.e(TAG, "Adding the person failed", it)
              setErrorMsg(MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes)
            }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Adding the person failed", e)
        setErrorMsg(MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes)
      } finally {
        updateCommon { it.copy(isAddingPerson = false) }
      }
    }
  }

  /**
   * Marks the add-person photo busy and clears the last photo error.
   *
   * @return false, changing nothing, when a picture is already being chosen, a person is being
   *   saved, or the dialog is closed.
   */
  private fun tryStartPersonPhotoBusy(): Boolean {
    val common = _uiState.value.common
    if (common.isPersonPhotoBusy || common.isAddingPerson || !common.isAddPersonOpen) return false
    updateCommon { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
    return true
  }

  /**
   * Accepts a gallery or camera result for the add-person draft. Marks busy when it was not
   * already, and ignores the result when the dialog is closed or a person is being saved.
   */
  private fun acceptPersonPhotoResult(): Boolean {
    val common = _uiState.value.common
    if (common.isAddingPerson || !common.isAddPersonOpen) {
      updateCommon { it.copy(isPersonPhotoBusy = false) }
      return false
    }
    if (!common.isPersonPhotoBusy) {
      updateCommon { it.copy(isPersonPhotoBusy = true, personPhotoErrorMsgRes = null) }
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
    updateCommon { it.copy(personPhotoPreviewPath = file.path, personPhotoErrorMsgRes = null) }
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
    updateCommon { it.copy(personPhotoErrorMsgRes = error.personPhotoErrorMessage()) }
  }

  /** Deletes the optional add-person draft when the screen leaves. */
  override fun onCleared() {
    clearPersonPhotoDraft()
  }

  private companion object {
    const val TAG = "MediaViewModel"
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
