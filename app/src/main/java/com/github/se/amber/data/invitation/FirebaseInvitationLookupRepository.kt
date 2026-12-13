// Written by Neha Chakraborty and Copilot
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.invitation

import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.read
import com.github.se.amber.data.helpers.invitations
import com.github.se.amber.data.helpers.resultOf
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore

/**
 * Firebase-backed implementation that retrieves a caregiver's invitations for one care circle.
 *
 * A malformed invitation makes the complete lookup fail rather than silently omitting it.
 *
 * @param connectivityMonitor when it says offline, the invitations are read from the phone's copy
 *   only, so the call answers at once (see [read]). An empty answer from the phone's copy fails
 *   with `UNAVAILABLE`: it can't tell "no invitations" from "never loaded on this phone".
 */
class FirebaseInvitationLookupRepository(
    private val connectivityMonitor: ConnectivityMonitor,
    private val authRepository: AuthRepository = AuthRepositoryProvider.repository,
    private val firestore: FirebaseFirestore = Firebase.firestore,
    private val timeProvider: () -> Long = System::currentTimeMillis,
) : InvitationLookupRepository {

  override suspend fun getInvitations(selectedCircleId: String): Result<List<InvitationSummary>> {
    val creatorUid =
        authRepository.currentUser?.uid
            ?: return Result.failure(IllegalStateException("No Firebase user is signed in"))

    return resultOf {
      val snapshot =
          firestore
              .invitations()
              .whereEqualTo(CREATED_BY_FIELD, creatorUid)
              .whereEqualTo(CIRCLE_ID_FIELD, selectedCircleId)
              .read(connectivityMonitor)
      // Empty from the phone's copy may only mean the invitations were never loaded here
      if (snapshot.isEmpty && snapshot.metadata.isFromCache) {
        throw FirebaseFirestoreException(
            "Invitations not on the phone",
            FirebaseFirestoreException.Code.UNAVAILABLE,
        )
      }
      val invitationSnapshots = snapshot.documents
      val currentTimeMillis = timeProvider()
      invitationSnapshots
          .map { document -> document.toInvitationSummary(currentTimeMillis) }
          .sortedByDescending(InvitationSummary::createdAt)
    }
  }

  private fun DocumentSnapshot.toInvitationSummary(currentTimeMillis: Long): InvitationSummary {
    val createdAt = getLong(CREATED_AT_FIELD) ?: invalidInvitation()
    val expiresAt = getLong(EXPIRES_AT_FIELD) ?: invalidInvitation()
    val usedBy = get(USED_BY_FIELD)
    if (usedBy != null && usedBy !is String) {
      invalidInvitation()
    }

    val status =
        when {
          usedBy is String -> InvitationStatus.USED
          expiresAt <= currentTimeMillis -> InvitationStatus.EXPIRED
          else -> InvitationStatus.ACTIVE
        }

    return InvitationSummary(id, createdAt, expiresAt, status)
  }

  private fun DocumentSnapshot.invalidInvitation(): Nothing =
      throw IllegalStateException("Invitation $id has an invalid format")

  private companion object {
    const val CREATED_BY_FIELD = "createdBy"
    const val CIRCLE_ID_FIELD = "circleId"
    const val CREATED_AT_FIELD = "createdAt"
    const val EXPIRES_AT_FIELD = "expiresAt"
    const val USED_BY_FIELD = "usedBy"
  }
}
