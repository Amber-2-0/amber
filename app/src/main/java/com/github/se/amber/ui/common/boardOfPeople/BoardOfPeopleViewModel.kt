// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common.boardOfPeople

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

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

  /**
   * The user has no active care circle, so there is nobody to show.
   *
   * @property isPatient Whether the current user is a patient or a caregiver. It only changes the
   *   look of the screen (title, bottom bar), as for [Content].
   */
  data class Empty(val isPatient: Boolean = true) : BoardOfPeopleUIState

  /**
   * The care circle of the user.
   *
   * @property careCircleName The name of the care circle, shown as is.
   * @property patient The patient of the care circle, or null if there is no patient to show: the
   *   patient has not joined yet, or their profile could not be found.
   * @property caregivers The caregivers of the care circle (the members except the patient).
   * @property others The people of the care circle who do not have an account.
   * @property isPatient Whether the current user is a patient or a caregiver
   */
  data class Content(
      val careCircleName: String = "",
      val patient: Person? = null,
      val caregivers: List<Person> = emptyList(),
      val others: List<Person> = emptyList(),
      val isPatient: Boolean = true,
  ) : BoardOfPeopleUIState
}

/**
 * ViewModel of the Board of people screen.
 *
 * @property profileRepository The repository used to fetch the profiles of the users.
 * @property circleRepository The repository used to fetch the care circle.
 * @property activeCircleRepository The repository telling which care circle is currently active.
 */
class BoardOfPeopleViewModel(
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val circleRepository: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
    private val activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
) : ViewModel() {
  private val _uiState = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
  val uiState: StateFlow<BoardOfPeopleUIState> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  init {
    load()
  }

  /** Shows [errorMsgRes] instead of the screen content. */
  private fun setBlockingError(@StringRes errorMsgRes: Int) {
    _uiState.value = BoardOfPeopleUIState.BlockingError(errorMsgRes)
  }

  /**
   * Loads the current user profile, the id of its active care circle, the circle itself, one step
   * after the other. Finally loads the profiles of the patient and of the caregivers in parallel.
   * The people without an account are read directly from the circle. Also used by the Retry button:
   * any load already in progress is cancelled. On failure a blocking error is set and the chain
   * stops.
   */
  fun load() {
    loadJob?.cancel()
    _uiState.value = BoardOfPeopleUIState.Loading
    loadJob = viewModelScope.launch {

      // 1. Profile of the current user
      val user =
          profileRepository
              .getCurrentProfile()
              .fold(
                  onSuccess = { profile ->
                    if (profile == null) setBlockingError(R.string.boardOfPeopleErrorNoProfile)
                    profile
                  },
                  onFailure = { e ->
                    Log.e(TAG, LOG_ERROR_FETCH_PROFILE, e)
                    setBlockingError(R.string.boardOfPeopleErrorLoadProfile)
                    null
                  },
              ) ?: return@launch

      // 2. Active care circle id of the user
      activeCircleRepository.activeCircleId(user.uid, user.circleIds).collectLatest { circleId ->
        // Switching circle must not leave the previous one visible while the new one loads.
        _uiState.value = BoardOfPeopleUIState.Loading
        if (circleId == null) {
          _uiState.value = BoardOfPeopleUIState.Empty(isPatient = user.role == Role.PATIENT)
          return@collectLatest
        }

        // 3. Care circle
        val circle =
            circleRepository
                .getCircle(circleId)
                .fold(
                    onSuccess = { it },
                    onFailure = { e ->
                      Log.e(TAG, LOG_ERROR_FETCH_CIRCLE, e)
                      setBlockingError(R.string.boardOfPeopleErrorLoadCircle)
                      null
                    },
                ) ?: return@collectLatest

        // 4. Profiles of the patient (if they joined) and of the caregivers, fetched in
        // parallel. The current user's profile is already loaded, so it is not fetched again.
        val caregiverIds = circle.memberIds.filter { it != circle.patientId }
        val hasPatient = circle.patientId.isNotBlank()

        val (patientResult, caregiverResults) =
            coroutineScope {
              val patientDeferred =
                  if (hasPatient) async { fetchProfile(user, circle.patientId) } else null
              val caregiversDeferred = caregiverIds.map { async { fetchProfile(user, it) } }
              patientDeferred?.await() to caregiversDeferred.awaitAll()
            }

        val failure = (listOfNotNull(patientResult) + caregiverResults).firstOrNull { it.isFailure }
        if (failure != null) {
          Log.e(TAG, LOG_ERROR_FETCH_MEMBERS, failure.exceptionOrNull())
          setBlockingError(R.string.boardOfPeopleErrorLoadMembers)
          return@collectLatest
        }

        // 5. Patient: null if there is no patient to show (not joined yet, or no profile found)
        val patient: Person? = patientResult?.getOrNull()?.person

        // 6. Caregivers: every member except the patient
        val caregivers: List<Person> = caregiverResults.mapNotNull { it.getOrNull()?.person }

        // 7. Others: the people of the circle who do not have an account
        val others: List<Person> = circle.people.values.toList()

        // 8. Role of the current user, read from the profile loaded in step 1
        val isPatient = user.role == Role.PATIENT

        _uiState.value =
            BoardOfPeopleUIState.Content(
                careCircleName = circle.name,
                patient = patient,
                caregivers = caregivers,
                others = others,
                isPatient = isPatient,
            )
      }
    }
  }

  /** Fetches the profile of [uid], reusing [currentUser] when it is the same person. */
  private suspend fun fetchProfile(currentUser: UserProfile, uid: String): Result<UserProfile?> =
      if (uid == currentUser.uid) Result.success(currentUser) else profileRepository.getProfile(uid)

  private companion object {
    const val TAG = "BoardOfPeopleViewModel"
    const val LOG_ERROR_FETCH_PROFILE = "Error fetching current profile"
    const val LOG_ERROR_FETCH_CIRCLE = "Error fetching care circle"
    const val LOG_ERROR_FETCH_MEMBERS = "Error fetching members profiles"
  }
}
