// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.session

import android.util.Log
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.profile.ProfileReadError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MediaRepository
import com.github.se.amber.model.media.OutboxEntry
import com.github.se.amber.model.media.SendState
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UnsentChangesTest {
  private val circleId = "c1"
  private val waiting =
      OutboxEntry(
          MediaItem.Picture(id = "m1", storagePath = "careCircles/c1/media/m1.jpg"),
          SendState.WAITING,
      )

  private val profiles = mockk<ProfileRepository>()
  private val media = mockk<MediaRepository>()
  private val appointments = mockk<AppointmentRepository>()
  private val unsentChanges =
      UnsentChanges.device(
          profiles = { profiles },
          media = { media },
          appointments = { appointments },
      )

  @Before
  fun setUp() {
    mockkStatic(Log::class)
    every { Log.w(any(), any<String>(), any()) } returns 0
    coEvery { profiles.getCurrentProfile() } returns
        Result.success(
            UserProfile(uid = "u1", role = Role.CAREGIVER, circleIds = listOf("", circleId))
        )
    every { media.observeOutbox(circleId) } returns flowOf(emptyList())
    coEvery { appointments.hasUnsyncedWrites() } returns false
  }

  @After fun tearDown() = unmockkAll()

  @Test
  fun nothingUnsent_isFalse() = runTest {
    assertFalse(unsentChanges.any())
    // A blank circle id has no outbox to read
    coVerify(exactly = 0) { media.observeOutbox("") }
  }

  @Test
  fun aMediaWaitingInTheOutbox_isTrueWithoutWaitingForFirestore() = runTest {
    every { media.observeOutbox(circleId) } returns flowOf(listOf(waiting))

    assertTrue(unsentChanges.any())
    coVerify(exactly = 0) { appointments.hasUnsyncedWrites() }
  }

  @Test
  fun aPendingFirestoreWrite_isTrue() = runTest {
    coEvery { appointments.hasUnsyncedWrites() } returns true

    assertTrue(unsentChanges.any())
  }

  @Test
  fun aCheckThatFails_countsAsUnsent() = runTest {
    coEvery { profiles.getCurrentProfile() } returns Result.failure(ProfileReadError.Network)
    assertTrue(unsentChanges.any())

    coEvery { profiles.getCurrentProfile() } returns
        Result.success(UserProfile(uid = "u1", circleIds = listOf(circleId)))
    every { media.observeOutbox(circleId) } returns flow { throw IOException("outbox unreadable") }
    assertTrue(unsentChanges.any())
  }

  @Test
  fun aUserWithoutProfile_stillChecksFirestore() = runTest {
    coEvery { profiles.getCurrentProfile() } returns Result.success(null)
    coEvery { appointments.hasUnsyncedWrites() } returns true

    assertTrue(unsentChanges.any())
    coVerify(exactly = 0) { media.observeOutbox(any()) }
  }

  @Test
  fun aCancelledCheck_isCancelledNotReportedAsUnsent() = runTest {
    coEvery { appointments.hasUnsyncedWrites() } coAnswers { awaitCancellation() }
    var answer: Boolean? = null

    val check = launch { answer = unsentChanges.any() }
    testScheduler.runCurrent()
    check.cancel()
    check.join()

    assertTrue(check.isCancelled)
    assertEquals(null, answer)
    verify(exactly = 0) { Log.w(any(), any<String>(), any()) }
  }
}
