// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import androidx.lifecycle.ViewModel
import com.github.se.amber.model.user.Person
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** UI state of the Board of people screen. */
sealed interface BoardOfPeopleUIState {
  /** The user does not belong to any care circle. */
  data object Empty : BoardOfPeopleUIState

  /**
   * The care circle of the user.
   *
   * @property careCircleName The name of the care circle, shown as is.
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
  private val _uiState = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty)
  val uiState: StateFlow<BoardOfPeopleUIState> = _uiState.asStateFlow()
}
