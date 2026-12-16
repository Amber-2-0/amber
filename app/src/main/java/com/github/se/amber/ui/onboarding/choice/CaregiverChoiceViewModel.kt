// Written by Alaabrine with the aid of an AI coding agent
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.choice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state for the caregiver join-or-create care circle step.
 *
 * @param displayName first name shown in the welcome header.
 * @param isLoading true until the name is loaded or failed to load; the welcome header waits for
 *   it.
 */
data class CaregiverChoiceUiState(
    val displayName: String = "",
    val isLoading: Boolean = true,
)

/**
 * ViewModel for [CaregiverChoiceScreen]: loads the caregiver's first name from [ProfileRepository]
 * for the welcome header. Create / join navigation is handled by the screen callbacks, not this
 * ViewModel.
 */
class CaregiverChoiceViewModel(
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(CaregiverChoiceUiState())
  val uiState: StateFlow<CaregiverChoiceUiState> = _uiState.asStateFlow()

  init {
    loadDisplayName()
  }

  private fun loadDisplayName() {
    viewModelScope.launch {
      val firstName = profileRepository.getCurrentProfile().getOrNull()?.person?.firstName.orEmpty()
      _uiState.update { it.copy(displayName = firstName, isLoading = false) }
    }
  }
}
