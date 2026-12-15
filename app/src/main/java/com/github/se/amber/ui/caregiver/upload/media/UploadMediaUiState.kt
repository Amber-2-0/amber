// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.common.location.LocationUIState
import com.github.se.amber.ui.common.people.PeopleUIState
import com.github.se.amber.ui.utils.UiText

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
  UNKNOWN_ERROR(R.string.uploadMediaErrorUploadFailed),
  DESCRIPTION_EMPTY(R.string.uploadMediaErrorDescriptionEmpty),
  SELECT_DATE(R.string.uploadMediaErrorSelectDate),
  PICK_A_PLACE(R.string.locationErrorPickPlace),
  FIRST_NAME_REQUIRED(R.string.uploadMediaErrorFirstNameRequired),
  INVALID_PERSON_NAME(R.string.uploadMediaErrorInvalidPersonName),
  COULD_NOT_ADD_PERSON(R.string.uploadMediaErrorAddPerson),
  PERSON_WITHOUT_ID(R.string.uploadMediaErrorPersonWithoutId),
  CANNOT_TAG_PERSON(R.string.uploadMediaErrorCannotTagPerson),
  PERSON_PHOTO_OFFLINE(R.string.uploadMediaErrorPersonPhotoOffline),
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

/** The upload screens' name for [LocationUIState], so their code keeps importing it from here. */
typealias MediaLocationUIState = LocationUIState

/**
 * What every upload screen state (text, picture, audio) holds. A screen state keeps it in one
 * property, `common`, next to its own fields (e.g. the picture file).
 *
 * @param description The description entered for the media.
 * @param date The date associated with the media, if one was selected.
 * @param location Where the media was made: the place search and the picked place.
 * @param people Who is tagged, and the add-person dialog when it is open.
 * @param isUploading Whether an upload is currently in progress.
 * @param errorMsgRes The error to display, as a string resource, if any.
 */
data class CommonMediaUIState(
    val description: String = "",
    val date: MemoryDate? = null,
    val location: MediaLocationUIState = MediaLocationUIState(),
    val people: PeopleUIState = PeopleUIState(),
    val isUploading: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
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
