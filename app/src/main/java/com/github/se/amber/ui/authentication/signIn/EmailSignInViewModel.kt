// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Grok (xAI) via Cursor.

package com.github.se.amber.ui.authentication.signIn

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.consent.TermsConsentRepository
import com.github.se.amber.data.consent.TermsConsentRepositoryProvider
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.ui.utils.UiText
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "EmailSignInViewModel"

/**
 * State displayed by [EmailSignInScreen].
 *
 * @param isLoading Whether a Google sign-in operation is currently running.
 * @param user Authenticated user after a successful Google sign-in, or null otherwise.
 * @param error Message describing the latest sign-in error, or null when there is no error.
 * @param hasAcceptedTerms Whether the Terms of Service and Privacy Policy were accepted on this
 *   phone, so sign-in doesn't ask again.
 * @param isConsentDialogOpen Whether the popup asking to accept the terms is shown.
 */
data class EmailSignInUIState(
    val isLoading: Boolean = false,
    val user: AuthUser? = null,
    val error: UiText? = null,
    val hasAcceptedTerms: Boolean = false,
    val isConsentDialogOpen: Boolean = false,
)

/**
 * Owns the UI state and authentication actions of [EmailSignInScreen].
 *
 * The ViewModel handles Google authentication through [AuthRepository]. It does not perform
 * navigation; navigation remains the responsibility of the caller displaying the screen.
 *
 * @param repository Repository used to access authentication operations.
 * @param termsRepository Remembers whether the terms were accepted on this phone.
 * @param connectivityMonitor Tells whether the phone is online, so sign-in can say when it isn't.
 */
class EmailSignInViewModel(
    private val repository: AuthRepository = AuthRepositoryProvider.repository,
    private val termsRepository: TermsConsentRepository =
        TermsConsentRepositoryProvider.default.repository,
    private val connectivityMonitor: ConnectivityMonitor = ConnectivityMonitorProvider.monitor,
) : ViewModel() {

  private val _uiState =
      MutableStateFlow(
          EmailSignInUIState(
              user = repository.currentUser,
          )
      )
  val uiState = _uiState.asStateFlow() // Read-only

  init {
    termsRepository.hasAccepted
        .onEach { accepted -> _uiState.update { it.copy(hasAcceptedTerms = accepted) } }
        .launchIn(viewModelScope)
  }

  /**
   * Starts Google sign-in, first asking to accept the terms if they weren't accepted on this phone.
   * A tap before the phone has said whether they were waits for its answer, so a user who accepted
   * isn't asked again.
   *
   * @param context Android context used by Credential Manager.
   * @param credentialManager Credential Manager used to request the Google credential.
   */
  fun onGoogleSignInClick(context: Context, credentialManager: CredentialManager) {
    viewModelScope.launch {
      if (_uiState.value.hasAcceptedTerms || termsRepository.hasAccepted.first()) {
        signInWithGoogle(context, credentialManager)
      } else {
        _uiState.update { it.copy(isConsentDialogOpen = true) }
      }
    }
  }

  /**
   * Remembers that the terms were accepted, then starts Google sign-in once it's saved, so leaving
   * the screen after signing in can't cancel the save. If they can't be remembered, sign-in still
   * starts, and the next sign-in on this phone asks again.
   *
   * @param context Android context used by Credential Manager.
   * @param credentialManager Credential Manager used to request the Google credential.
   */
  fun acceptTerms(context: Context, credentialManager: CredentialManager) {
    // Loading while it saves, so the sign-in button can't start a second sign-in meanwhile
    _uiState.update {
      it.copy(isConsentDialogOpen = false, hasAcceptedTerms = true, isLoading = true)
    }
    viewModelScope.launch {
      try {
        termsRepository.accept()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Could not remember that the terms were accepted", e)
      }
      _uiState.update { it.copy(isLoading = false) }
      signInWithGoogle(context, credentialManager)
    }
  }

  /** Closes the popup without accepting: sign-in doesn't start until they're accepted. */
  fun declineTerms() {
    _uiState.update { it.copy(isConsentDialogOpen = false) }
  }

  /**
   * Clears the current sign-in error after the screen has shown it to the user.
   *
   * This allows a later sign-in attempt to show the same error again.
   */
  fun clearError() {
    _uiState.update { it.copy(error = null) }
  }

  /**
   * Starts Google authentication using Android Credential Manager.
   *
   * A successful authentication stores the authenticated user in [uiState]. Cancelling the Google
   * account picker returns the screen to its idle state without displaying an error. Without a
   * connection, the screen says the phone is offline and does not open Google. Signing out will be
   * handled in the ViewModel of the screen that allows sign-out.
   *
   * @param context Android context used by Credential Manager and to access the OAuth client ID.
   * @param credentialManager Credential Manager used to request the Google credential.
   */
  fun signInWithGoogle(
      context: Context,
      credentialManager: CredentialManager,
  ) {
    if (_uiState.value.isLoading) return

    // Read once. Without a connection, show Amber's message instead of opening Google.
    val isOnline = connectivityMonitor.isOnline.value
    if (!isOnline) {
      _uiState.update { state -> state.copy(error = UiText.Resource(R.string.signInErrorOffline)) }
      return
    }

    _uiState.update { state -> state.copy(isLoading = true, error = null) }

    /*
       Extract the context.getString outside of viewModelScope.launch
       Context can be destroyed at any moment: if the Activity owning the context is destroyed
       before the coroutine runs, accessing context inside the asynchronous code could fail
       or reference a dead context.
    */
    val clientId = context.getString(R.string.default_web_client_id)

    viewModelScope.launch {
      try {
        // default_web...: web/server OAuth client associated with the Firebase
        // configuration: tells Google which client the sign-in is for
        val googleOption = GetSignInWithGoogleOption.Builder(clientId).build()

        // Wraps the option in a request
        val request = GetCredentialRequest.Builder().addCredentialOption(googleOption).build()

        val credential =
            credentialManager.getCredential(context = context, request = request).credential

        val user =
            repository
                .signInWithGoogle(credential)
                .getOrThrow() // Returns user on success, throws stored exception on failure

        _uiState.update { state ->
          state.copy(
              isLoading = false,
              user = user,
              error = null,
          )
        }
      } catch (_: GetCredentialCancellationException) {
        _uiState.update { state -> state.copy(isLoading = false) }
      } catch (_: NoCredentialException) { // Handle: no matching credentials found on device
        _uiState.update { state ->
          state.copy(
              isLoading = false,
              error = UiText.Resource(R.string.signInErrorNoGoogleAccount),
          )
        }
      } catch (e: CancellationException) { // Propagate to caller
        throw e
      } catch (e: Exception) {
        // The exception message is for logs only; the user sees a translated message.
        // FirebaseNetworkException is matched by name: this ViewModel must not import Firebase.
        Log.e(TAG, "Google sign-in failed", e)
        val offline =
            e is GetCredentialInterruptedException ||
                e is GetCredentialUnknownException ||
                e.javaClass.name == "com.google.firebase.FirebaseNetworkException"
        _uiState.update { state ->
          state.copy(
              isLoading = false,
              error =
                  UiText.Resource(
                      if (offline) R.string.signInErrorOffline else R.string.signInErrorFailed
                  ),
          )
        }
      }
    }
  }
}
