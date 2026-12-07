// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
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
import com.github.se.amber.data.invitation.InvitationCreationRepository
import com.github.se.amber.data.invitation.InvitationCreationRepositoryProvider
import com.github.se.amber.data.invitation.InvitationCreationResult
import com.github.se.amber.data.invitation.InvitationLookupRepository
import com.github.se.amber.data.invitation.InvitationLookupRepositoryProvider
import com.github.se.amber.data.invitation.InvitationStatus
import com.github.se.amber.data.invitation.InvitationSummary
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.user.UserProfile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    val codeToCopy: String? = null,
    @param:StringRes val copiedMessageRes: Int? = null,
)

/**
 * Loads the active care circle and creates invitation codes for it.
 *
 * @param initialState a prepared state for previews. When it is set, this ViewModel does not read
 *   Firebase.
 */
class CreateInvitationViewModel(
    initialState: CreateInvitationUIState? = null,
    profileRepository: ProfileRepository? = null,
    creationRepository: InvitationCreationRepository? = null,
    lookupRepository: InvitationLookupRepository? = null,
    activeCircleRepository: ActiveCircleRepository? = null,
    circleRepository: CareCircleRepository? = null,
) : ViewModel() {
  private val profileRepositoryOverride = profileRepository
  private val creationRepositoryOverride = creationRepository
  private val lookupRepositoryOverride = lookupRepository
  private val activeCircleRepositoryOverride = activeCircleRepository
  private val circleRepositoryOverride = circleRepository

  private fun profileRepository(): ProfileRepository =
      profileRepositoryOverride ?: ProfileRepositoryProvider.default.repository

  private fun creationRepository(): InvitationCreationRepository =
      creationRepositoryOverride ?: InvitationCreationRepositoryProvider.default.repository

  private fun lookupRepository(): InvitationLookupRepository =
      lookupRepositoryOverride ?: InvitationLookupRepositoryProvider.default.repository

  private fun activeCircleRepository(): ActiveCircleRepository =
      activeCircleRepositoryOverride ?: ActiveCircleRepositoryProvider.default.repository

  private fun circleRepository(): CareCircleRepository =
      circleRepositoryOverride ?: CareCircleRepositoryProvider.default.repository

  private val isPreview = initialState != null
  private val _uiState = MutableStateFlow(initialState ?: CreateInvitationUIState())
  val uiState: StateFlow<CreateInvitationUIState> = _uiState.asStateFlow()
  private var observeJob: Job? = null

  init {
    if (!isPreview) observeActiveCircle()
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
    if (isPreview || _uiState.value.isCreating) return
    _uiState.update { it.copy(isCreating = true) }
    viewModelScope.launch {
      try {
        if (_uiState.value.selectedCircleId == null) {
          loadActiveCircle()
        }
        if (observeJob?.isActive != true) {
          observeActiveCircle()
        }
        val circleId = _uiState.value.selectedCircleId ?: return@launch
        when (val result = creationRepository().createInvitation(circleId)) {
          is InvitationCreationResult.Created -> {
            _uiState.update { it.copy(generatedCode = result.code, errorMsgRes = null) }
            fetchInvitations(
                circleId,
                errorMsgRes = R.string.createInvitationErrorRefreshAfterCreate,
            )
          }
          else -> _uiState.update { it.copy(errorMsgRes = messageFor(result)) }
        }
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
   * Keeps [CreateInvitationUIState.selectedCircleId] and [CreateInvitationUIState.circleName] on
   * the circle chosen in Switch care circle. Each new id reloads that circle's invitations.
   */
  private fun observeActiveCircle() {
    if (observeJob?.isActive == true) return
    observeJob = viewModelScope.launch {
      val profile = readProfile() ?: return@launch
      val circleIds = profile.circleIds.filter { it.isNotBlank() }
      if (circleIds.isEmpty()) {
        _uiState.update {
          it.copy(
              selectedCircleId = null,
              circleName = null,
              errorMsgRes = R.string.createInvitationErrorNoCircle,
          )
        }
        return@launch
      }
      activeCircleRepository().activeCircleId(profile.uid, circleIds).collect { circleId ->
        if (circleId == null) {
          _uiState.update {
            it.copy(
                selectedCircleId = null,
                circleName = null,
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
    val selected = activeCircleRepository().activeCircleId(profile.uid, circleIds).first()
    if (selected == null) {
      _uiState.update {
        it.copy(
            selectedCircleId = null,
            circleName = null,
            errorMsgRes = R.string.createInvitationErrorNoCircle,
        )
      }
      return
    }
    val name = readCircleName(selected)
    _uiState.update {
      it.copy(
          selectedCircleId = selected,
          circleName = name,
          errorMsgRes = if (name == null) R.string.createInvitationErrorLoadCircle else null,
      )
    }
  }

  /**
   * Shows [circleId] and its name, and loads its invitations.
   *
   * A repeat of the circle already on screen does nothing, so creating an invitation does not wipe
   * the code. Switching to another circle drops the previous code: it belongs to the circle that
   * was selected before.
   */
  private suspend fun selectCircle(circleId: String) {
    val current = _uiState.value
    if (current.selectedCircleId == circleId && current.circleName != null) return
    val switched = current.selectedCircleId != null && current.selectedCircleId != circleId
    val name = readCircleName(circleId)
    _uiState.update {
      it.copy(
          selectedCircleId = circleId,
          circleName = name,
          generatedCode = if (switched) null else it.generatedCode,
          invitations = if (switched) emptyList() else it.invitations,
          errorMsgRes = if (name == null) R.string.createInvitationErrorLoadCircle else null,
      )
    }
    fetchInvitations(circleId)
  }

  private suspend fun readCircleName(circleId: String): String? =
      circleRepository()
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
    lookupRepository()
        .getInvitations(circleId)
        .onSuccess { invitations ->
          _uiState.update { state ->
            state.copy(
                invitations = invitations.filter { it.status != InvitationStatus.USED },
                errorMsgRes = if (state.circleName == null) state.errorMsgRes else null,
            )
          }
        }
        .onFailure { error ->
          Log.e(TAG, "Failed to load invitations", error)
          _uiState.update { it.copy(errorMsgRes = errorMsgRes) }
        }
  }

  private suspend fun readProfile(): UserProfile? {
    val profile =
        profileRepository().getCurrentProfile().getOrElse { error ->
          Log.e(TAG, "Failed to load profile", error)
          _uiState.update { it.copy(errorMsgRes = R.string.createInvitationErrorLoadProfile) }
          return null
        }
    if (profile == null) {
      _uiState.update { it.copy(errorMsgRes = R.string.createInvitationErrorProfileNotFound) }
      return null
    }
    if (profile.circleIds.none { it.isNotBlank() }) {
      _uiState.update { it.copy(errorMsgRes = R.string.createInvitationErrorNoCircle) }
      return null
    }
    return profile
  }

  @StringRes
  private fun messageFor(result: InvitationCreationResult): Int =
      when (result) {
        is InvitationCreationResult.Created -> R.string.createInvitationCreated
        InvitationCreationResult.NotAuthenticated -> R.string.createInvitationErrorNotAuthenticated
        InvitationCreationResult.PermissionDenied -> R.string.createInvitationErrorPermissionDenied
        InvitationCreationResult.NetworkFailure -> R.string.createInvitationErrorNetwork
        InvitationCreationResult.InvalidExpiry -> R.string.createInvitationErrorInvalidExpiry
        InvitationCreationResult.CollisionRetryLimitExceeded ->
            R.string.createInvitationErrorCodesTaken
        is InvitationCreationResult.FirestoreFailure -> {
          Log.e(TAG, "Saving the invitation failed", result.source)
          R.string.createInvitationErrorSave
        }
      }
}
