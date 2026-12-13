// Written by Neha Chakraborty and Copilot
// Modified by Alaabrine, with assistance from Cursor (Grok).
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.onboarding

import com.github.se.amber.data.helpers.FirebaseFailure
import com.github.se.amber.data.helpers.careCircles
import com.github.se.amber.data.helpers.failure
import com.github.se.amber.data.helpers.mapFailure
import com.github.se.amber.data.helpers.resultOf
import com.github.se.amber.data.helpers.user
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

/** Firebase-backed implementation of [OnboardingRepository]. */
class FirebaseOnboardingRepository(
    private val authRepository: AuthRepository = AuthRepositoryProvider.repository,
    private val firestore: FirebaseFirestore = Firebase.firestore,
    private val currentTimeMillis: () -> Long = System::currentTimeMillis,
) : OnboardingRepository {

  override suspend fun createInitialCareCircle(name: String): Result<CareCircle> {
    val circleName = name.trim()
    if (circleName.isEmpty()) {
      return Result.failure(OnboardingError.InvalidCircleName)
    }

    val uid =
        authRepository.currentUser?.uid ?: return Result.failure(OnboardingError.NotAuthenticated)
    val profileReference = firestore.user(uid)
    val circleReference = firestore.careCircles().document()

    return resultOf {
      firestore
          .runTransaction { transaction ->
            val profileSnapshot = transaction.get(profileReference)
            val profile = profileSnapshot.toObject(UserProfile::class.java)

            when {
              !profileSnapshot.exists() -> throw OnboardingError.ProfileMissing
              profile == null ||
                  !profileSnapshot.hasValidProfileFields() ||
                  profile.uid != uid ||
                  profile.person.id != uid -> throw OnboardingError.InvalidProfile
              profile.role != Role.CAREGIVER -> throw OnboardingError.NotCaregiver
            }

            CareCircle(
                    id = circleReference.id,
                    name = circleName,
                    memberIds = listOf(uid),
                    createdBy = uid,
                    createdAt = currentTimeMillis(),
                )
                .also { createdCircle ->
                  transaction.set(circleReference, createdCircle)
                  transaction.update(
                      profileReference,
                      CIRCLE_IDS_FIELD,
                      FieldValue.arrayUnion(circleReference.id),
                  )
                }
          }
          .await()
    }
        .mapFailure { exception ->
          when (exception) {
            is OnboardingError -> exception
            is FirebaseFirestoreException -> exception.toOnboardingError()
            else -> OnboardingError.Unknown(exception)
          }
        }
  }

  private fun com.google.firebase.firestore.DocumentSnapshot.hasValidProfileFields() =
      contains(UID_FIELD) &&
          contains(ROLE_FIELD) &&
          contains(PERSON_FIELD) &&
          contains(CIRCLE_IDS_FIELD)

  private fun FirebaseFirestoreException.toOnboardingError(): OnboardingError =
      when (failure) {
        FirebaseFailure.PERMISSION_DENIED -> OnboardingError.PermissionDenied
        FirebaseFailure.NOT_AUTHENTICATED -> OnboardingError.NotAuthenticated
        FirebaseFailure.NETWORK -> OnboardingError.Network
        FirebaseFailure.NOT_FOUND,
        FirebaseFailure.UNKNOWN -> OnboardingError.Unknown(this)
      }

  private companion object {
    const val UID_FIELD = "uid"
    const val ROLE_FIELD = "role"
    const val PERSON_FIELD = "person"
    const val CIRCLE_IDS_FIELD = "circleIds"
  }
}
