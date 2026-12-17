// Written by Neha Chakraborty and Copilot
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.invitation

import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.helpers.FirebaseFailure
import com.github.se.amber.data.helpers.failure
import com.github.se.amber.data.helpers.invitations
import com.github.se.amber.model.validation.InputValidation.INVITATION_CODE_ALPHABET
import com.github.se.amber.model.validation.InputValidation.INVITATION_CODE_LENGTH
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import java.security.SecureRandom
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.tasks.await

/** Firebase-backed implementation that creates collision-resistant universal invitation codes. */
class FirebaseInvitationCreationRepository(
    private val authRepository: AuthRepository,
    private val firestore: FirebaseFirestore,
    private val timeProvider: () -> Long = System::currentTimeMillis,
    private val codeGenerator: () -> String = ::generateSecureCode,
    private val maximumCreateAttempts: Int = DEFAULT_MAXIMUM_CREATE_ATTEMPTS,
) : InvitationCreationRepository {

  init {
    require(maximumCreateAttempts > 0) { "maximumCreateAttempts must be positive" }
  }

  override suspend fun createInvitation(selectedCircleId: String): Result<String> {
    val creatorUid =
        authRepository.currentUser?.uid
            ?: return Result.failure(InvitationCreationError.NotAuthenticated)
    val createdAt = timeProvider()
    val expiresAt =
        calculateExpiry(createdAt) ?: return Result.failure(InvitationCreationError.InvalidExpiry)

    repeat(maximumCreateAttempts) {
      val code = codeGenerator()
      val invitationPayload =
          universalInvitationPayload(
              code = code,
              circleId = selectedCircleId,
              createdBy = creatorUid,
              createdAt = createdAt,
              expiresAt = expiresAt,
          )

      try {
        val invitationReference = firestore.invitations().document(code)
        firestore
            .runTransaction { transaction ->
              if (transaction.get(invitationReference).exists()) {
                throw InvitationCodeCollisionException()
              }
              transaction.set(invitationReference, invitationPayload)
            }
            .await()
        return Result.success(code)
      } catch (_: InvitationCodeCollisionException) {
        return@repeat
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: FirebaseFirestoreException) {
        if (exception.code == FirebaseFirestoreException.Code.ALREADY_EXISTS) {
          return@repeat
        }
        return Result.failure(exception.toInvitationCreationError())
      } catch (exception: Exception) {
        return Result.failure(InvitationCreationError.Unknown(exception))
      }
    }

    return Result.failure(InvitationCreationError.CodesTaken)
  }

  private fun calculateExpiry(createdAt: Long): Long? =
      try {
        Math.addExact(createdAt, INVITATION_LIFETIME_MILLIS).takeIf { it > createdAt }
      } catch (_: ArithmeticException) {
        null
      }

  private fun FirebaseFirestoreException.toInvitationCreationError(): InvitationCreationError =
      when (failure) {
        FirebaseFailure.PERMISSION_DENIED -> InvitationCreationError.PermissionDenied
        FirebaseFailure.NOT_AUTHENTICATED -> InvitationCreationError.NotAuthenticated
        FirebaseFailure.NETWORK -> InvitationCreationError.Network
        FirebaseFailure.NOT_FOUND,
        FirebaseFailure.UNKNOWN -> InvitationCreationError.Unknown(this)
      }

  private companion object {
    const val DEFAULT_MAXIMUM_CREATE_ATTEMPTS = 5
    const val INVITATION_LIFETIME_MILLIS = 30L * 24 * 60 * 60 * 1_000
  }
}

internal fun universalInvitationPayload(
    code: String,
    circleId: String,
    createdBy: String,
    createdAt: Long,
    expiresAt: Long,
): Map<String, Any?> =
    mapOf(
        "code" to code,
        "circleId" to circleId,
        "createdBy" to createdBy,
        "createdAt" to createdAt,
        "expiresAt" to expiresAt,
        "usedBy" to null,
    )

private val secureRandom = SecureRandom()

private class InvitationCodeCollisionException : Exception()

// The format InputValidation.INVITATION_CODE checks the typed codes against
internal fun generateSecureCode(): String =
    buildString(INVITATION_CODE_LENGTH) {
      repeat(INVITATION_CODE_LENGTH) {
        append(INVITATION_CODE_ALPHABET[secureRandom.nextInt(INVITATION_CODE_ALPHABET.length)])
      }
    }
