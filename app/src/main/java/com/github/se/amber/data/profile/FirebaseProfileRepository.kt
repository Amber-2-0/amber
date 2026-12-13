// Written by Neha Chakraborty and Copilot
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.profile

import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.read
import com.github.se.amber.data.helpers.FirebaseFailure
import com.github.se.amber.data.helpers.failure
import com.github.se.amber.data.helpers.mapFailure
import com.github.se.amber.data.helpers.resultOf
import com.github.se.amber.data.helpers.user
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await

/**
 * Firebase-backed implementation of [ProfileRepository].
 *
 * @param connectivityMonitor when it says offline, profiles are read from the phone's copy only, so
 *   the call answers at once (see [read]).
 */
class FirebaseProfileRepository(
    private val connectivityMonitor: ConnectivityMonitor,
    private val authRepository: AuthRepository = AuthRepositoryProvider.repository,
    private val firestore: FirebaseFirestore = Firebase.firestore,
) : ProfileRepository {

  override suspend fun createProfile(person: Person, role: Role): Result<Unit> {
    val cleanedPerson = person.cleanedForOnboarding()
    if (cleanedPerson.firstName.isBlank()) {
      return Result.failure(ProfileCreationError.InvalidPersonDetails)
    }

    val uid =
        authRepository.currentUser?.uid
            ?: return Result.failure(ProfileCreationError.NotAuthenticated)
    val profileReference = firestore.user(uid)
    val profile =
        UserProfile(
            uid = uid,
            role = role,
            person = cleanedPerson.copy(id = uid),
            circleIds = emptyList(),
        )

    return resultOf {
      firestore
          .runTransaction { transaction ->
            if (transaction.get(profileReference).exists()) {
              throw ProfileCreationError.ProfileAlreadyExists
            }
            transaction.set(profileReference, profile)
          }
          .await()
      Unit
    }
        .mapFailure { it.toProfileCreationError() }
  }

  override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> {
    val cleanedPerson = person.cleanedForOnboarding()
    if (cleanedPerson.firstName.isBlank() || cleanedPerson.lastName.isBlank()) {
      return Result.failure(ProfileUpdateError.InvalidPersonDetails)
    }

    val uid =
        authRepository.currentUser?.uid
            ?: return Result.failure(ProfileUpdateError.NotAuthenticated)
    val profileReference = firestore.user(uid)

    return resultOf {
      firestore
          .runTransaction { transaction ->
            val snapshot = transaction.get(profileReference)
            if (!snapshot.exists()) throw ProfileUpdateError.NoProfile
            val existing =
                snapshot.toObject(UserProfile::class.java) ?: throw ProfileUpdateError.NoProfile
            if (existing.circleIds.any { it.isNotBlank() }) {
              throw ProfileUpdateError.AlreadyInCareCircle
            }
            transaction.set(
                profileReference,
                existing.copy(
                    role = role,
                    person = cleanedPerson.copy(id = uid),
                    circleIds = emptyList(),
                ),
            )
          }
          .await()
      Unit
    }
        .mapFailure { it.toProfileUpdateError() }
  }

  override suspend fun getCurrentProfile(): Result<UserProfile?> {
    val uid =
        authRepository.currentUser?.uid ?: return Result.failure(ProfileReadError.NotAuthenticated)
    return getProfile(uid)
  }

  override suspend fun getProfile(uid: String): Result<UserProfile?> {
    // e.g. CareCircle.patientId before the patient joins; document("") would throw
    if (uid.isBlank()) return Result.success(null)

    return resultOf {
      val snapshot = firestore.user(uid).read(connectivityMonitor)
      when {
        !snapshot.exists() -> null
        // toObject() would silently fall back to the default role
        !snapshot.contains(ROLE_FIELD) -> throw ProfileReadError.InvalidProfile
        else ->
            try {
              snapshot.toObject(UserProfile::class.java)
            } catch (exception: RuntimeException) {
              // the stored fields don't match UserProfile, e.g. an unknown role name
              null
            } ?: throw ProfileReadError.InvalidProfile
      }
    }
        .mapFailure { it.toProfileReadError() }
  }

  private fun Exception.toProfileReadError(): ProfileReadError =
      when (this) {
        is ProfileReadError -> this
        is FirebaseFirestoreException ->
            when (failure) {
              FirebaseFailure.PERMISSION_DENIED -> ProfileReadError.PermissionDenied
              FirebaseFailure.NOT_AUTHENTICATED -> ProfileReadError.NotAuthenticated
              FirebaseFailure.NETWORK -> ProfileReadError.Network
              // Kept as before: a missing profile is read as null, so NOT_FOUND has no error of
              // its own
              FirebaseFailure.NOT_FOUND,
              FirebaseFailure.UNKNOWN -> ProfileReadError.Unknown(this)
            }
        else -> ProfileReadError.Unknown(this)
      }

  private fun Exception.toProfileUpdateError(): ProfileUpdateError =
      when (this) {
        is ProfileUpdateError -> this
        is FirebaseFirestoreException -> toProfileUpdateError()
        else -> ProfileUpdateError.Unknown(this)
      }

  private fun FirebaseFirestoreException.toProfileUpdateError(): ProfileUpdateError =
      // Kept as before: ABORTED, a transaction that lost to another write, may succeed when tried
      // again
      if (code == FirebaseFirestoreException.Code.ABORTED) {
        ProfileUpdateError.Network
      } else {
        when (failure) {
          FirebaseFailure.PERMISSION_DENIED -> ProfileUpdateError.PermissionDenied
          FirebaseFailure.NOT_AUTHENTICATED -> ProfileUpdateError.NotAuthenticated
          FirebaseFailure.NETWORK -> ProfileUpdateError.Network
          FirebaseFailure.NOT_FOUND,
          FirebaseFailure.UNKNOWN -> ProfileUpdateError.Unknown(this)
        }
      }

  private fun Exception.toProfileCreationError(): ProfileCreationError =
      when (this) {
        is ProfileCreationError -> this
        is FirebaseFirestoreException -> toProfileCreationError()
        else -> ProfileCreationError.Unknown(this)
      }

  private fun FirebaseFirestoreException.toProfileCreationError(): ProfileCreationError =
      when (code) {
        // Kept as before: ABORTED, as for an update (see toProfileUpdateError)
        FirebaseFirestoreException.Code.ABORTED -> ProfileCreationError.Network
        FirebaseFirestoreException.Code.ALREADY_EXISTS -> ProfileCreationError.ProfileAlreadyExists
        else ->
            when (failure) {
              FirebaseFailure.PERMISSION_DENIED -> ProfileCreationError.PermissionDenied
              FirebaseFailure.NOT_AUTHENTICATED -> ProfileCreationError.NotAuthenticated
              FirebaseFailure.NETWORK -> ProfileCreationError.Network
              FirebaseFailure.NOT_FOUND,
              FirebaseFailure.UNKNOWN -> ProfileCreationError.Unknown(this)
            }
      }

  private companion object {
    val ROLE_FIELD = UserProfile::role.name
  }
}

/** Trims names and stores a blank nickname as null, matching CareCircle person writes. */
private fun Person.cleanedForOnboarding(): Person =
    copy(
        firstName = firstName.trim(),
        lastName = lastName.trim(),
        nickname = nickname?.trim()?.takeIf { it.isNotEmpty() },
    )
