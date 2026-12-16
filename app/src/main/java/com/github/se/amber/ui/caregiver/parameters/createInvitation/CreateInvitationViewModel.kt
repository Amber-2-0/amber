// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.createInvitation

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.invitation.InvitationCreationError
import com.github.se.amber.data.invitation.InvitationCreationRepository
import com.github.se.amber.data.invitation.InvitationCreationRepositoryProvider
import com.github.se.amber.data.invitation.InvitationLookupRepository
import com.github.se.amber.data.invitation.InvitationLookupRepositoryProvider
import com.github.se.amber.data.invitation.InvitationStatus
import com.github.se.amber.data.invitation.InvitationSummary
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.utils.networkErrorMessage
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "CreateInvitationViewModel"

/**
 * UI state of the create invitation screen.
 *
 * @property generatedCode the code created last, or null before the first one.
 * @property invitations the active circle's invitations that can still be shown. A code that has
 *   already been used is left out.
 * @property errorMsgRes the error to show, as a string resource, or null for none.
 * @property selectedCircleId the active circle new invitations are created for.
 * @property circleName the name of [selectedCircleId], shown as "Invitation for: …".
 * @property isCreating whether an invitation is being created.
 * @property isLoadingCircle whether the selected circle's name (and related info) is still loading;
 *   creation is disabled meanwhile.
 * @property isLoadingInvitations whether the selected circle's invitations are still loading for
 *   the first time; "no active code" waits for them. Not set again when they are refreshed after a
 *   creation, so the list stays on screen.
 * @property codeToCopy the invitation code to place on the clipboard, or null when none is pending.
 * @property copiedMessageRes the message to show after that code is copied, or null when none is
 *   pending.
 */
data class CreateInvitationUIState(
    val generatedCode: String? = null,
    val invitations: List<InvitationSummary> = emptyList(),
    @param:StringRes val errorMsgRes: Int? = null,
    val selectedCircleId: String? = null,
    val circleName: String? = null,
    val isCreating: Boolean = false,
    val isLoadingCircle: Boolean = false,
    val isLoadingInvitations: Boolean = false,
    val codeToCopy: String? = null,
    @param:StringRes val copiedMessageRes: Int? = null,
) {
  /** Whether the screen still waits for the circle or its first invitations. */
  val isLoading: Boolean
    get() = isLoadingCircle || isLoadingInvitations
}

/**
 * Loads the active care circle and creates invitation codes for it.
 *
 * A supplied [initialState] is used only by tests and skips automatic loading. Otherwise the screen
 * starts loading the circle.
 *
 * @param initialState Optional test state.
 * @param profileRepository the signed-in caregiver's profile.
 * @param creationRepository creates new invitation codes for a care circle.
 * @param lookupRepository loads invitations for the selected care circle.
 * @param activeCircleRepository the device's current active care circle.
 * @param circleRepository loads care-circle details such as the display name.
 * @param connectivityMonitor tells a failed creation while offline from one the server didn't
 *   answer.
 */
