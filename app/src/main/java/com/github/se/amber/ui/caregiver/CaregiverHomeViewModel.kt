// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.caregiver

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state displayed by the caregiver home screen.
 *
 * @param caregiver Caregiver's profile, owner of this Amber account
 * @param careCircle actual careCircle.
 * @param patient Patient of the actual careCircle - whose information is displayed on the screen.
 * @param errorMsgRes Error to display, as a string resource, or null when there is no error.
 */
data class CaregiverHomeUIState(
    val caregiver: UserProfile =
        UserProfile(
            uid = "",
            role = Role.CAREGIVER,
            person = Person(),
            circleIds = emptyList(),
        ),
    val careCircle: CareCircle = CareCircle(),
    val patient: UserProfile =
        UserProfile(
            uid = "",
            role = Role.PATIENT,
            person = Person(),
            circleIds = emptyList(),
        ),
    @param:StringRes val errorMsgRes: Int? = null,
)

/**
 * ViewModel responsible for providing data to the caregiver home screen.
 *
 * @property profileRepository The repository used to fetch the profile of the current user.
 */
class CaregiverHomeViewModel(
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val circleRepository: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
    private val activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    photoRepository: PersonPhotoRepository? = null,
) : ViewModel() {
  private val personPhotoRepository by lazy {
    photoRepository ?: PersonPhotoRepositoryProvider.default.repository
  }

  private val _uiState = MutableStateFlow(CaregiverHomeUIState())
  val uiState: StateFlow<CaregiverHomeUIState> = _uiState.asStateFlow()

  init {
    load()
  }

  /** Clears the error message from the UI state. */
  fun clearErrorMsg() {
    _uiState.value = _uiState.value.copy(errorMsgRes = null)
  }

  /**
   * Sets an error message in the UI state.
   *
   * @param errorMsgRes Error to display in the UI, as a string resource.
   */
  internal fun setErrorMsg(@StringRes errorMsgRes: Int) {
    _uiState.value = _uiState.value.copy(errorMsgRes = errorMsgRes)
  }

  /**
   * Sequentially loads the caregiver profile, its active care circle, and then the patient profile
   * linked to that circle. Each step updates the UI state; on failure an error message is set and
   * the chain stops.
   */
  private fun load() {
    viewModelScope.launch {
      // 1. Caregiver profile
      val caregiver =
          profileRepository
              .getCurrentProfile()
              .fold(
                  onSuccess = { profile ->
                    if (profile == null) setErrorMsg(R.string.caregiverHomeErrorNoProfile)
                    profile
                  },
                  onFailure = { e ->
                    Log.e(TAG, "Error fetching caregiver profile", e)
                    setErrorMsg(R.string.caregiverHomeErrorLoadProfile)
                    null
                  },
              ) ?: return@launch
      _uiState.update { it.copy(caregiver = caregiver) }

      // 2. Active care circle id of the caregiver
      activeCircleRepository.activeCircleId(caregiver.uid, caregiver.circleIds).collectLatest {
          circleId ->
        // Clear the previously displayed circle and patient when collectLatest() receives a new
        // circleId.
        // Caregiver profile is unchanged. This is because collectLatest() cancels the old work, but
        // it does not clear the old UI state: switching circle would leave the previous circle
        // visible while the new one loads.
        _uiState.value = CaregiverHomeUIState(caregiver = caregiver)
        if (circleId == null) {
          setErrorMsg(R.string.caregiverHomeErrorNoCircle)
          return@collectLatest
        }

        // 3. Care circle
        val circle =
            circleRepository
                .getCircle(circleId)
                .fold(
                    onSuccess = { it },
                    onFailure = { e ->
                      Log.e(TAG, "Error fetching care circle", e)
                      setErrorMsg(R.string.caregiverHomeErrorLoadCircle)
                      null
                    },
                ) ?: return@collectLatest
        _uiState.update { it.copy(careCircle = circle) }
        // A photo picked before this circle had a bucket. Failure is logged; the screen stays open.
        launch { uploadPendingPhoto(circle) }

        // 4. Patient id (empty until the patient has redeemed their code)
        if (circle.patientId.isBlank()) {
          setErrorMsg(R.string.caregiverHomeErrorNoPatient)
          return@collectLatest
        }

        // 5. Patient profile
        profileRepository
            .getProfile(circle.patientId)
            .fold(
                onSuccess = { patient ->
                  if (patient != null) {
                    _uiState.update { it.copy(patient = patient) }
                  } else {
                    setErrorMsg(R.string.caregiverHomeErrorNoPatientProfile)
                  }
                },
                onFailure = { e ->
                  Log.e(TAG, "Error fetching patient profile", e)
                  setErrorMsg(R.string.caregiverHomeErrorLoadPatientProfile)
                },
            )
      }
    }
  }

  /**
   * Stores the signed-in user's pending photo. Does nothing when there is no pending file, [circle]
   * has no bucket, or that user is already in [CareCircle.personPhotos].
   */
  private suspend fun uploadPendingPhoto(circle: CareCircle) {
    try {
      personPhotoRepository.uploadPendingPhoto(circle).onFailure { error ->
        Log.e(TAG, "Couldn't upload the pending photo", error)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Couldn't upload the pending photo", e)
    }
  }

  private companion object {
    const val TAG = "CaregiverHomeViewModel"
  }
}
