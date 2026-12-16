// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Grok (xAI) via Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication.accountDeletion

import android.content.Context
import androidx.annotation.StringRes
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.account.AccountDeletionError
import com.github.se.amber.data.account.AccountDeletionRepository
import com.github.se.amber.data.account.AccountDeletionRepositoryProvider
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.authentication.ReauthenticationError
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.networkErrorMessage
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state for the caregiver account deletion screen.
 *
 * Family warnings must load before deletion is enabled. A failed warning read leaves
 * [warningsLoaded] false so the screen offers a retry. Successful deletion normally restarts the
 * app; [isDeleting] remains true until that happens.
 *
 * @param isLoading Whether the profile and family warnings are being read. Initially true.
 * @param isDeleting Whether reauthentication, remote deletion, or local cleanup is in progress.
 *   While true, the screen shows progress and blocks Cancel and system Back.
 * @param warningsLoaded Whether all family reads succeeded and deletion may be confirmed.
 * @param warnings Named, per-family consequences to show before confirmation.
 * @param errorMessageRes A string resource for the screen to display once, then clear with
 *   [DeleteAccountViewModel.clearError].
 * @param localCleanupNeeded Whether the remote account is already gone. The next confirmation calls
 *   [AccountDeletionRepository.clearLocalData] instead of deleting it again.
 */
data class DeleteAccountUIState(
    val isLoading: Boolean = true,
    val isDeleting: Boolean = false,
    val warningsLoaded: Boolean = false,
    val warnings: List<UiText.Resource> = emptyList(),
    @param:StringRes val errorMessageRes: Int? = null,
    val localCleanupNeeded: Boolean = false,
)

/**
 * Loads family warnings, confirms the Google account, and requests permanent deletion.
 *
 * All external reads and writes go through repositories. The deletion repository clears local data
 * and restarts the app on success; there is no success-navigation state.
 *
 * @param deletionRepository Deletes the account or retries local cleanup.
 * @param authRepository Reauthenticates the currently signed-in account.
 * @param profileRepository Reads the current caregiver profile.
 * @param circleRepository Reads each family to determine last-member and last-caregiver warnings.
 * @param connectivityMonitor Tells whether the phone is online before Google reauthentication, and
 *   whether a network failure says the phone is offline or that the server didn't answer.
 */
