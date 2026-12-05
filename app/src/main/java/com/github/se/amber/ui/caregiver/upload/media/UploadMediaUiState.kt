// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.theme.isPlaceQueryLongEnough
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText

/** One-shot events sent by a [MediaViewModel] to its screen. */
sealed interface MediaEvent {
  /** The media was saved: the screen can navigate away. */
  data object Uploaded : MediaEvent
}

/**
 * Error messages shared by every upload ViewModel (text, picture, audio). A message that only makes
 * sense for one kind of media (e.g. "select a picture") belongs to that ViewModel, not here.
 *
 * @property messageRes the message shown to the user, as a string resource.
 */
enum class MediaViewModelErrorMessage(@param:StringRes val messageRes: Int) {
  UNVERIFIED(R.string.uploadMediaErrorUnverified),
  COULD_NOT_LOAD_PROFILE_ID(R.string.uploadMediaErrorLoadProfile),
  COULD_NOT_LOAD_CARE_CIRCLE(R.string.uploadMediaErrorLoadCircle),
  STILL_LOADING(R.string.uploadMediaErrorStillLoading),
  NOT_SET_CARE_CIRCLE(R.string.uploadMediaErrorNoCircle),
  UNKNOW_ERROR(R.string.uploadMediaErrorUploadFailed),
  DESCRIPTION_EMPTY(R.string.uploadMediaErrorDescriptionEmpty),
  SELECT_DATE(R.string.uploadMediaErrorSelectDate),
  PICK_A_PLACE(R.string.uploadMediaErrorPickPlace),
  FIRST_NAME_REQUIRED(R.string.uploadMediaErrorFirstNameRequired),
  INVALID_PERSON_NAME(R.string.uploadMediaErrorInvalidPersonName),
  COULD_NOT_ADD_PERSON(R.string.uploadMediaErrorAddPerson),
  PERSON_WITHOUT_ID(R.string.uploadMediaErrorPersonWithoutId),
  CANNOT_TAG_PERSON(R.string.uploadMediaErrorCannotTagPerson),
}

/**
 * Why [MediaViewModel.onPersonAdded] refused a person.
 *
 * @property error the message to show, e.g. in the add-person dialog.
 */
class PersonNotTaggedException(val error: MediaViewModelErrorMessage) : Exception(error.name)

/**
 * Label of the [number]-th member (from 1) whose profile could not be read, so that several of them
 * can be told apart: "Unknown member 3" in English, "Membre inconnu 3" in French.
 */
fun unknownMemberLabel(number: Int): UiText =
    UiText.Resource(R.string.unknownMember, listOf(number))

/**
 * Represents where the media was made: the place the user searches for, and the place picked.
 *
 * @param query What the user typed to search for where the media was made.
 * @param suggestions Real places matching [query], to pick from.
 * @param isSearching Whether a search for [query] is waiting or running, so the screen can tell
 *   "searching" from "no places found".
 * @param searchFailed Whether the last search for [query] failed, so the screen can tell "the
 *   search failed" from "no places found" and offer to retry.
 * @param pickedPlace The real place picked from [suggestions] or the circle's saved places; null if
 *   none was picked.
 * @param selectedPlaceId The id of the saved place picked as [pickedPlace]; null if it wasn't one
 *   of the circle's saved places.
 */
data class MediaLocationUIState(
    val query: String = "",
    val suggestions: List<GeoLocation> = emptyList(),
    val isSearching: Boolean = false,
    val searchFailed: Boolean = false,
    val pickedPlace: GeoLocation? = null,
    val selectedPlaceId: String? = null,
) {
  /** A typed place must be picked from the suggestions: only real places are saved. */
  val hasValidPlace: Boolean
    get() = query.isBlank() || pickedPlace != null

  /** Whether [query] is long enough to be searched; shorter ones match too many places. */
  val isLongEnoughToSearch: Boolean
    get() = isPlaceQueryLongEnough(query)
}

/**
 * What every upload screen state (text, picture, audio) holds. A screen state keeps it in one
 * property, `common`, next to its own fields (e.g. the picture file).
 *
 * @param description The description entered for the media.
 * @param date The date associated with the media, if one was selected.
 * @param location Where the media was made: the place search and the picked place.
 * @param shownIds The IDs of the people tagged in the media.
 * @param isUploading Whether an upload is currently in progress.
 * @param errorMsgRes The error to display, as a string resource, if any.
 * @param isAddPersonOpen Whether the add-person dialog is open.
 * @param isAddingPerson Whether the person typed in the add-person dialog is being saved.
 * @param personFirstName The first name typed in the add-person dialog.
 * @param personLastName The last name typed in the add-person dialog.
 * @param personNickname The nickname typed in the add-person dialog.
 * @param isAddPersonSubmitted Whether the user tapped Add in the add-person dialog, after which an
 *   unfinished name like "Anne-" shows its error too.
 */
data class CommonMediaUIState(
    val description: String = "",
    val date: MemoryDate? = null,
    val location: MediaLocationUIState = MediaLocationUIState(),
    val shownIds: Set<String> = emptySet(),
    val isUploading: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
    val isAddPersonOpen: Boolean = false,
    val isAddingPerson: Boolean = false,
    val personFirstName: String = "",
    val personLastName: String = "",
    val personNickname: String = "",
    val isAddPersonSubmitted: Boolean = false,
) {
  /**
   * Whether the common fields allow an upload: a description, a date, a valid place, and no upload
   * already in progress. A screen state adds the check of its own content.
   */
  val canUpload: Boolean
    get() =
        InputValidation.DESCRIPTION.isValid(description) &&
            date != null &&
            location.hasValidPlace &&
            !isUploading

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
 * The state of an upload screen (text, picture, audio): the fields they share, in [common], and the
 * ones of the kind of media, in the implementing data class.
 *
 * A [MediaViewModel] knows its state only through this interface, so it can't call the `copy` of
 * the data class. The data class forwards [withCommon] to it:
 * ```
 * override fun withCommon(common: CommonMediaUIState) = copy(common = common)
 * ```
 *
 * @param S The implementing state type, returned by [withCommon].
 */
interface MediaUIState<S : MediaUIState<S>> {
  /** The fields shared by every upload screen. */
  val common: CommonMediaUIState

  /** Whether everything needed to upload is there: the media's content and the common fields. */
  val canUpload: Boolean

  /**
   * Copies this state with [common] replaced, keeping the fields specific to the media.
   *
   * @param common The new common fields.
   */
  fun withCommon(common: CommonMediaUIState): S
}
