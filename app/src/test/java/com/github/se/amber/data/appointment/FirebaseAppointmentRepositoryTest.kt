// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.WriteFailure
import com.github.se.amber.data.WriteKind
import com.github.se.amber.data.authentication.SignedInUser
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.MAX_CANCELLED_STARTS
import com.github.se.amber.model.appointment.MAX_REMINDERS
import com.github.se.amber.model.appointment.MAX_UNTIL_AT
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.GeoLocation
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import io.mockk.verify
import java.time.ZoneOffset
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseAppointmentRepositoryTest {
  private val circleId = "circle-1"
  private val appointmentId = "appointment-1"
  private val uid = "caregiver-1"
  private val patientId = "patient-1"
  private val circle = CareCircle(id = circleId, patientId = patientId)
  private val now = 1_750_000_000_000L
  private val start = 1_800_000_000_000L

  // Written out from the 45 minutes of the fixture, so a wrong computation fails.
  private val end = start + 45.minutes.inWholeMilliseconds

  private val appointment =
      Appointment(
          id = appointmentId,
          title = "Physio",
          notes = "Bring the X-rays",
          startAt = start,
          durationMinutes = 45,
          location = GeoLocation(46.52, 6.57, "Clinic"),
          attendeeIds = listOf(uid),
      )

  // The first occurrence of a weekly series.
  private val occurrence = appointment.copy(recurrence = Recurrence())

  private lateinit var firestore: FirebaseFirestore
  private lateinit var auth: FirebaseAuth
  private lateinit var circles: CollectionReference
  private lateinit var document: DocumentReference
  private lateinit var repository: FirebaseAppointmentRepository

  @Before
  fun setUp() {
    firestore = mockk()
    auth = mockk()
    circles = mockk()
    document = mockk()
    val circleDocument = mockk<DocumentReference>()
    val appointments = mockk<CollectionReference>()

    every { firestore.collection("careCircles") } returns circles
    every { circles.document(circleId) } returns circleDocument
    every { circleDocument.collection("appointments") } returns appointments
    every { appointments.document(appointmentId) } returns document
    signIn(uid)
    stubWrites(Tasks.forResult(null))

    repository =
        FirebaseAppointmentRepository(
            FakeConnectivityMonitor(),
            firestore,
            SignedInUser { auth.currentUser?.uid },
            now = { now },
            phoneZone = { ZoneOffset.UTC },
        )
  }

  @Test
  fun newIdComesFromFirestoreWithoutWriting() {
    every { circles.document() } returns mockk { every { id } returns "generated-id" }

    assertEquals("generated-id", repository.newId())
    verifyNoWrite()
  }

  @Test
  fun addChecksItsInputInOrderBeforeWriting() = runTest {
    signIn(null)
    val invalid = appointment.copy(id = "a/b", title = "")

    // Each call has every problem left, so only the first one in the order is reported.
    val noPatient = circle.copy(patientId = "")
    assertError(
        AppointmentError.InvalidCircleId(),
        repository.addAppointment(noPatient.copy(id = ""), invalid),
    )
    assertError(AppointmentError.NoPatient(), repository.addAppointment(noPatient, invalid))
    assertError(
        AppointmentError.InvalidAppointmentId(),
        repository.addAppointment(circle, invalid),
    )
    assertError(
        AppointmentError.InvalidAppointment(AppointmentValidationError.BLANK_TITLE),
        repository.addAppointment(circle, invalid.copy(id = appointmentId)),
    )
    assertError(
        AppointmentError.NotAuthenticated(),
        repository.addAppointment(circle, appointment),
    )

    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun addWritesTheFieldsTheRepositorySetsAndReturnsWhatItWrote() = runTest {
    val written = slot<Any>()
    every { document.set(capture(written)) } returns Tasks.forResult(null)
    // The spaces are trimmed, and the caller's values for the other fields are ignored.
    val fromCaller =
        appointment.copy(
            title = "  Physio ",
            notes = " Bring the X-rays  ",
            createdBy = "someone-else",
            createdAt = 1L,
            updatedBy = "someone-else",
            updatedAt = 1L,
            lastEndAt = 2L,
            patientId = "someone-else",
        )

    val saved = repository.addAppointment(circle, fromCaller).getOrThrow()

    val expected =
        appointment.copy(
            patientId = patientId,
            createdBy = uid,
            createdAt = now,
            updatedBy = uid,
            updatedAt = now,
            lastEndAt = end,
        )
    assertEquals(expected, saved)
    assertEquals(expected, written.captured)
  }

  @Test
  fun aWriteReturnsBeforeTheServerAnswersAndALaterRefusalIsReported() = runTest {
    val failures = collectFailures()
    // This task completes only when the test says so, like a write made offline.
    val pending = TaskCompletionSource<Void>()
    every { document.set(any()) } returns pending.task

    assertEquals(appointmentId, repository.addAppointment(circle, appointment).getOrThrow().id)
    assertEquals(emptyList<WriteFailure<AppointmentError>>(), failures)

    pending.setException(firestoreError(FirebaseFirestoreException.Code.PERMISSION_DENIED))
    assertEquals(
        listOf(
            WriteFailure(
                appointmentId,
                WriteKind.ADD,
                AppointmentError.PermissionDenied(),
            )
        ),
        failures,
    )
  }

  @Test
  fun updateWritesOnlyTheEditableFieldsAndTheUpdateFields() = runTest {
    val written = slot<Map<String, Any>>()
    every { document.update(capture(written)) } returns Tasks.forResult(null)
    val stored =
        appointment.copy(
            patientId = patientId,
            createdBy = "creator",
            createdAt = 5L,
            updatedAt = 6L,
            lastEndAt = end,
        )
    val newStart = start + 2.hours.inWholeMilliseconds
    // Written out from the new start and the 90 minutes, so the end is computed again.
    val newEnd = newStart + 90.minutes.inWholeMilliseconds

    val saved =
        repository
            .updateAppointment(
                circleId,
                stored.copy(title = " Dentist ", startAt = newStart, durationMinutes = 90),
            )
            .getOrThrow()

    val expectedFields =
        mapOf(
            "title" to "Dentist",
            "notes" to appointment.notes,
            "startAt" to newStart,
            "durationMinutes" to 90,
            "recurrence" to null,
            "location" to appointment.location,
            "attendeeIds" to appointment.attendeeIds,
            "reminderMinutesBefore" to appointment.reminderMinutesBefore,
            "lastEndAt" to newEnd,
            "updatedBy" to uid,
            "updatedAt" to now,
        )
    assertEquals(expectedFields, written.captured)
    // The creator fields and the patient are not written, and the returned appointment keeps them.
    assertEquals(
        stored.copy(
            title = "Dentist",
            startAt = newStart,
            durationMinutes = 90,
            lastEndAt = newEnd,
            updatedBy = uid,
            updatedAt = now,
        ),
        saved,
    )
    verify(exactly = 0) { document.set(any()) }
  }

  @Test
  fun updateWritesNullToClearTheDurationAndTheLocation() = runTest {
    val written = slot<Map<String, Any>>()
    every { document.update(capture(written)) } returns Tasks.forResult(null)

    repository.updateAppointment(
        circleId,
        appointment.copy(durationMinutes = null, location = null),
    )

    assertTrue(written.captured.containsKey("durationMinutes"))
    assertEquals(null, written.captured["durationMinutes"])
    assertTrue(written.captured.containsKey("location"))
    assertEquals(null, written.captured["location"])
    // With no duration, the default of 60 minutes gives the end.
    assertEquals(start + 60.minutes.inWholeMilliseconds, written.captured["lastEndAt"])
  }

  @Test
  fun addAndUpdateWriteTheReminders() = runTest {
    val added = slot<Any>()
    val updated = slot<Map<String, Any>>()
    every { document.set(capture(added)) } returns Tasks.forResult(null)
    every { document.update(capture(updated)) } returns Tasks.forResult(null)

    repository.addAppointment(circle, appointment.copy(reminderMinutesBefore = listOf(60, 1440)))
    // An empty list is written as it is: it means no reminder, not the default.
    repository.updateAppointment(circleId, appointment.copy(reminderMinutesBefore = emptyList()))

    assertEquals(listOf(60, 1440), (added.captured as Appointment).reminderMinutesBefore)
    assertEquals(emptyList<Int>(), updated.captured["reminderMinutesBefore"])
  }

  @Test
  fun addAndUpdateWriteTheRecurrenceAndTheEndOfItsLastOccurrence() = runTest {
    val added = slot<Any>()
    val updated = slot<Map<String, Any>>()
    every { document.set(capture(added)) } returns Tasks.forResult(null)
    every { document.update(capture(updated)) } returns Tasks.forResult(null)
    val week = 7.days.inWholeMilliseconds
    // The last occurrence starts on untilAt, two weeks after the first, and lasts 45 minutes.
    val ending = Recurrence(unit = RecurrenceUnit.WEEK, untilAt = start + 2 * week)
    val endless = Recurrence(unit = RecurrenceUnit.DAY, every = 2, cancelledStarts = listOf(start))

    val saved = repository.addAppointment(circle, appointment.copy(recurrence = ending))
    repository.updateAppointment(circleId, appointment.copy(recurrence = endless))

    assertEquals(start + 2 * week + 45.minutes.inWholeMilliseconds, saved.getOrThrow().lastEndAt)
    // A series without a zone gets the phone's, here UTC.
    assertEquals(ending.copy(zoneId = "Z"), (added.captured as Appointment).recurrence)
    // Each field of the series is its own path. The cancelled starts are left alone, so a
    // cancellation made meanwhile on another phone is kept.
    assertEquals(
        mapOf(
            "recurrence.unit" to "DAY",
            "recurrence.every" to 2,
            "recurrence.untilAt" to null,
            "recurrence.zoneId" to "Z",
        ),
        updated.captured.filterKeys { it.startsWith("recurrence") },
    )
    assertEquals(Long.MAX_VALUE, updated.captured["lastEndAt"])
  }

  @Test
  fun aSeriesKeepsItsOwnZoneWhenSavedFromAnotherZone() = runTest {
    val added = slot<Any>()
    val updated = slot<Map<String, Any>>()
    every { document.set(capture(added)) } returns Tasks.forResult(null)
    every { document.update(capture(updated)) } returns Tasks.forResult(null)
    // Created in New York, saved here on a phone in UTC.
    val series = Recurrence(unit = RecurrenceUnit.WEEK, zoneId = "America/New_York")

    repository.addAppointment(circle, appointment.copy(recurrence = series))
    repository.updateAppointment(circleId, appointment.copy(recurrence = series))

    assertEquals(series, (added.captured as Appointment).recurrence)
    assertEquals("America/New_York", updated.captured["recurrence.zoneId"])
  }

  @Test
  fun anInvalidRecurrenceIsRefusedBeforeWriting() = runTest {
    val expected =
        AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_RECURRENCE)

    val invalid =
        listOf(
            Recurrence(every = 0),
            Recurrence(untilAt = start - 1),
            Recurrence(untilAt = MAX_UNTIL_AT + 1),
            Recurrence(cancelledStarts = List(MAX_CANCELLED_STARTS + 1) { it.toLong() }),
            Recurrence(zoneId = "Mars/Olympus"),
        )
    for (recurrence in invalid) {
      val invalid = appointment.copy(recurrence = recurrence)
      assertError(expected, repository.addAppointment(circle, invalid))
      assertError(expected, repository.updateAppointment(circleId, invalid))
    }
    verifyNoWrite()
  }

  @Test
  fun cancelOccurrenceAddsTheStartAndSetsTheUpdateFields() = runTest {
    val written = slot<Map<String, Any>>()
    every { document.update(capture(written)) } returns Tasks.forResult(null)
    val occurrenceStart = start + 7.days.inWholeMilliseconds
    val union = mockk<FieldValue>()
    mockkStatic(FieldValue::class)
    try {
      every { FieldValue.arrayUnion(occurrenceStart) } returns union

      val second = occurrence.copy(startAt = occurrenceStart)
      assertTrue(repository.cancelOccurrence(circleId, second).isSuccess)
    } finally {
      unmockkStatic(FieldValue::class)
    }

    // Only the cancelled starts of the recurrence change, so its other fields stay as stored.
    assertEquals(
        mapOf(
            "recurrence.cancelledStarts" to union,
            "updatedBy" to uid,
            "updatedAt" to now,
        ),
        written.captured,
    )
  }

  @Test
  fun cancelOccurrenceChecksItsInputLikeDelete() = runTest {
    assertError(
        AppointmentError.InvalidCircleId(),
        repository.cancelOccurrence("a/b", occurrence),
    )
    assertError(
        AppointmentError.InvalidAppointmentId(),
        repository.cancelOccurrence(circleId, occurrence.copy(id = "")),
    )
    signIn(null)
    assertError(
        AppointmentError.NotAuthenticated(),
        repository.cancelOccurrence(circleId, occurrence),
    )

    verifyNoWrite()
  }

  @Test
  fun anAppointmentThatDoesNotRepeatIsNeverCancelled() = runTest {
    // Writing it would turn the appointment into a weekly series on this phone until the server
    // refuses it, so it throws before anything is written.
    val thrown = runCatching { repository.cancelOccurrence(circleId, appointment) }

    assertTrue(thrown.exceptionOrNull() is IllegalArgumentException)

    verifyNoWrite()
  }

  @Test
  fun aFullSeriesTakesNoNewCancellation() = runTest {
    val full = List(MAX_CANCELLED_STARTS) { start + it }
    val fullSeries = occurrence.copy(recurrence = Recurrence(cancelledStarts = full))

    assertError(
        AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_RECURRENCE),
        repository.cancelOccurrence(circleId, fullSeries.copy(startAt = start - 1)),
    )
    verifyNoWrite()

    // A start already cancelled adds nothing, so it is still accepted.
    assertTrue(repository.cancelOccurrence(circleId, fullSeries).isSuccess)
  }

  @Test
  fun aCircleWithoutPatientGetsNoAppointment() = runTest {
    val result = repository.addAppointment(circle.copy(patientId = ""), appointment)

    assertError(AppointmentError.NoPatient(), result)
    verifyNoWrite()
  }

  @Test
  fun invalidRemindersAreRefusedBeforeWriting() = runTest {
    val tooMany = appointment.copy(reminderMinutesBefore = List(MAX_REMINDERS + 1) { it })
    val expected = AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_REMINDERS)

    assertError(expected, repository.addAppointment(circle, tooMany))
    assertError(expected, repository.updateAppointment(circleId, tooMany))

    verifyNoWrite()
  }

  @Test
  fun updateChecksItsInputLikeAdd() = runTest {
    assertError(
        AppointmentError.InvalidCircleId(),
        repository.updateAppointment("", appointment),
    )
    assertError(
        AppointmentError.InvalidAppointmentId(),
        repository.updateAppointment(circleId, appointment.copy(id = "a/b")),
    )
    assertError(
        AppointmentError.InvalidAppointment(AppointmentValidationError.BLANK_TITLE),
        repository.updateAppointment(circleId, appointment.copy(title = "")),
    )
    signIn(null)
    assertError(
        AppointmentError.NotAuthenticated(),
        repository.updateAppointment(circleId, appointment),
    )

    verifyNoWrite()
  }

  @Test
  fun deleteChecksItsInputThenDeletesTheRightDocument() = runTest {
    assertError(
        AppointmentError.InvalidCircleId(),
        repository.deleteAppointment("a/b", appointmentId),
    )
    assertError(
        AppointmentError.InvalidAppointmentId(),
        repository.deleteAppointment(circleId, " "),
    )
    signIn(null)
    assertError(
        AppointmentError.NotAuthenticated(),
        repository.deleteAppointment(circleId, appointmentId),
    )
    verifyNoWrite()

    signIn(uid)
    assertTrue(repository.deleteAppointment(circleId, appointmentId).isSuccess)
    verify(exactly = 1) { document.delete() }
  }

  @Test
  fun eachRefusedWriteIsReportedWithItsKind() = runTest {
    val failures = collectFailures()
    stubWrites(Tasks.forException(firestoreError(FirebaseFirestoreException.Code.NOT_FOUND)))

    repository.addAppointment(circle, appointment).getOrThrow()
    repository.updateAppointment(circleId, appointment).getOrThrow()
    repository.cancelOccurrence(circleId, occurrence).getOrThrow()
    repository.deleteAppointment(circleId, appointmentId).getOrThrow()

    // A cancellation is an update of the series.
    assertEquals(
        listOf(
                WriteKind.ADD,
                WriteKind.UPDATE,
                WriteKind.UPDATE,
                WriteKind.DELETE,
            )
            .map { WriteFailure(appointmentId, it, AppointmentError.NotFound()) },
        failures,
    )
  }

  @Test
  fun theSameRefusalTwiceInARowIsReportedTwice() = runTest {
    val failures = collectFailures()
    stubWrites(Tasks.forException(firestoreError(FirebaseFirestoreException.Code.NOT_FOUND)))

    repository.deleteAppointment(circleId, appointmentId).getOrThrow()
    repository.deleteAppointment(circleId, appointmentId).getOrThrow()

    val refusal = WriteFailure(appointmentId, WriteKind.DELETE, AppointmentError.NotFound())
    assertEquals(listOf(refusal, refusal), failures)
  }

  @Test
  fun aSlowCollectorStillGetsABurstOfRefusals() = runTest {
    // Unlike collectFailures(), this collector only runs when the test lets it, so the
    // refusals wait in the buffer meanwhile.
    val failures = mutableListOf<WriteFailure<AppointmentError>>()
    backgroundScope.launch(StandardTestDispatcher(testScheduler)) {
      repository.writeFailures.toList(failures)
    }
    testScheduler.runCurrent()
    stubWrites(Tasks.forException(firestoreError(FirebaseFirestoreException.Code.NOT_FOUND)))

    repository.addAppointment(circle, appointment).getOrThrow()
    repository.updateAppointment(circleId, appointment).getOrThrow()
    repository.deleteAppointment(circleId, appointmentId).getOrThrow()
    testScheduler.runCurrent()

    assertEquals(
        listOf(WriteKind.ADD, WriteKind.UPDATE, WriteKind.DELETE),
        failures.map { it.write },
    )
  }

  @Test
  fun serverErrorsAreMappedToAppointmentErrors() = runTest {
    val failures = collectFailures()
    val unavailable = firestoreError(FirebaseFirestoreException.Code.UNAVAILABLE)
    val unexpected = IllegalStateException("boom")
    val cases =
        listOf(
            firestoreError(FirebaseFirestoreException.Code.PERMISSION_DENIED) to
                AppointmentError.PermissionDenied(),
            firestoreError(FirebaseFirestoreException.Code.NOT_FOUND) to
                AppointmentError.NotFound(),
            firestoreError(FirebaseFirestoreException.Code.UNAUTHENTICATED) to
                AppointmentError.NotAuthenticated(),
            // Firestore retries a write while offline, so this one is not a network error.
            unavailable to AppointmentError.Unknown(unavailable),
            unexpected to AppointmentError.Unknown(unexpected),
        )

    for ((error, _) in cases) {
      every { document.delete() } returns Tasks.forException(error)
      repository.deleteAppointment(circleId, appointmentId)
    }

    assertEquals(cases.map { it.second }, failures.map { it.error })
  }

  @Test
  fun aSuccessfulWriteReportsNothing() = runTest {
    val failures = collectFailures()

    repository.addAppointment(circle, appointment).getOrThrow()
    repository.updateAppointment(circleId, appointment).getOrThrow()
    repository.deleteAppointment(circleId, appointmentId).getOrThrow()

    assertEquals(emptyList<WriteFailure<AppointmentError>>(), failures)
  }

  @Test
  fun aFailureNobodyCollectsIsNotReplayed() = runTest {
    every { document.delete() } returns
        Tasks.forException(firestoreError(FirebaseFirestoreException.Code.NOT_FOUND))
    repository.deleteAppointment(circleId, appointmentId).getOrThrow()

    val failures = collectFailures()

    assertEquals(emptyList<WriteFailure<AppointmentError>>(), failures)
  }

  @Test
  fun hasUnsyncedWritesIsTrueWhenTheWritesAreNotSentInTime() = runTest {
    // Never completes, like a write waiting offline
    every { firestore.waitForPendingWrites() } returns TaskCompletionSource<Void>().task

    assertTrue(repository.hasUnsyncedWrites())
    // Written out: the repository waits 2 seconds, then gives up
    assertEquals(2_000L, currentTime)

    // The wait fails when the signed-in user changes, so nothing confirms the writes were sent
    every { firestore.waitForPendingWrites() } returns
        Tasks.forException(firestoreError(FirebaseFirestoreException.Code.ABORTED))
    assertTrue(repository.hasUnsyncedWrites())
  }

  @Test
  fun hasUnsyncedWritesIsFalseOnceTheServerHasEveryWrite() = runTest {
    every { firestore.waitForPendingWrites() } returns Tasks.forResult(null)

    assertFalse(repository.hasUnsyncedWrites())
  }

  @Test
  fun aWriteThatCannotStartFailsTheCall() = runTest {
    val source = IllegalArgumentException("Unsupported field value")
    every { document.set(any()) } throws source

    assertError(AppointmentError.Unknown(source), repository.addAppointment(circle, appointment))
  }

  @Test
  fun anUpdateThatCannotStartFailsTheCall() = runTest {
    val source = IllegalArgumentException("Unsupported field value")
    every { document.update(any<Map<String, Any>>()) } throws source

    assertError(
        AppointmentError.Unknown(source),
        repository.updateAppointment(circleId, appointment),
    )
  }

  @Test
  fun cancellationIsRethrown() = runTest {
    every { document.delete() } throws CancellationException("cancelled")

    val thrown = runCatching { repository.deleteAppointment(circleId, appointmentId) }

    assertTrue(thrown.exceptionOrNull() is CancellationException)

    every { firestore.waitForPendingWrites() } throws CancellationException("cancelled")
    val waiting = runCatching { repository.hasUnsyncedWrites() }
    assertTrue(waiting.exceptionOrNull() is CancellationException)
  }

  /** Collects [FirebaseAppointmentRepository.writeFailures] from now on, without delay. */
  private fun TestScope.collectFailures(): List<WriteFailure<AppointmentError>> {
    val failures = mutableListOf<WriteFailure<AppointmentError>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.writeFailures.toList(failures)
    }
    return failures
  }

  /** Makes [uid] the signed-in user, or signs out with null. */
  private fun signIn(uid: String?) {
    every { auth.currentUser } returns
        uid?.let { id -> mockk<FirebaseUser> { every { this@mockk.uid } returns id } }
  }

  /** Makes every write of the appointment document return [task]. */
  private fun stubWrites(task: Task<Void>) {
    every { document.set(any()) } returns task
    every { document.update(any<Map<String, Any>>()) } returns task
    every { document.delete() } returns task
  }

  /** Checks that the appointment document was neither set, updated nor deleted. */
  private fun verifyNoWrite() {
    verify(exactly = 0) { document.set(any()) }
    verify(exactly = 0) { document.update(any<Map<String, Any>>()) }
    verify(exactly = 0) { document.delete() }
  }

  /** @return a Firestore failure with [code], as the server would send it. */
  private fun firestoreError(code: FirebaseFirestoreException.Code) =
      FirebaseFirestoreException(code.name, code)

  /** Checks that [result] failed with [expected], compared by subtype and fields. */
  private fun assertError(expected: AppointmentError, result: Result<*>) {
    assertEquals(expected, result.exceptionOrNull())
  }
}
