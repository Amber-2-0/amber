// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.annotation.StringRes
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.validation.InputValidation

/** The checks [MediaViewModel.uploadMedia] runs before uploading. */
internal sealed interface UploadCheck {
  /** Everything needed to upload is there. */
  data class Ready(
      val authorId: String,
      val circle: CareCircle,
      val date: MemoryDate,
  ) : UploadCheck

  /** The upload can't start: [errorMsgRes] says why. */
  data class Blocked(@param:StringRes val errorMsgRes: Int) : UploadCheck
}

/**
 * Checks that everything an upload needs is there, in the order the user should fix it.
 *
 * @param state The screen state to upload.
 * @param authorId The uid of the signed-in user, or null if nobody is signed in.
 * @param circle The care circle the media goes to, or null while it loads.
 * @param requiresCommonDescription Whether the common description must not be blank.
 * @param checkContent Checks the part that depends on the kind of media; run only once the user and
 *   the circle are known.
 * @return [UploadCheck.Ready] with what the upload needs, or the first missing thing.
 */
internal fun <S : MediaUIState<S>> uploadCheckOf(
    state: S,
    authorId: String?,
    circle: CareCircle?,
    requiresCommonDescription: Boolean,
    checkContent: (S) -> Int?,
): UploadCheck {
  val date = state.common.date
  val contentError = if (authorId != null && circle != null) checkContent(state) else null
  return when {
    authorId == null -> UploadCheck.Blocked(MediaViewModelErrorMessage.UNVERIFIED.messageRes)
    circle == null -> UploadCheck.Blocked(MediaViewModelErrorMessage.STILL_LOADING.messageRes)
    contentError != null -> UploadCheck.Blocked(contentError)
    requiresCommonDescription && !InputValidation.DESCRIPTION.isValid(state.common.description) ->
        UploadCheck.Blocked(MediaViewModelErrorMessage.DESCRIPTION_EMPTY.messageRes)
    date == null -> UploadCheck.Blocked(MediaViewModelErrorMessage.SELECT_DATE.messageRes)
    !state.common.location.hasValidPlace ->
        UploadCheck.Blocked(MediaViewModelErrorMessage.PICK_A_PLACE.messageRes)
    else -> UploadCheck.Ready(authorId, circle, date)
  }
}
