// Written by Neha Chakraborty and Copilot
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.invitation

/** Creates a universal invitation code for the authenticated caregiver's selected care circle. */
fun interface InvitationCreationRepository {

  /**
   * Persists a new invitation for [selectedCircleId] and returns its code, or an
   * [InvitationCreationError] saying why it couldn't.
   *
   * The implementation derives the creator, creation time, and fixed 30-day expiration internally.
   * It never accepts an invited role or expiration from the caller.
   */
  suspend fun createInvitation(selectedCircleId: String): Result<String>
}

/**
 * Typed failures returned by [InvitationCreationRepository.createInvitation].
 *
 * Messages are developer-facing diagnostics. The UI must map each subtype to a string resource
 * instead of displaying [message].
 */
sealed class InvitationCreationError(message: String, cause: Throwable? = null) :
    Exception(message, cause) {
  /** The internally calculated expiration is invalid and no write was attempted. */
  data object InvalidExpiry : InvitationCreationError("Invalid invitation expiry")

  /** No Firebase user is signed in. */
  data object NotAuthenticated : InvitationCreationError("Not signed in")

  /** Firestore rejected invitation creation for the current user. */
  data object PermissionDenied : InvitationCreationError("Permission denied")

  /** Firestore could not be reached before the request deadline. */
  data object Network : InvitationCreationError("Network unavailable")

  /** Every generated code collided with an existing invitation document. */
  data object CodesTaken : InvitationCreationError("Every generated code was taken")

  /** Firestore failed for a reason that is not represented by a more specific error. */
  data class Unknown(val source: Throwable) :
      InvitationCreationError("Unknown creation failure", source)
}
