// Written by Neha Chakraborty and Copilot
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.profile

import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile

/** Creates and reads user profiles stored at users/{uid}. */
interface ProfileRepository {

  /**
   * Atomically creates the current authenticated user's initial profile with [person] and [role].
   *
   * [person] may include an optional [Person.nickname]; blank nicknames are stored as null. The
   * returned [Result] fails only with [ProfileCreationError]: `InvalidPersonDetails` when [person]
   * has no valid name, `NotAuthenticated` when no user is authenticated, `ProfileAlreadyExists`
   * when the user already has a profile, `PermissionDenied` when Firestore rejects the write,
   * `Network` for unavailable or timed-out Firestore operations, and `Unknown` for other failures.
   * Cancellation is rethrown.
   *
   * The implementation derives both the profile UID and `person.id` from the current authenticated
   * user and rejects an attempt to overwrite an existing profile.
   */
  suspend fun createProfile(person: Person, role: Role): Result<Unit>

  /**
   * Replaces the signed-in user's name, optional nickname, and role while that profile still has no
   * care circle.
   *
   * Used when onboarding goes back to the create-profile step and the user picks a different role
   * or edits their details. Blank nicknames clear the stored nickname. The returned [Result] fails
   * only with [ProfileUpdateError]: `InvalidPersonDetails` when [person] has no valid name,
   * `NotAuthenticated` when no user is signed in, `NoProfile` when nothing is stored yet,
   * `AlreadyInCareCircle` when [UserProfile.circleIds] is no longer empty, `PermissionDenied` when
   * Firestore rejects the write, `Network` for unavailable or timed-out Firestore operations, and
   * `Unknown` for other failures. Cancellation is rethrown.
   */
  suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit>

  /**
   * Reads the profile of the current authenticated user.
   *
   * Succeeds with `null` when the user has no profile yet (first launch, go to onboarding). Fails
   * with [ProfileReadError.NotAuthenticated] when no user is signed in, otherwise like
   * [getProfile].
   */
  suspend fun getCurrentProfile(): Result<UserProfile?>

  /**
   * Reads the profile stored at users/{[uid]}.
   *
   * Succeeds with `null` when no such profile exists. The returned [Result] fails only with
   * [ProfileReadError]: `InvalidProfile` when the stored document has no role, `PermissionDenied`
   * when Firestore rejects the read (e.g. the caller shares no circle with [uid]),
   * `NotAuthenticated` when Firestore reports no signed-in user, `Network` for unavailable or
   * timed-out Firestore operations, and `Unknown` for other failures. Cancellation is rethrown.
   */
  suspend fun getProfile(uid: String): Result<UserProfile?>
}

private const val NO_USER_SIGNED_IN = "No user is signed in"

/** Typed failures returned by [ProfileRepository.createProfile]. */
sealed class ProfileCreationError(message: String) : Exception(message) {
  data object InvalidPersonDetails : ProfileCreationError("A first name is required")

  data object NotAuthenticated : ProfileCreationError(NO_USER_SIGNED_IN)

  data object ProfileAlreadyExists : ProfileCreationError("A profile already exists for this user")

  data object PermissionDenied :
      ProfileCreationError("You do not have permission to create a profile")

  data object Network :
      ProfileCreationError("Unable to create a profile while offline or the request timed out")

  data class Unknown(val source: Throwable) : ProfileCreationError("Unable to create a profile")
}

/**
 * Typed failures returned by [ProfileRepository.getProfile] and
 * [ProfileRepository.getCurrentProfile].
 */
sealed class ProfileReadError(message: String) : Exception(message) {
  data object NotAuthenticated : ProfileReadError(NO_USER_SIGNED_IN)

  data object InvalidProfile : ProfileReadError("The stored profile is invalid")

  data object PermissionDenied : ProfileReadError("You do not have permission to read this profile")

  data object Network :
      ProfileReadError("Unable to read the profile while offline or the request timed out")

  data class Unknown(val source: Throwable) : ProfileReadError("Unable to read the profile")
}

/**
 * Typed failures returned by [ProfileRepository.updateOnboardingProfile].
 *
 * [AlreadyInCareCircle] means the account already belongs to a circle, so the role can no longer be
 * changed from onboarding.
 */
sealed class ProfileUpdateError(message: String) : Exception(message) {
  data object InvalidPersonDetails : ProfileUpdateError("A first and last name are required")

  data object NotAuthenticated : ProfileUpdateError(NO_USER_SIGNED_IN)

  data object NoProfile : ProfileUpdateError("No profile exists for this user")

  data object AlreadyInCareCircle :
      ProfileUpdateError("The profile already belongs to a care circle")

  data object PermissionDenied :
      ProfileUpdateError("You do not have permission to update this profile")

  data object Network :
      ProfileUpdateError("Unable to update the profile while offline or the request timed out")

  data class Unknown(val source: Throwable) : ProfileUpdateError("Unable to update the profile")
}
