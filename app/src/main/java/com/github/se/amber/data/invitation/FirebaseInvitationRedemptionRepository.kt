// Written by Neha Chakraborty and Copilot, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.invitation

import com.github.se.amber.data.connectivity.causedByConnection
import com.github.se.amber.data.helpers.FirebaseFailure
import com.github.se.amber.data.helpers.failure
import com.github.se.amber.data.helpers.malformedResponse
import com.github.se.amber.data.helpers.mapFailure
import com.github.se.amber.data.helpers.reason
import com.github.se.amber.data.helpers.resultOf
import com.github.se.amber.model.user.Role
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await

/** Firebase Functions-backed implementation of [InvitationRedemptionRepository]. */
class FirebaseInvitationRedemptionRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance(),
) : InvitationRedemptionRepository {

  override suspend fun redeemInvitation(code: String): Result<InvitationRedemptionResult> {
    if (!INVITATION_CODE_REGEX.matches(code)) {
      return Result.failure(InvitationError.InvalidCode)
    }

    return resultOf {
      val result =
          functions
              .getHttpsCallable(REDEEM_INVITATION_FUNCTION)
              .call(mapOf(INVITATION_CODE_KEY to code))
              .await()

      result.data.toInvitationRedemptionResult()
    }
        .mapFailure { exception ->
          when (exception) {
            is InvitationError -> exception
            is FirebaseFunctionsException -> exception.toInvitationError()
            else -> InvitationError.Unknown(exception)
          }
        }
  }

  /**
   * The function's answer as a result.
   *
   * @throws IllegalStateException from [malformedResponse] if the answer doesn't have the expected
   *   form; it becomes [InvitationError.Unknown].
   */
  private fun Any?.toInvitationRedemptionResult(): InvitationRedemptionResult {
    val response = this as? Map<*, *> ?: throw malformedResponse(REDEEM_INVITATION_FUNCTION)
    val careCircleId = response[CARE_CIRCLE_ID_KEY] as? String
    val roleName = response[ROLE_KEY] as? String
    val role = Role.entries.firstOrNull { it.name == roleName }
    if (careCircleId.isNullOrBlank() || role == null) {
      throw malformedResponse(REDEEM_INVITATION_FUNCTION)
    }
    return InvitationRedemptionResult(careCircleId = careCircleId, role = role)
  }

  private fun FirebaseFunctionsException.toInvitationError(): InvitationError =
      // Offline, the call never reaches the server and Firebase reports it as INTERNAL, with the
      // network error as its cause.
      if (causedByConnection()) InvitationError.Network
      else
          when (code) {
            FirebaseFunctionsException.Code.INVALID_ARGUMENT -> InvitationError.InvalidCode
            FirebaseFunctionsException.Code.FAILED_PRECONDITION -> toPreconditionError()
            else ->
                when (failure) {
                  FirebaseFailure.NOT_FOUND -> InvitationError.InvitationNotFound
                  FirebaseFailure.NETWORK -> InvitationError.Network
                  FirebaseFailure.PERMISSION_DENIED,
                  FirebaseFailure.NOT_AUTHENTICATED,
                  FirebaseFailure.UNKNOWN -> InvitationError.Unknown(this)
                }
          }

  /** Maps the backend's machine-readable `details.reason`; the message is for logs only. */
  private fun FirebaseFunctionsException.toPreconditionError(): InvitationError =
      when (reason) {
        "INVITATION_ALREADY_REDEEMED" -> InvitationError.InvitationAlreadyUsed
        "INVITATION_EXPIRED" -> InvitationError.InvitationExpired
        "ALREADY_CIRCLE_MEMBER" -> InvitationError.UserAlreadyBelongsToCircle
        "PROFILE_INVALID" -> InvitationError.MissingOrInvalidUserProfile
        "PATIENT_SLOT_TAKEN" -> InvitationError.PatientSlotAlreadyOccupied
        "CIRCLE_UNAVAILABLE" -> InvitationError.InvalidOrUnavailableCareCircle
        else -> InvitationError.Unknown(this)
      }

  private companion object {
    val INVITATION_CODE_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")
    const val REDEEM_INVITATION_FUNCTION = "redeemInvitation"
    const val INVITATION_CODE_KEY = "code"
    const val CARE_CIRCLE_ID_KEY = "circleId"
    const val ROLE_KEY = "role"
  }
}
