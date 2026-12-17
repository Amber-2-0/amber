// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.helpers.Synced
import com.github.se.amber.data.helpers.WriteFailure
import com.github.se.amber.data.helpers.WriteKind
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.MAX_CANCELLED_STARTS
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.circle.CareCircle
import java.time.LocalDate
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FakeAppointmentRepositoryTest {
  private val repository = FakeAppointmentRepository()

  // add() copies the circle's patient into each appointment. The tests' appointments already hold
  // "pat", so they can be compared with what was saved.
  private val circle = CareCircle(id = "circle", patientId = "pat")
  private val otherCircle = CareCircle(id = "other circle", patientId = "pat")

  // A weekly series at 10:00 UTC, from the week before 17 November 2026.
  private val tenOClock = 1_794_873_600_000L + 10.hours.inWholeMilliseconds
  private val weekly =
      Appointment(
          id = "weekly",
          title = "Physio",
          startAt = tenOClock - 7.days.inWholeMilliseconds,
          recurrence = Recurrence(),
          patientId = "pat",
      )

  // The occurrence of the weekly series on 17 November.
  private val occurrence = weekly.copy(startAt = tenOClock)

  // The day the reads look at.
  private val day = LocalDate.of(2026, 11, 17)

  @Test
  fun writesChangeTheSavedAppointments() = runTest {
    val first = Appointment(id = repository.newId(), title = "Physio", patientId = "pat")
    val second = Appointment(id = repository.newId(), title = "Dentist", patientId = "pat")
    assertNotEquals(first.id, second.id)

    repository.addAppointment(circle, first)
    repository.addAppointment(circle, second)
    repository.updateAppointment("circle", first.copy(title = "Physio at 10"))
    repository.deleteAppointment("circle", second.id)

    assertEquals(listOf(first.copy(title = "Physio at 10")), repository.appointmentsOf("circle"))
    assertEquals(emptyList<Appointment>(), repository.appointmentsOf("other circle"))
  }

  @Test
  fun addCopiesThePatientOfTheCircle() = runTest {
    // The caller's value is ignored, like in the real repository.
    val fromCaller = Appointment(id = "a1", title = "Physio", patientId = "someone")

    val saved = repository.addAppointment(circle, fromCaller).getOrThrow()

    assertEquals("pat", saved.patientId)
    assertEquals(listOf(saved), repository.appointmentsOf("circle"))
  }

  @Test
  fun aCircleWithoutPatientGetsNoAppointment() = runTest {
    val result = repository.addAppointment(circle.copy(patientId = ""), Appointment(id = "a1"))

    assertEquals(AppointmentError.NoPatient(), result.exceptionOrNull())
    assertEquals(emptyList<Appointment>(), repository.appointmentsOf("circle"))
  }

  @Test
  fun observeOccurrencesListsTheDayAndFollowsTheChanges() = runTest {
    // Written out: 17 November 2026 at 00:00 UTC, the fake's default zone.
    val dayStart = 1_794_873_600_000L
    val hour = 1.hours.inWholeMilliseconds
    // No duration, so each one lasts the default 60 minutes.
    val acrossMidnight =
        Appointment(
            id = "a1",
            title = "Night care",
            startAt = dayStart - hour / 2,
            patientId = "pat",
        )
    val yesterday =
        Appointment(id = "a2", title = "Dentist", startAt = dayStart - 2 * hour, patientId = "pat")
    val later =
        Appointment(id = "a3", title = "Physio", startAt = dayStart + 10 * hour, patientId = "pat")
    val tomorrow =
        Appointment(
            id = "a4",
            title = "Hairdresser",
            startAt = dayStart + 24 * hour,
            patientId = "pat",
        )
    for (appointment in listOf(later, yesterday, tomorrow, acrossMidnight)) {
      repository.addAppointment(circle, appointment)
    }
    val lists = mutableListOf<List<Synced<Appointment>>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeOccurrences("circle", LocalDate.of(2026, 11, 17), days = 1).toList(lists)
    }

    // A change in another circle doesn't make this list emit again.
    repository.addAppointment(otherCircle, later)
    repository.deleteAppointment("circle", later.id)
    runCurrent()

    assertEquals(
        listOf(listOf(acrossMidnight, later), listOf(acrossMidnight)).map { list ->
          list.map { Synced(it, isSynced = true) }
        },
        lists,
    )
  }

  @Test
  fun theReadsGiveTheOccurrencesAndGetAppointmentTheSeries() = runTest {
    repository.addAppointment(circle, weekly)
    repository.readFromCache = true

    assertEquals(
        OccurrencesRead(listOf(occurrence), isFromCache = true),
        repository.getOccurrences("circle", day, days = 1).getOrThrow(),
    )
    assertEquals(weekly, repository.getAppointment("circle", "weekly").getOrThrow())
    assertNull(repository.getAppointment("circle", "missing").getOrThrow())

    // A cancelled occurrence is left out of the reads.
    repository.cancelOccurrence("circle", occurrence)
    assertEquals(
        emptyList<Appointment>(),
        repository.getOccurrences("circle", day, days = 1).getOrThrow().occurrences,
    )

    val error = AppointmentError.PermissionDenied()
    repository.readFailWith = error
    assertSame(error, repository.getOccurrences("circle", day, days = 1).exceptionOrNull())
    assertSame(error, repository.getAppointment("circle", "weekly").exceptionOrNull())
  }

  @Test
  fun observeOccurrencesRefusesAnEmptyWindowOnTheCall() {
    // Like the real repository: on the call, not when the flow is collected.
    assertThrows(IllegalArgumentException::class.java) {
      repository.observeOccurrences("circle", day, days = 0)
    }
  }

  @Test
  fun cancelOccurrenceAddsTheStartOnce() = runTest {
    repository.addAppointment(circle, weekly)

    repository.cancelOccurrence("circle", occurrence).getOrThrow()
    repository.cancelOccurrence("circle", occurrence).getOrThrow()

    assertEquals(
        listOf(tenOClock),
        repository.appointmentsOf("circle").single().recurrence?.cancelledStarts,
    )
  }

  @Test
  fun aCancellationTheServerWouldRefuseIsReportedAndSavesNothing() = runTest {
    val failures = collectFailures()
    val oneOff = Appointment(id = "once", title = "Dentist", startAt = tenOClock, patientId = "pat")
    repository.addAppointment(circle, oneOff)

    repository.cancelOccurrence("circle", occurrence.copy(id = "missing")).getOrThrow()
    // A stale occurrence of an appointment since saved without a recurrence.
    repository.cancelOccurrence("circle", occurrence.copy(id = "once")).getOrThrow()

    assertEquals(listOf(oneOff), repository.appointmentsOf("circle"))
    assertEquals(
        listOf(
            WriteFailure(
                "missing",
                WriteKind.UPDATE,
                AppointmentError.NotFound(),
            ),
            WriteFailure(
                "once",
                WriteKind.UPDATE,
                AppointmentError.PermissionDenied(),
            ),
        ),
        failures,
    )
  }

  @Test
  fun cancelOccurrenceRefusesAOneOffAndAFullSeriesBeforeSaving() = runTest {
    val oneOff = weekly.copy(recurrence = null)
    val full = Recurrence(cancelledStarts = List(MAX_CANCELLED_STARTS) { it.toLong() })
    repository.addAppointment(circle, weekly)

    val thrown = runCatching { repository.cancelOccurrence("circle", oneOff) }
    val refused = repository.cancelOccurrence("circle", occurrence.copy(recurrence = full))

    assertTrue(thrown.exceptionOrNull() is IllegalArgumentException)
    assertEquals(
        AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_RECURRENCE),
        refused.exceptionOrNull(),
    )
    assertEquals(listOf(weekly), repository.appointmentsOf("circle"))
  }

  @Test
  fun anUpdateKeepsTheSavedCancelledStarts() = runTest {
    repository.addAppointment(circle, weekly)
    repository.cancelOccurrence("circle", occurrence)

    // The editor read the series before the cancellation.
    repository.updateAppointment("circle", weekly.copy(title = "Physio at 11"))

    assertEquals(
        weekly.copy(
            title = "Physio at 11",
            recurrence = Recurrence(cancelledStarts = listOf(tenOClock)),
        ),
        repository.appointmentsOf("circle").single(),
    )
  }

  @Test
  fun anUpdateOfAMissingAppointmentIsReportedAndSavesNothing() = runTest {
    val failures = collectFailures()

    val result = repository.updateAppointment("circle", Appointment(id = "a1", title = "Physio"))

    assertEquals("a1", result.getOrThrow().id)
    assertEquals(emptyList<Appointment>(), repository.appointmentsOf("circle"))
    assertEquals(
        listOf(WriteFailure("a1", WriteKind.UPDATE, AppointmentError.NotFound())),
        failures,
    )
  }

  @Test
  fun failWithMakesEveryWriteFailWithoutSaving() = runTest {
    val error = AppointmentError.PermissionDenied()
    repository.failWith = error

    // assertSame: the errors are equal by type, so assertEquals would accept a new instance.
    val appointment = Appointment(id = "a1", title = "Physio")
    assertSame(error, repository.addAppointment(circle, appointment).exceptionOrNull())
    assertSame(error, repository.updateAppointment("circle", appointment).exceptionOrNull())
    assertSame(error, repository.deleteAppointment("circle", "a1").exceptionOrNull())
    assertSame(error, repository.cancelOccurrence("circle", occurrence).exceptionOrNull())
    assertEquals(emptyList<Appointment>(), repository.appointmentsOf("circle"))
  }

  @Test
  fun anEmittedFailureReachesTheCollectors() = runTest {
    val failures = collectFailures()
    val failure = WriteFailure("a1", WriteKind.DELETE, AppointmentError.PermissionDenied())

    repository.emitWriteFailure(failure)

    assertEquals(listOf(failure), failures)
  }

  /** Collects [FakeAppointmentRepository.writeFailures] from now on, without delay. */
  private fun TestScope.collectFailures(): List<WriteFailure<AppointmentError>> {
    val failures = mutableListOf<WriteFailure<AppointmentError>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.writeFailures.toList(failures)
    }
    return failures
  }
}
