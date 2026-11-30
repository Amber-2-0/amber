// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import com.github.se.amber.model.user.Person
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** UI state of the Board of people screen. */
sealed interface BoardOfPeopleUIState {

  /** The care circle of the user is being loaded. */
  data object Loading : BoardOfPeopleUIState

  /**
   * The care circle could not be loaded: [errorMsgRes] replaces the screen, with a Retry button.
   *
   * @property errorMsgRes The string resource of the error message, resolved by the screen in the
   *   app language.
   */
  data class BlockingError(@param:StringRes val errorMsgRes: Int) : BoardOfPeopleUIState

  /** The user does not belong to any care circle. */
  data object Empty : BoardOfPeopleUIState

  /**
   * The care circle of the user.
   *
   * @property careCircleName The name of the care circle, shown as is.
   * @property patient The patient of the care circle, or null if the patient has not joined yet.
   * @property caregivers The caregivers of the care circle (the members except the patient).
   * @property others The people of the care circle who do not have an account.
   */
  data class Content(
      val careCircleName: String = "",
      val patient: Person? = null,
      val caregivers: List<Person> = emptyList(),
      val others: List<Person> = emptyList(),
  ) : BoardOfPeopleUIState
}

/** ViewModel of the Board of people screen. */
class BoardOfPeopleViewModel : ViewModel() {
  private val _uiState = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
  val uiState: StateFlow<BoardOfPeopleUIState> = _uiState.asStateFlow()

  /** Loads the care circle of the user. Implemented in the ViewModel PR. */
  fun load() {}
}
