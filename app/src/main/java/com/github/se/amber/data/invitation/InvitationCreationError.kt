// Written by Neha Chakraborty and Copilot
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.invitation

/**
 * Typed failures returned by [InvitationCreationRepository.createInvitation].
 *
 * Messages are developer-facing diagnostics. The UI must map each subtype to a string resource
 * instead of displaying [message].
 */
sealed class InvitationCreationError(message: String) : Exception(message) {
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
  data class Unknown(val source: Throwable) : InvitationCreationError("Unknown creation failure")
}
