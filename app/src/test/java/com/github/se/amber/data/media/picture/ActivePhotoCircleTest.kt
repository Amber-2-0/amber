// Written by Alaabrine, with assistance from Cursor
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.circle.CareCircleError
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.UserProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks [ActivePhotoCircle]: one shared read, a circle switch, and a different signed-in user. */
class ActivePhotoCircleTest {
  private var now = 0L
  private val auth = FakeCurrentUser("u1")
  private val profiles = FakeCurrentProfile(user("u1", "c1"))
  private val active = FakeActiveCircle("c1")
  private val circles = FakeCareCircles()
  private val cache = ActivePhotoCircle(profiles, active, circles, auth, now = { now })

  init {
    circles.circles["c1"] = circle("c1")
  }

  @Test
  fun aSecondCallWithinTheWindowDoesNotReadTheProfileOrTheCircleAgain() = runTest {
    assertEquals("c1", cache.get()?.id)
    assertEquals("c1", cache.get()?.id)

    assertEquals(1, profiles.reads)
    assertEquals(1, circles.reads)
    assertEquals(2, active.reads)
    assertEquals("u1" to listOf("c1"), active.seen.first())
  }

  @Test
  fun theProfileAndTheCircleAreReadAgainAfterTheWindow() = runTest {
    cache.get()
    now += ActivePhotoCircle.MAX_AGE_MS

    assertEquals("c1", cache.get()?.id)

    assertEquals(2, profiles.reads)
    assertEquals(2, circles.reads)
  }

  @Test
  fun switchingCircleDoesNotReturnThePreviousOne() = runTest {
    profiles.profile = user("u1", "c1", "c2")
    cache.get()
    active.id = "c2"
    circles.circles["c2"] = circle("c2")

    assertEquals("c2", cache.get()?.id)
    assertEquals(1, profiles.reads)
    assertEquals(2, circles.reads)
  }

  @Test
  fun aDifferentSignedInUserDoesNotGetTheCachedCircle() = runTest {
    cache.get()
    auth.currentUser = AuthUser("u2")
    profiles.profile = user("u2", "c2")
    active.id = "c2"
    circles.circles["c2"] = circle("c2")

    assertEquals("c2", cache.get()?.id)
    assertEquals(listOf("c1", "c2"), circles.circles.keys.sorted())
    assertEquals(2, circles.reads)
  }

  @Test
  fun nobodySignedInReturnsNullAndDropsTheCachedCircle() = runTest {
    cache.get()
    auth.currentUser = null

    assertNull(cache.get())

    auth.currentUser = AuthUser("u2")
    profiles.profile = user("u2", "c2")
    active.id = "c2"
    circles.circles["c2"] = circle("c2")
    assertEquals("c2", cache.get()?.id)
  }

  @Test
  fun aBlankUidIsTreatedAsSignedOut() = runTest {
    auth.currentUser = AuthUser(" ")

    assertNull(cache.get())
    assertEquals(0, profiles.reads)
  }

  @Test
  fun noProfileReturnsNull() = runTest {
    profiles.profile = null

    assertNull(cache.get())
    assertEquals(0, circles.reads)
  }

  @Test
  fun aProfileForSomeoneElseIsIgnored() = runTest {
    profiles.profile = user("other", "c1")

    assertNull(cache.get())
    assertEquals(0, circles.reads)
  }

  @Test
  fun noActiveCircleDoesNotReadTheCircleOrTheProfileAgainWithinTheWindow() = runTest {
    active.id = null

    assertNull(cache.get())
    assertNull(cache.get())

    assertEquals(1, profiles.reads)
    assertEquals(0, circles.reads)
    assertEquals(2, active.reads)
  }

  @Test
  fun aFailedCircleReadIsRetried() = runTest {
    circles.failure = CareCircleError.Network
    assertNull(cache.get())

    circles.failure = null
    assertEquals("c1", cache.get()?.id)
    assertEquals(2, circles.reads)
  }

  @Test
  fun aCircleReadThatFinishesAfterSignOutIsDropped() = runTest {
    circles.onGet = { auth.currentUser = null }

    assertNull(cache.get())

    auth.currentUser = AuthUser("u2")
    profiles.profile = user("u2", "c2")
    active.id = "c2"
    circles.circles["c2"] = circle("c2")
    circles.onGet = {}
    assertEquals("c2", cache.get()?.id)
  }

  @Test
  fun cancellationIsRethrownAndTheNextReadStillWorks() = runTest {
    val started = CompletableDeferred<Unit>()
    circles.onGet = {
      started.complete(Unit)
      awaitCancellation()
    }
    val read = async { cache.get() }
    started.await()

    read.cancel()
    val error = runCatching { read.await() }.exceptionOrNull()

    assertTrue(error is kotlin.coroutines.cancellation.CancellationException)
    circles.onGet = {}
    assertEquals("c1", cache.get()?.id)
  }

  @OptIn(ExperimentalCoroutinesApi::class) // runCurrent
  @Test
  fun oneCircleReadServesASecondCaller() = runTest {
    val started = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    circles.onGet = {
      started.complete(Unit)
      release.await()
    }
    val first = async { cache.get() }
    started.await()
    val second = async { cache.get() }
    runCurrent()

    assertEquals(1, circles.reads)
    release.complete(Unit)

    assertEquals("c1", first.await()?.id)
    assertEquals("c1", second.await()?.id)
    assertEquals(1, circles.reads)
    assertEquals(1, profiles.reads)
  }

  private fun user(uid: String, vararg circleIds: String) =
      UserProfile(uid = uid, circleIds = circleIds.toList())

  private fun circle(id: String) = CareCircle(id = id, storageBucket = "bucket-$id")
}
