// Written by Alaabrine, with assistance from Cursor.
// Extracted from MediaViewModel (LaMaier, MeiliV, Viktor Jurczenko, Yuhan YANG, Neha Chakraborty).

package com.github.se.amber.ui.common.people

import android.util.Log
import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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
 * A people picker: who is selected, and optionally the add-person dialog (names). Any ViewModel can
 * hold one and show its [state]. Appointments can use selection only and never open the dialog.
 *
 * @param circleRepo Saves a new person into the care circle.
 * @param scope Where add-person work runs, usually the holder's `viewModelScope`.
 * @param getCircle The care circle to add a person to; null while it is still loading.
 * @param onPersonSaved Called after [circleRepo] saved a person, so the holder can put them in its
 *   local circle copy (e.g. for tagging chips).
 * @param onError Shows a user-visible error, as a string resource (e.g. on the host screen).
 * @param initial The state the field starts with, e.g. restored selected IDs.
 * @param stillLoadingErrorRes Shown when [addPerson] runs before [getCircle] returns a circle.
 */
class PeopleField(
    private val circleRepo: CareCircleRepository,
    private val scope: CoroutineScope,
    private val getCircle: () -> CareCircle?,
    private val onPersonSaved: (Person) -> Unit,
    private val onError: (Int) -> Unit,
    initial: PeopleUIState = PeopleUIState(),
    @param:StringRes private val stillLoadingErrorRes: Int = R.string.uploadMediaErrorStillLoading,
) {
  private val _state = MutableStateFlow(initial)
  val state: StateFlow<PeopleUIState> = _state.asStateFlow()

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

  /** Closes the add-person dialog and clears its fields and in-memory photo state. */
  fun dismissAddPerson() {
    if (_state.value.isAddingPerson) return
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
   * Closes the dialog in state only, without clearing draft fields. Used by tests that simulate a
   * closed UI while work is still in flight.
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

  /** Saves a person in the care circle and selects them. */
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
                    personPhotoErrorMsgRes = null,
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

  /** Clears in-memory photo-related state when the holder leaves. */
  fun onCleared() {
    _state.update {
      it.copy(
          isPersonPhotoBusy = false,
          personPhotoPreviewPath = null,
          personPhotoErrorMsgRes = null,
      )
    }
  }

  private companion object {
    const val TAG = "PeopleField"
  }
}
