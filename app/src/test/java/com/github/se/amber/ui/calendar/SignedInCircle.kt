// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileReadError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf

/**
 * The mocked repositories a calendar ViewModel uses to find the care circle it writes to. They
 * start with [UID] signed in, whose profile lists [CIRCLE], the active circle.
 *
 * A test changes one answer to act out a failure, such as [signOut] or [failProfile].
 */
internal class SignedInCircle {
  val authRepo = mockk<AuthRepository>()
  val profileRepo = mockk<ProfileRepository>()
  val activeCircleRepo = mockk<ActiveCircleRepository>()
  val careCircleRepo = mockk<CareCircleRepository>()

  /** The active circle, with a patient so that an appointment can be added to it. */
  val circle = CareCircle(id = CIRCLE, patientId = PATIENT)

  init {
    signIn()
    readProfile()
    every { activeCircleRepo.activeCircleId(UID, listOf(CIRCLE)) } returns flowOf(CIRCLE)
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(circle)
  }

  /** [UID] is signed in. */
  fun signIn() {
    every { authRepo.currentUser } returns AuthUser(UID)
  }

  /** The profile of [UID] can be read, and lists [CIRCLE]. */
  fun readProfile() {
    coEvery { profileRepo.getProfile(UID) } returns
        Result.success(UserProfile(uid = UID, circleIds = listOf(CIRCLE)))
  }

  /** Nobody is signed in any more. */
  fun signOut() {
    every { authRepo.currentUser } returns null
  }

  /** The profile can't be read: the lookup fails. */
  fun failProfile() {
    coEvery { profileRepo.getProfile(UID) } returns Result.failure(RuntimeException("offline"))
  }

  /** The profile can't be read because the server can't be reached. */
  fun loseConnection() {
    coEvery { profileRepo.getProfile(UID) } returns Result.failure(ProfileReadError.Network)
  }

  /** Reading the profile throws [error]. */
  fun throwOnProfile(error: Throwable) {
    coEvery { profileRepo.getProfile(UID) } throws error
  }

  /** The user works in no circle. */
  fun leaveCircle() {
    every { activeCircleRepo.activeCircleId(UID, listOf(CIRCLE)) } returns flowOf(null)
  }

  companion object {
    const val UID = "user1"
    const val CIRCLE = "circle1"
    const val PATIENT = "patient1"
  }
}
