// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.authentication.AuthRepository
import kotlinx.coroutines.flow.first

/**
 * Reads the id of the care circle the signed-in user is working in, once. It is the circle a
 * ViewModel writes to, such as the one an appointment is added to or deleted from.
 *
 * Fails when the profile can't be read: that is a failure, not a missing circle.
 *
 * @param authRepo the repository used to access the currently authenticated user.
 * @param profileRepo the repository used to load the authenticated user's profile.
 * @param activeCircleRepo the repository used to find the care circle the user is working in.
 * @return the id of the circle, null when nobody is signed in, there is no profile or no circle, or
 *   a failure when the profile can't be read.
 */
suspend fun findActiveCircleId(
    authRepo: AuthRepository,
    profileRepo: ProfileRepository,
    activeCircleRepo: ActiveCircleRepository,
): Result<String?> {
  val uid = authRepo.currentUser?.uid ?: return Result.success(null)
  val profile =
      profileRepo.getProfile(uid).getOrElse {
        return Result.failure(it)
      } ?: return Result.success(null)
  return Result.success(activeCircleRepo.activeCircleId(uid, profile.circleIds).first())
}
