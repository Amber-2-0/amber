// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText

/**
 * State for the add-person dialog on upload screens.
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
