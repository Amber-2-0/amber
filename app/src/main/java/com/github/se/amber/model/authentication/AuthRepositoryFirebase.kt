// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Composer via Cursor.

package com.github.se.amber.model.authentication

import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Implements [AuthRepository] using Firebase Authentication and Credential Manager.
 *
 * Validates Google ID-token credentials, extract the token, wraps it in a Firebase credential and
 * awaits authentication. Sign-out ends the Firebase session before clearing credential provider
 * state; a cleanup failure does not restore the Firebase session.
 *
 * @param credentialManager The Android Credential Manager instance.
 * @param googleSignInHelper The Google sign-in credential converter.
 * @param auth The Firebase Authentication instance.
 * @param accountCheckTimeout How long to wait for the server when checking that the signed-in
 *   account still exists, before treating it as offline.
 */
class AuthRepositoryFirebase(
    private val credentialManager: CredentialManager,
    private val googleSignInHelper: GoogleSignInHelper = GoogleSignInHandler(),
    private val auth: FirebaseAuth = Firebase.auth,
    private val accountCheckTimeout: Duration = ACCOUNT_CHECK_TIMEOUT,
) : AuthRepository {

  override val currentUser: AuthUser?
    // Only continue if auth.currentUser is not null
    // If not null, create an AuthUser containing that user's ID
    get() = auth.currentUser?.let { AuthUser(it.uid) }

  override suspend fun signInWithGoogle(credential: Credential): Result<AuthUser> {
    return try {
      val firebaseCredential = firebaseCredentialOf(credential)

      // Authenticate with Firebase
      val user = checkNotNull(auth.signInWithCredential(firebaseCredential).await().user)
      Result.success(AuthUser(user.uid)) // return AuthUser
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(if (e is FirebaseNetworkException) ReauthenticationError.Network else e)
    }
  }

  override suspend fun reauthenticateWithGoogle(credential: Credential): Result<Unit> {
    return try {
      val firebaseCredential = firebaseCredentialOf(credential)
      val user = checkNotNull(auth.currentUser) { "Nobody is signed in" }
      user.reauthenticate(firebaseCredential).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val error = e.toReauthenticationError()
      // The session of a deleted account outlives it on the device, and Firebase then reports any
      // Google account as another one
      val isAccountGone =
          error == ReauthenticationError.WrongAccount &&
              auth.currentUser?.let { isGone(it) } == true
      Result.failure(if (isAccountGone) ReauthenticationError.AccountNotFound else error)
    }
  }

  override suspend fun refreshCurrentUser(): AuthUser? {
    val user = auth.currentUser ?: return null
    if (isGone(user)) signOut()
    return currentUser
  }

  /** Whether the server no longer accepts [user]: deleted, disabled, or its session revoked. */
  private suspend fun isGone(user: FirebaseUser): Boolean =
      try {
        // A slow connection must not hold the app on its loading screen: no answer counts as
        // offline
        withTimeoutOrNull(accountCheckTimeout) { user.reload().await() }
        false
      } catch (e: CancellationException) {
        throw e
      } catch (_: FirebaseAuthInvalidUserException) {
        true
      } catch (_: Exception) {
        // Offline or unknown: the account may well exist
        false
      }

  private fun Exception.toReauthenticationError(): ReauthenticationError =
      when {
        this is FirebaseNetworkException -> ReauthenticationError.Network
        this !is FirebaseAuthException -> ReauthenticationError.Unknown(this)
        errorCode == ERROR_USER_MISMATCH -> ReauthenticationError.WrongAccount
        errorCode == ERROR_USER_NOT_FOUND -> ReauthenticationError.AccountNotFound
        else -> ReauthenticationError.Unknown(this)
      }

  /**
   * Checks that [credential] is a Google one, and builds the Firebase credential from its token.
   */
  private fun firebaseCredentialOf(credential: Credential): AuthCredential {
    require(
        credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      "Unsupported sign-in credential"
    }
    return googleSignInHelper.getAuthCredential(credential.data)
  }

  override suspend fun signOut(): Result<Unit> {
    return try {
      auth.signOut()
      credentialManager.clearCredentialState(ClearCredentialStateRequest())
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private companion object {
    const val ERROR_USER_MISMATCH = "ERROR_USER_MISMATCH"
    const val ERROR_USER_NOT_FOUND = "ERROR_USER_NOT_FOUND"
    val ACCOUNT_CHECK_TIMEOUT = 5.seconds
  }
}