class DeleteAccountViewModel(
    private val deletionRepository: AccountDeletionRepository =
        AccountDeletionRepositoryProvider.default.repository,
    private val authRepository: AuthRepository = AuthRepositoryProvider.default.repository,
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val circleRepository: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
    private val connectivityMonitor: ConnectivityMonitor =
        ConnectivityMonitorProvider.default.monitor,
) : ViewModel() {
  private val _uiState = MutableStateFlow(DeleteAccountUIState())
  val uiState: StateFlow<DeleteAccountUIState> = _uiState.asStateFlow()
  private var warningJob: Job? = null

  /** Clears an error after the screen shows it. */
  fun clearError() {
    _uiState.update { it.copy(errorMessageRes = null) }
  }

  /**
   * Reads every family before enabling confirmation. Every circle ID in the caregiver profile must
   * resolve: a missing or unreadable circle is not skipped, because its deletion consequences
   * cannot be shown. This preserves the profile/circle invariant described in
   * `functions/src/circleCleanup.js`.
   *
   * Retry handles temporary read failures. A permanently stale circle ID needs data repair before
   * account deletion can proceed; repeating Retry alone will not resolve it.
   */
  fun loadWarnings() {
    if (
        _uiState.value.warningsLoaded || _uiState.value.isDeleting || warningJob?.isActive == true
    ) {
      return
    }
    _uiState.update { it.copy(isLoading = true, errorMessageRes = null) }
    warningJob = viewModelScope.launch {
      try {
        val profile =
            profileRepository.getCurrentProfile().getOrThrow()
                ?: error("The caregiver profile is unavailable")
        val warnings = mutableListOf<UiText.Resource>()
        for (circleId in profile.circleIds) {
          val circle = circleRepository.getCircle(circleId).getOrThrow()
          if (circle.memberIds.all { it == profile.uid }) {
            warnings +=
                UiText.Resource(R.string.deleteAccountLastMemberWarning, listOf(circle.name))
          } else if (circle.memberIds.filter { it != circle.patientId } == listOf(profile.uid)) {
            warnings +=
                UiText.Resource(R.string.deleteAccountLastCaregiverWarning, listOf(circle.name))
          }
        }
        _uiState.update { it.copy(isLoading = false, warningsLoaded = true, warnings = warnings) }
      } catch (error: CancellationException) {
        throw error
      } catch (_: Exception) {
        _uiState.update {
          it.copy(
              isLoading = false,
              errorMessageRes = R.string.deleteAccountCheckFamiliesError,
          )
        }
      }
    }
  }

  /**
   * Requests a fresh Google credential and reauthenticates before deletion.
   *
   * A repeat attempt after [AccountDeletionError.LocalDataNotCleared] skips Google and calls
   * [AccountDeletionRepository.clearLocalData] because the remote account is already deleted. That
   * device-only cleanup still runs while offline. While the remote account remains, an offline
   * phone shows [R.string.errorOffline] and does not ask Google.
   *
   * @param context Activity context used by Credential Manager and for the Google client ID.
   * @param credentialManager Supplies the Google credential for reauthentication.
   */
  fun deleteAccount(context: Context, credentialManager: CredentialManager) {
    if (_uiState.value.isDeleting || !_uiState.value.warningsLoaded) return
    // The account still has to be deleted remotely: say so and do not open Google.
    if (!_uiState.value.localCleanupNeeded && !connectivityMonitor.isOnline.value) {
      _uiState.update { it.copy(errorMessageRes = R.string.errorOffline) }
      return
    }
    val clientId = context.getString(R.string.default_web_client_id)
    _uiState.update { it.copy(isDeleting = true, errorMessageRes = null) }
    viewModelScope.launch {
      try {
        performAccountDeletion(context, credentialManager, clientId)
      } catch (_: GetCredentialCancellationException) {
        _uiState.update { it.copy(isDeleting = false) }
      } catch (_: NoCredentialException) {
        _uiState.update {
          it.copy(isDeleting = false, errorMessageRes = R.string.deleteAccountNoGoogleAccountError)
        }
      } catch (error: CancellationException) {
        throw error
      } catch (_: Exception) {
        _uiState.update {
          it.copy(
              isDeleting = false,
              errorMessageRes =
                  if (it.localCleanupNeeded) R.string.deleteAccountCleanupError
                  else R.string.deleteAccountUnknownError,
          )
        }
      }
    }
  }

  /**
   * Performs the suspending deletion steps while [deleteAccount] owns coroutine exception handling.
   *
   * Keeping the cleanup and Google reauthentication paths here reduces the nested decisions in
   * [deleteAccount]. After remote deletion, a retry only clears local data; otherwise this obtains
   * a fresh Google credential, reauthenticates, and deletes the account.
   *
   * @param context Activity context used to request the Google credential.
   * @param credentialManager Supplies the Google credential for reauthentication.
   * @param clientId Google client ID used to build the credential request.
   */
  private suspend fun performAccountDeletion(
      context: Context,
      credentialManager: CredentialManager,
      clientId: String,
  ) {
    if (_uiState.value.localCleanupNeeded) {
      handleResult(deletionRepository.clearLocalData())
      return
    }
    val option = GetSignInWithGoogleOption.Builder(clientId).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val credential = credentialManager.getCredential(context, request).credential
    authRepository
        .reauthenticateWithGoogle(credential)
        .fold(
            onSuccess = { handleResult(deletionRepository.deleteAccount()) },
            onFailure = { handleReauthenticationFailure(it) },
        )
  }

  /**
   * Maps a failed Google reauthentication to a translated UI error. If the account no longer
   * exists, immediately tries to clear local data and marks cleanup for later retries.
   *
   * @param error The failure returned by [AuthRepository.reauthenticateWithGoogle].
   */
  private suspend fun handleReauthenticationFailure(error: Throwable) {
    if (error == ReauthenticationError.AccountNotFound) {
      _uiState.update { it.copy(localCleanupNeeded = true) }
      handleResult(deletionRepository.clearLocalData())
      return
    }
    @StringRes
    val messageRes =
        when (error) {
          ReauthenticationError.WrongAccount -> R.string.deleteAccountWrongAccountError
          ReauthenticationError.Network -> connectivityMonitor.networkErrorMessage()
          else -> R.string.deleteAccountReauthenticationError
        }
    _uiState.update { it.copy(isDeleting = false, errorMessageRes = messageRes) }
  }

  /**
   * Handles a deletion or local-cleanup result. A failure restores the action and shows a
   * translated error; incomplete local cleanup stays marked so the next attempt skips deletion. On
   * success, the repository restarts the app, so this function leaves the progress state active.
   *
   * @param result The result of [AccountDeletionRepository.deleteAccount] or
   *   [AccountDeletionRepository.clearLocalData].
   */
  private fun handleResult(result: Result<Unit>) {
    result.onFailure { error ->
      @StringRes
      val messageRes =
          when (error) {
            AccountDeletionError.Network -> connectivityMonitor.networkErrorMessage()
            AccountDeletionError.ReauthenticationRequired ->
                R.string.deleteAccountReauthenticationRequiredError
            is AccountDeletionError.LocalDataNotCleared -> R.string.deleteAccountCleanupError
            else -> R.string.deleteAccountUnknownError
          }
      _uiState.update {
        it.copy(
            isDeleting = false,
            localCleanupNeeded =
                it.localCleanupNeeded || error is AccountDeletionError.LocalDataNotCleared,
            errorMessageRes = messageRes,
        )
      }
    }
  }
}
