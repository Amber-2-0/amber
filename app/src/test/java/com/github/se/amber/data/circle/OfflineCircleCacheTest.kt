// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import android.util.Log
import com.github.se.amber.data.appointment.AppointmentError
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.OccurrencesRead
import com.github.se.amber.data.profile.ProfileReadError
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

  private val circles = mockk<CareCircleRepository>()
  private val profiles = mockk<ProfileRepository>()
  private val media = mockk<MediaRepository>()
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
    coEvery { circles.getCircle("c1") } returns Result.success(circle)
    coEvery { profiles.getProfile(any()) } returns Result.success(null)
    every { media.observeApprovedMedia("c1") } returns flowOf(emptyList())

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
    coEvery { circles.getCircle("c1") } returns Result.success(circle)
    coEvery { profiles.getProfile("caregiver-a") } returns Result.failure(ProfileReadError.Network)
    coEvery { profiles.getProfile("caregiver-b") } returns Result.success(null)
    every { media.observeApprovedMedia("c1") } returns flow { throw IllegalStateException("x") }
    every { appointments.zone() } throws IllegalStateException("no zone")

    val job = cacheIn(backgroundScope).load(user)
    job.join()

    assertFalse(job.isCancelled)
    coVerify(exactly = 1) { profiles.getProfile("caregiver-b") }
  }

  @Test
  fun load_aMediaListThatNeverAnswersIsLeftAfterTheWait() = runTest {
    coEvery { circles.getCircle("c1") } returns Result.success(circle)
    coEvery { profiles.getProfile(any()) } returns Result.success(null)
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
    coEvery { profiles.getProfile(any()) } returns Result.success(null)
    every { media.observeApprovedMedia("c1") } returns flowOf(emptyList())

    cacheIn(backgroundScope).load(user).join()

    coVerify(exactly = 0) { profiles.getProfile("") }
    coVerify(exactly = 2) { profiles.getProfile(any()) }
  }

  @Test
  fun load_appointmentsItCannotReadDontStopTheOtherReads() = runTest {
    coEvery { circles.getCircle("c1") } returns Result.success(circle)
    coEvery { profiles.getProfile(any()) } returns Result.success(null)
    every { media.observeApprovedMedia("c1") } returns flowOf(emptyList())
    coEvery { appointments.getOccurrences(any(), any(), any()) } returns
        Result.failure(AppointmentError.PermissionDenied())

    val job = cacheIn(backgroundScope).load(user)
    job.join()

    assertFalse(job.isCancelled)
    coVerify(exactly = 2) { profiles.getProfile(any()) }
    verify(exactly = 1) { media.observeApprovedMedia("c1") }
  }

  @Test
  fun load_cancelledReadsStopWithoutBeingLoggedAsFailures() = runTest {
    mockkStatic(Log::class)
    every { Log.w(any(), any<String>(), any()) } returns 0
    try {
      coEvery { circles.getCircle("c1") } returns Result.success(circle)
      coEvery { profiles.getProfile(any()) } returns Result.success(null)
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