class CreateInvitationViewModel(
    initialState: CreateInvitationUIState? = null,
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val creationRepository: InvitationCreationRepository =
        InvitationCreationRepositoryProvider.default.repository,
    private val lookupRepository: InvitationLookupRepository =
        InvitationLookupRepositoryProvider.default.repository,
    private val activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    private val circleRepository: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
    private val connectivityMonitor: ConnectivityMonitor =
        ConnectivityMonitorProvider.default.monitor,
) : ViewModel() {
  private val _uiState =
      MutableStateFlow(initialState ?: CreateInvitationUIState(isLoadingCircle = true))
  val uiState: StateFlow<CreateInvitationUIState> = _uiState.asStateFlow()
  private var observeJob: Job? = null

  init {
    if (initialState == null) observeActiveCircle()
  }

  /** Asks the screen to copy [code] and show the copied message. */
  fun copyCode(code: String) {
    _uiState.update {
      it.copy(codeToCopy = code, copiedMessageRes = R.string.createInvitationCodeCopied)
    }
  }

  /** Clears a copy request after the screen has copied the code and shown the message. */
  fun clearCopiedCode() {
    _uiState.update { it.copy(codeToCopy = null, copiedMessageRes = null) }
  }

  fun createInvitation() {
    if (_uiState.value.isCreating || _uiState.value.isLoadingCircle) return
    _uiState.update { it.copy(isCreating = true) }
    viewModelScope.launch {
      try {
        createInvitationForActiveCircle()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (error: Exception) {
        Log.e(TAG, "Creating the invitation failed", error)
        _uiState.update { it.copy(errorMsgRes = R.string.createInvitationErrorCreate) }
      } finally {
        _uiState.update { it.copy(isCreating = false) }
      }
    }
  }

  /**
   * Ensures an active circle is selected, asks the repository for a new code, then refreshes the
   * list. Late responses for a circle that is no longer selected are ignored.
   */
  private suspend fun createInvitationForActiveCircle() {
    if (_uiState.value.selectedCircleId == null) {
      loadActiveCircle()
    }
    if (observeJob?.isActive != true) {
      observeActiveCircle()
    }
    val circleId = _uiState.value.selectedCircleId ?: return
    creationRepository
        .createInvitation(circleId)
        .onSuccess { code -> onInvitationCreated(circleId, code) }
        .onFailure { error -> _uiState.update { it.copy(errorMsgRes = messageFor(error)) } }
  }

  /**
   * Writes [code] into the UI when [circleId] is still selected, then reloads that circle's
   * invitations. Keeps the load-circle error when the name is still unknown.
   */
  private suspend fun onInvitationCreated(circleId: String, code: String) {
    _uiState.update { state ->
      if (state.selectedCircleId != circleId) {
        state
      } else {
        state.copy(
            generatedCode = code,
            errorMsgRes =
                if (state.circleName == null) R.string.createInvitationErrorLoadCircle else null,
        )
      }
    }
    fetchInvitations(
        circleId,
        errorMsgRes = R.string.createInvitationErrorRefreshAfterCreate,
    )
  }

  /**
   * Keeps [CreateInvitationUIState.selectedCircleId] and [CreateInvitationUIState.circleName] on
   * the circle chosen in Switch care circle. Each new id reloads that circle's invitations.
   */
  private fun observeActiveCircle() {
    if (observeJob?.isActive == true) return
    observeJob = viewModelScope.launch {
      val profile = readProfile() ?: return@launch
      // readProfile already returns null when every circle id is blank, so this list is not empty.
      val circleIds = profile.circleIds.filter { it.isNotBlank() }
      activeCircleRepository.activeCircleId(profile.uid, circleIds).collectLatest { circleId ->
        if (circleId == null) {
          _uiState.update {
            it.copy(
                selectedCircleId = null,
                circleName = null,
                generatedCode = null,
                invitations = emptyList(),
                codeToCopy = null,
                copiedMessageRes = null,
                isLoadingCircle = false,
                isLoadingInvitations = false,
                errorMsgRes = R.string.createInvitationErrorNoCircle,
            )
          }
        } else {
          selectCircle(circleId)
        }
      }
    }
  }

  private suspend fun loadActiveCircle() {
    val profile = readProfile() ?: return
    val circleIds = profile.circleIds.filter { it.isNotBlank() }
    val selected = activeCircleRepository.activeCircleId(profile.uid, circleIds).first()
    if (selected == null) {
      _uiState.update {
        it.copy(
            selectedCircleId = null,
            circleName = null,
            generatedCode = null,
            invitations = emptyList(),
            codeToCopy = null,
            copiedMessageRes = null,
            isLoadingCircle = false,
            isLoadingInvitations = false,
            errorMsgRes = R.string.createInvitationErrorNoCircle,
        )
      }
      return
    }
    // Called only from create: keep the full-screen spinner off while the code is being created
    val name = readCircleName(selected)
    _uiState.update {
      it.copy(
          selectedCircleId = selected,
          circleName = name,
          isLoadingCircle = false,
          errorMsgRes = if (name == null) R.string.createInvitationErrorLoadCircle else null,
      )
    }
  }

  /**
   * Shows [circleId] and its name, and loads its invitations.
   *
   * Selects [circleId] immediately so a create during name loading targets the new circle, then
   * loads the name and invitations. A repeat of the circle already on screen does nothing, so
   * creating an invitation does not wipe the code. Switching to another circle drops the previous
   * code: it belongs to the circle that was selected before.
   *
   * @param circleId the care circle to show and load invitations for.
   */
  private suspend fun selectCircle(circleId: String) {
    val current = _uiState.value
    if (current.selectedCircleId == circleId && current.circleName != null) return

    // Immediately select the new circle and disable creation while its info loads.
    _uiState.update { state ->
      if (state.selectedCircleId != circleId) {
        state.copy(
            selectedCircleId = circleId,
            circleName = null,
            generatedCode = null,
            invitations = emptyList(),
            codeToCopy = null,
            copiedMessageRes = null,
            errorMsgRes = null,
            isLoadingCircle = true,
            isLoadingInvitations = true,
        )
      } else {
        state.copy(isLoadingCircle = true, isLoadingInvitations = true)
      }
    }

    // Only then retrieve its name.
    val name = readCircleName(circleId)

    _uiState.update { state ->
      if (state.selectedCircleId == circleId) {
        state.copy(
            circleName = name,
            isLoadingCircle = false,
            errorMsgRes = if (name == null) R.string.createInvitationErrorLoadCircle else null,
        )
      } else {
        state
      }
    }

    fetchInvitations(circleId)
  }

  /**
   * Loads the display name of [circleId], or null when the circle cannot be read or its name is
   * blank.
   *
   * @param circleId the care circle whose name should be shown as "Invitation for: …".
   */
  private suspend fun readCircleName(circleId: String): String? =
      circleRepository
          .getCircle(circleId)
          .fold(
              onSuccess = { circle -> circle.name.takeIf { it.isNotBlank() } },
              onFailure = { error ->
                Log.e(TAG, "Failed to load the care circle", error)
                null
              },
          )

  private suspend fun fetchInvitations(
      circleId: String,
      @StringRes errorMsgRes: Int = R.string.createInvitationErrorLoadInvitations,
  ) {
    lookupRepository
        .getInvitations(circleId)
        .onSuccess { invitations ->
          _uiState.update { state ->
            if (state.selectedCircleId != circleId) {
              state
            } else {
              state.copy(
                  invitations = invitations.filter { it.status != InvitationStatus.USED },
                  errorMsgRes = if (state.circleName == null) state.errorMsgRes else null,
                  isLoadingInvitations = false,
              )
            }
          }
        }
        .onFailure { error ->
          Log.e(TAG, "Failed to load invitations", error)
          _uiState.update { state ->
            if (state.selectedCircleId != circleId) {
              state
            } else {
              state.copy(errorMsgRes = errorMsgRes, isLoadingInvitations = false)
            }
          }
        }
  }

  private suspend fun readProfile(): UserProfile? {
    val profile =
        profileRepository.getCurrentProfile().getOrElse { error ->
          Log.e(TAG, "Failed to load profile", error)
          stopLoading(R.string.createInvitationErrorLoadProfile)
          return null
        }
    if (profile == null) {
      stopLoading(R.string.createInvitationErrorProfileNotFound)
      return null
    }
    if (profile.circleIds.none { it.isNotBlank() }) {
      stopLoading(R.string.createInvitationErrorNoCircle)
      return null
    }
    return profile
  }

  /** Ends the loading with [errorMsgRes]: no circle will load. */
  private fun stopLoading(@StringRes errorMsgRes: Int) {
    _uiState.update { it.copy(errorMsgRes = errorMsgRes, isLoadingCircle = false) }
  }

  @StringRes
  private fun messageFor(error: Throwable): Int =
      when (error) {
        InvitationCreationError.NotAuthenticated -> R.string.createInvitationErrorNotAuthenticated
        InvitationCreationError.PermissionDenied -> R.string.createInvitationErrorPermissionDenied
        InvitationCreationError.Network -> connectivityMonitor.networkErrorMessage()
        InvitationCreationError.InvalidExpiry -> R.string.createInvitationErrorInvalidExpiry
        InvitationCreationError.CodesTaken -> R.string.createInvitationErrorCodesTaken
        else -> {
          Log.e(TAG, "Saving the invitation failed", error)
          R.string.createInvitationErrorSave
        }
      }
}
