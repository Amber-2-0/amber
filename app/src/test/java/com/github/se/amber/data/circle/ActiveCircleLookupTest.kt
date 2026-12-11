// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

/**
 * Tests [findActiveCircleId]: the circle found for the signed-in user, the cases where there is
 * none, and the failure when the profile can't be read.
 */
class ActiveCircleLookupTest {
  private val authRepo = mockk<AuthRepository>()
  private val profileRepo = mockk<ProfileRepository>()
  private val activeCircleRepo = mockk<ActiveCircleRepository>()

  @Before
  fun setUp() {
    every { authRepo.currentUser } returns AuthUser(UID)
    coEvery { profileRepo.getProfile(UID) } returns
        Result.success(UserProfile(uid = UID, circleIds = listOf(CIRCLE, OTHER_CIRCLE)))
    every { activeCircleRepo.activeCircleId(UID, listOf(CIRCLE, OTHER_CIRCLE)) } returns
        flowOf(OTHER_CIRCLE)
  }

  private suspend fun find() = findActiveCircleId(authRepo, profileRepo, activeCircleRepo)

  @Test
  fun givesTheActiveCircleOfTheSignedInUser() = runTest {
    assertEquals(OTHER_CIRCLE, find().getOrThrow())
  }

  @Test
  fun givesNullWhenNobodyIsSignedIn() = runTest {
    every { authRepo.currentUser } returns null
    assertNull(find().getOrThrow())
    coVerify(exactly = 0) { profileRepo.getProfile(any()) }
  }

  @Test
  fun givesNullWhenThereIsNoProfile() = runTest {
    coEvery { profileRepo.getProfile(UID) } returns Result.success(null)
    assertNull(find().getOrThrow())
  }

  @Test
  fun givesNullWhenThereIsNoActiveCircle() = runTest {
    every { activeCircleRepo.activeCircleId(UID, any()) } returns flowOf(null)
    assertNull(find().getOrThrow())
  }

  @Test
  fun failsWithTheErrorOfAnUnreadableProfile() = runTest {
    val error = RuntimeException("offline")
    coEvery { profileRepo.getProfile(UID) } returns Result.failure(error)
    assertSame(error, find().exceptionOrNull())
  }

  private companion object {
    const val UID = "user1"
    const val CIRCLE = "circle1"
    const val OTHER_CIRCLE = "circle2"
  }
}
