// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import android.util.Log
import com.github.se.amber.data.appointment.AppointmentError
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.OccurrencesRead
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaRepository
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCircleCacheTest {
  private val user =
      UserProfile(uid = "patient", role = Role.PATIENT, circleIds = listOf("c1", "", "c1"))
  private val circle =
      CareCircle(
          id = "c1",
          memberIds = listOf("patient", "caregiver-a", "caregiver-b"),
          patientId = "patient",
      )

  // Every read answers, unless a test says otherwise
  private val circles =
      mockk<CareCircleRepository> { coEvery { getCircle("c1") } returns Result.success(circle) }
  private val profiles =
      mockk<ProfileRepository> { coEvery { getProfile(any()) } returns Result.success(null) }
  private val media =
      mockk<MediaRepository> { every { observeApprovedMedia("c1") } returns flowOf(emptyList()) }
  private val appointments =
      mockk<AppointmentRepository> {
        every { zone() } returns ZoneOffset.UTC
        coEvery { getOccurrences(any(), any(), any()) } returns
            Result.success(OccurrencesRead(emptyList(), isFromCache = false))
      }

  private fun cacheIn(scope: CoroutineScope) =
      OfflineCircleCache({ circles }, { profiles }, { media }, { appointments }, scope)

  @Test
  fun load_readsTheCircleItsOtherMembersItsMediaAndItsAppointmentsOnce() = runTest {
    cacheIn(backgroundScope).load(user).join()

    // A blank id is skipped and a repeated one read once
    coVerify(exactly = 1) { circles.getCircle("c1") }
    coVerify(exactly = 1) { circles.getCircle(any()) }
    coVerify(exactly = 1) { profiles.getProfile("caregiver-a") }
    coVerify(exactly = 1) { profiles.getProfile("caregiver-b") }
    // The user's own profile was already read to find their circles
    coVerify(exactly = 0) { profiles.getProfile("patient") }
    verify(exactly = 1) { media.observeApprovedMedia("c1") }
    // From the first day of this month, the one the calendar opens on
    val firstDay = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1)
    coVerify(exactly = 1) {
      appointments.getOccurrences("c1", firstDay, OfflineCircleCache.APPOINTMENT_DAYS)
    }
  }

  @Test
  fun load_aCircleItCannotReadStopsThere() = runTest {
    coEvery { circles.getCircle("c1") } returns Result.failure(CareCircleError.Network)

    cacheIn(backgroundScope).load(user).join()

    coVerify(exactly = 0) { profiles.getProfile(any()) }
    verify(exactly = 0) { media.observeApprovedMedia(any()) }
    coVerify(exactly = 0) { appointments.getOccurrences(any(), any(), any()) }
  }

  @Test
  fun load_failingReadsDontStopTheOthersOrTheCaller() = runTest {
    // A read that throws, rather than returning a failure, must not cancel its siblings either
    coEvery { profiles.getProfile("caregiver-a") } throws IllegalStateException("x")
    every { media.observeApprovedMedia("c1") } returns flow { throw IllegalStateException("x") }
    coEvery { appointments.getOccurrences(any(), any(), any()) } returns
        Result.failure(AppointmentError.PermissionDenied())

    val job = cacheIn(backgroundScope).load(user)
    job.join()

    assertFalse(job.isCancelled)
    coVerify(exactly = 1) { profiles.getProfile("caregiver-b") }
    verify(exactly = 1) { media.observeApprovedMedia("c1") }
    coVerify(exactly = 1) { appointments.getOccurrences(any(), any(), any()) }
  }

  @Test
  fun load_aMediaListThatNeverAnswersIsLeftAfterTheWait() = runTest {
    // A flow that never emits, like a listener waiting for a server it can't reach
    every { media.observeApprovedMedia("c1") } returns flow { awaitCancellation() }

    val job = cacheIn(backgroundScope).load(user)
    testScheduler.advanceTimeBy(OfflineCircleCache.MEDIA_WAIT.inWholeMilliseconds + 1)
    testScheduler.runCurrent()

    assertTrue(job.isCompleted)
  }

  @Test
  fun load_aUserWithoutCirclesReadsNothing() = runTest {
    cacheIn(backgroundScope).load(user.copy(circleIds = emptyList())).join()

    coVerify(exactly = 0) { circles.getCircle(any()) }
    verify(exactly = 0) { media.observeApprovedMedia(any()) }
  }

  @Test
  fun load_aCircleWithoutItsPatientYetReadsOnlyItsMembers() = runTest {
    coEvery { circles.getCircle("c1") } returns Result.success(circle.copy(patientId = ""))

    cacheIn(backgroundScope).load(user).join()

    coVerify(exactly = 0) { profiles.getProfile("") }
    coVerify(exactly = 2) { profiles.getProfile(any()) }
  }

  @Test
  fun cancel_stopsTheRunningReadsAndTheNextLoadStillRuns() = runTest {
    // A read still waiting for the server when the user signs out
    every { media.observeApprovedMedia("c1") } returns flow { awaitCancellation() }
    val cache = cacheIn(backgroundScope)
    val signedOut = cache.load(user)
    testScheduler.runCurrent()

    cache.cancel()
    signedOut.join()
    assertTrue(signedOut.isCancelled)

    every { media.observeApprovedMedia("c1") } returns flowOf(emptyList())
    val nextUser = cache.load(user)
    nextUser.join()
    assertFalse(nextUser.isCancelled)
    coVerify(exactly = 2) { circles.getCircle("c1") }
  }

  @Test
  fun load_cancelledReadsStopWithoutBeingLoggedAsFailures() = runTest {
    mockkStatic(Log::class)
    every { Log.w(any(), any<String>(), any()) } returns 0
    try {
      // Reads still waiting for the server when the app stops them
      every { media.observeApprovedMedia("c1") } returns flow { awaitCancellation() }
      coEvery { appointments.getOccurrences(any(), any(), any()) } coAnswers { awaitCancellation() }

      val job = cacheIn(backgroundScope).load(user)
      yield()
      testScheduler.runCurrent()
      job.cancel()
      job.join()

      assertTrue(job.isCancelled)
      verify(exactly = 0) { Log.w(any(), any<String>(), any()) }
    } finally {
      unmockkStatic(Log::class)
    }
  }
}
