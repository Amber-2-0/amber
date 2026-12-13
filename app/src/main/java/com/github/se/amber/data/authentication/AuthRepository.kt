// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Alaabrine, with assistance from Composer via Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.authentication

import androidx.credentials.Credential

/**
 * Identifies an authenticated user within the app. AuthUser only exposes the uid needed by the app,
 * so that ViewModels don't need to access Firebase directly. This data class is meant to keep the
 * app's code separate from Firebase.
 *
 * @property uid The user's unique Firebase Authentication identifier.
 */
data class AuthUser(val uid: String)

/**
 * Provides the current authenticated user and Google sign-in and sign-out operations.
 *
 * [currentUser] is read on demand; it does not emit authentication state changes. Operations return
 * failures through [Result] and propagate coroutine cancellation.
 */
interface AuthRepository {
  val currentUser: AuthUser? // If null: no current signed-in user

  /**
   * Signs in to Firebase using a Google ID-token credential returned by Credential Manager. Is a
   * suspend function so that the app can wait for authentication without blocking the main thread.
   *
   * @param credential The Google credential to use for authentication.
   * @return The authenticated AuthUser on success, or a failure if the credential is unsupported,
   *   cannot be parsed, or authentication fails.
   * @throws kotlinx.coroutines.CancellationException If authentication is cancelled.
   */
  suspend fun signInWithGoogle(credential: Credential): Result<AuthUser>

  /**
   * Confirms that the signed-in user is the one at the device, using a Google ID-token credential
   * returned by Credential Manager. Needed before a sensitive action, such as deleting the account.
   *
   * @param credential The Google credential to use, which must belong to the signed-in user.
   * @return `Result.success(Unit)` once confirmed, or a [ReauthenticationError].
   * @throws kotlinx.coroutines.CancellationException If authentication is cancelled.
   */
  suspend fun reauthenticateWithGoogle(credential: Credential): Result<Unit>

  /**
   * Checks with the server that the signed-in account still exists, and signs out on this device if
   * it doesn't: the local session can outlive a deleted or disabled account.
   *
   * @return The signed-in user, or null if nobody is signed in or the account is gone: both cases
   *   return null, so a caller that needs to tell them apart reads [currentUser] first. Offline, on
   *   a server that doesn't answer in time, or on any other failure, the local user is kept, so the
   *   app still opens offline.
   * @throws kotlinx.coroutines.CancellationException If the check is cancelled.
   */
  suspend fun refreshCurrentUser(): AuthUser? = currentUser

  /**
   * Ends the Firebase session, then clears credential provider state.
   *
   * These operations are sequential. If Firebase sign-out throws, provider cleanup is not
   * attempted. If cleanup fails or is cancelled after Firebase sign-out, the Firebase session
   * remains signed out; it is not restored.
   *
   * @return `Result.success(Unit)` when both operations complete successfully. Returns
   *   `Result.failure(exception)` if either operation throws an exception other than cancellation.
   *   A failure does not necessarily mean the user is still signed in; callers should read
   *   [currentUser] to determine the current authentication state.
   * @throws kotlinx.coroutines.CancellationException If cancellation occurs during provider
   *   cleanup. Cancellation is rethrown rather than returned as a failure.
   */
  suspend fun signOut(): Result<Unit>
}

/**
 * Typed failures returned by [AuthRepository.reauthenticateWithGoogle], and by
 * [AuthRepository.signInWithGoogle] for [Network], so that ViewModels can tell them apart without
 * importing Firebase.
 *
 * Messages are developer-facing diagnostics. The UI must map each subtype to a string resource
 * instead of displaying [message].
 */
sealed class ReauthenticationError(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
  /** The Google account chosen isn't the signed-in one: try again with the right one. */
  data object WrongAccount : ReauthenticationError("Another account than the signed-in one")

  /** The account no longer exists, for example after an interrupted account deletion. */
  data object AccountNotFound : ReauthenticationError("The account no longer exists")

  /** Network unavailable during Google sign-in or reauthentication. */
  data object Network : ReauthenticationError("Network unavailable")

  data class Unknown(val source: Throwable) :
      ReauthenticationError("Unknown re-authentication failure", source)
}
