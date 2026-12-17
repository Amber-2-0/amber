// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import com.github.se.amber.data.media.picture.FakeCurrentUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests [switchToCircle] with a fake signed-in user and a recording active-circle store. */
class ActiveCircleSwitchTest {
  private val activeCircles = RecordingActiveCircle()

  @Test
  fun signedInUser_storesTheCircleAsActive() = runTest {
    switchToCircle(FakeCurrentUser(UID), activeCircles, CIRCLE)

    assertEquals(listOf(UID to CIRCLE), activeCircles.stored)
  }

  @Test
  fun signedInUser_returnsTrue() = runTest {
    assertTrue(switchToCircle(FakeCurrentUser(UID), activeCircles, CIRCLE))
  }

  @Test
  fun nobodySignedIn_storesNothing() = runTest {
    switchToCircle(FakeCurrentUser(), activeCircles, CIRCLE)

    assertTrue(activeCircles.stored.isEmpty())
  }

  @Test
  fun nobodySignedIn_returnsFalse() = runTest {
    assertFalse(switchToCircle(FakeCurrentUser(), activeCircles, CIRCLE))
  }

  @Test
  fun failedWrite_returnsFalseWithoutThrowing() = runTest {
    activeCircles.failure = IllegalStateException("disk full")

    assertFalse(switchToCircle(FakeCurrentUser(UID), activeCircles, CIRCLE))
  }

  @Test(expected = CancellationException::class)
  fun cancellation_isRethrown() = runTest {
    activeCircles.failure = CancellationException("left")

    switchToCircle(FakeCurrentUser(UID), activeCircles, CIRCLE)
  }

  private companion object {
    const val UID = "user-1"
    const val CIRCLE = "circle-1"
  }
}
