// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.helpers.Synced
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Tests the reads of [FirebaseAppointmentRepository]. The writes are in its own test. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirebaseAppointmentRepositoryReadTest {
  private val circleId = "circle-1"
  private val day = LocalDate.of(2026, 11, 17)

  // Written out: 17 November 2026 at 00:00 in Zurich, the zone the repository is given.
  private val dayStart = 1_794_870_000_000L
  private val dayEnd = dayStart + 24.hours.inWholeMilliseconds

  // The physio starts last but ends first, so sorting by end or by start gives different orders.
  private val checkUp =
      Appointment(
          id = "check-up",
          title = "Check-up",
          startAt = dayStart + 8.hours.inWholeMilliseconds,
          durationMinutes = 4 * 60,
          lastEndAt = dayStart + 12.hours.inWholeMilliseconds,
      )
  private val physio =
      Appointment(
          id = "physio",
          title = "Physio",
          startAt = dayStart + 10.hours.inWholeMilliseconds,
          durationMinutes = 45,
          lastEndAt = dayStart + 10.hours.inWholeMilliseconds + 45.minutes.inWholeMilliseconds,
      )

  // Started the day before and ends during the day, so it is part of it. Only its lastEndAt lets
  // the query find it.
  private val overnight =
      Appointment(
          id = "overnight",
          title = "Night care",
          startAt = dayStart - 1.hours.inWholeMilliseconds,
          durationMinutes = 2 * 60,
          lastEndAt = dayStart + 1.hours.inWholeMilliseconds,
      )

  // Every day at 09:00, from ten days before. Only its occurrence of the day is in the window.
  private val daily =
      Appointment(
          id = "daily",
          title = "Medication",
          startAt = dayStart - 10.days.inWholeMilliseconds + 9.hours.inWholeMilliseconds,
          durationMinutes = 30,
          recurrence = Recurrence(unit = RecurrenceUnit.DAY),
          lastEndAt = Long.MAX_VALUE,
      )
  private val dailyOfTheDay = daily.copy(startAt = dayStart + 9.hours.inWholeMilliseconds)

  private lateinit var firestore: FirebaseFirestore
  private lateinit var appointments: CollectionReference
  private lateinit var repository: FirebaseAppointmentRepository
  private val monitor = FakeConnectivityMonitor()

  @Before
  fun setUp() {
    firestore = mockk()
    appointments = mockk()
    val circles = mockk<CollectionReference>()
    val circleDocument = mockk<DocumentReference>()
    every { firestore.collection("careCircles") } returns circles
    every { circles.document(circleId) } returns circleDocument
    every { circleDocument.collection("appointments") } returns appointments

    repository =
        FirebaseAppointmentRepository(
            monitor,
            firestore,
            authRepository = mockk { every { currentUser } returns null },
            now = { 0L },
            phoneZone = { ZoneId.of("Europe/Zurich") },
        )
  }

  @Test
  fun observeOccurrencesListsTheDaySortedByStart() = runTest {
    val listener = stubWindowQuery()
    val lists = mutableListOf<List<Synced<Appointment>>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeOccurrences(circleId, day, days = 1).toList(lists)
    }

    // Firestore's order: by end. The physio was edited offline, so it isn't synced yet.
    listener.captured.onEvent(
        queryResult(
            document(overnight),
            document(physio, pending = true),
            unreadableDocument(),
            document(checkUp),
        ),
        null,
    )
    runCurrent()

    assertEquals(
        listOf(
            listOf(
                Synced(overnight, isSynced = true),
                Synced(checkUp, isSynced = true),
                Synced(physio, isSynced = false),
            )
        ),
        lists,
    )
  }

  @Test
  fun observeOccurrencesExpandsASeriesAndKeepsItsSyncFlag() = runTest {
    val listener = stubWindowQuery()
    val lists = mutableListOf<List<Synced<Appointment>>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeOccurrences(circleId, day, days = 1).toList(lists)
    }

    listener.captured.onEvent(queryResult(document(physio), document(daily, pending = true)), null)
    runCurrent()

    assertEquals(
        listOf(listOf(Synced(dailyOfTheDay, isSynced = false), Synced(physio, isSynced = true))),
        lists,
    )
  }

  @Test
  fun observeOccurrencesChecksItsInputAndEndsWithAnAppointmentError() = runTest {
    val invalidId = runCatching { repository.observeOccurrences("a/b", day, days = 1).collect() }
    assertEquals(AppointmentError.InvalidCircleId(), invalidId.exceptionOrNull())
    val noDay = runCatching { repository.observeOccurrences(circleId, day, days = 0) }
    assertTrue(noDay.exceptionOrNull() is IllegalArgumentException)
    verify(exactly = 0) { firestore.collection(any()) }

    val listener = stubWindowQuery()
    val denied =
        async(UnconfinedTestDispatcher(testScheduler)) {
          runCatching { repository.observeOccurrences(circleId, day, days = 1).collect() }
              .exceptionOrNull()
        }
    listener.captured.onEvent(
        null,
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED),
    )

    assertEquals(AppointmentError.PermissionDenied(), denied.await())
  }

  @Test
  fun getOccurrencesGivesTheServersAnswerSortedByStart() = runTest {
    val query = windowQuery()
    every { query.get(Source.DEFAULT) } returns
        Tasks.forResult(queryResult(document(physio), unreadableDocument(), document(checkUp)))

    val read = repository.getOccurrences(circleId, day, days = 1).getOrThrow()

    assertEquals(OccurrencesRead(listOf(checkUp, physio), isFromCache = false), read)
    verify(exactly = 0) { query.get(Source.CACHE) }
  }

  @Test
  fun getOccurrencesExpandsASeriesFromTheServer() = runTest {
    val query = windowQuery()
    every { query.get(Source.DEFAULT) } returns Tasks.forResult(queryResult(document(daily)))

    assertEquals(
        OccurrencesRead(listOf(dailyOfTheDay), isFromCache = false),
        repository.getOccurrences(circleId, day, days = 1).getOrThrow(),
    )
  }

  @Test
  fun occurrencesWithTheSameStartAreSortedById() = runTest {
    // The daily series and a one-off appointment both start at 09:00 on the day.
    val sameStart = physio.copy(id = "a-first", startAt = dailyOfTheDay.startAt)
    val listener = stubWindowQuery()
    val lists = mutableListOf<List<Synced<Appointment>>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observeOccurrences(circleId, day, days = 1).toList(lists)
    }
    listener.captured.onEvent(queryResult(document(daily), document(sameStart)), null)
    runCurrent()

    val expected = listOf(sameStart, dailyOfTheDay)
    assertEquals(listOf(expected.map { Synced(it, isSynced = true) }), lists)
    // The one-time read sorts the same way.
    val query = windowQuery()
    every { query.get(Source.DEFAULT) } returns
        Tasks.forResult(queryResult(document(daily), document(sameStart)))
    assertEquals(
        expected,
        repository.getOccurrences(circleId, day, days = 1).getOrThrow().occurrences,
    )
  }

  @Test
  fun getAppointmentGivesTheStoredSeriesOrNullWhenItIsMissing() = runTest {
    val stored = documentReference("daily")
    every { stored.get(Source.DEFAULT) } returns Tasks.forResult(document(daily))
    val missing = documentReference("gone")
    // A document that doesn't exist maps to null.
    every { missing.get(Source.DEFAULT) } returns Tasks.forResult(document(null))

    // The series itself, at its first start, not an occurrence.
    assertEquals(daily, repository.getAppointment(circleId, "daily").getOrThrow())
    assertNull(repository.getAppointment(circleId, "gone").getOrThrow())
  }

  @Test
  fun getAppointmentFailsOnADocumentThisVersionCantRead() = runTest {
    val stored = documentReference("daily")
    every { stored.get(Source.DEFAULT) } returns Tasks.forResult(unreadableDocument())

    // Not null: the appointment exists, so it must not look deleted.
    assertEquals(
        AppointmentError.Unreadable(),
        repository.getAppointment(circleId, "daily").exceptionOrNull(),
    )
  }

  @Test
  fun getAppointmentChecksItsIdsAndMapsAFailure() = runTest {
    assertEquals(
        AppointmentError.InvalidCircleId(),
        repository.getAppointment("a/b", "daily").exceptionOrNull(),
    )
    assertEquals(
        AppointmentError.InvalidAppointmentId(),
        repository.getAppointment(circleId, " ").exceptionOrNull(),
    )
    verify(exactly = 0) { firestore.collection(any()) }

    val denied = documentReference("daily")
    every { denied.get(Source.DEFAULT) } returns
        Tasks.forException(
            FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )
    assertEquals(
        AppointmentError.PermissionDenied(),
        repository.getAppointment(circleId, "daily").exceptionOrNull(),
    )

    every { denied.get(Source.DEFAULT) } returns Tasks.forCanceled()
    val stopped = runCatching { repository.getAppointment(circleId, "daily") }
    assertTrue(stopped.exceptionOrNull() is CancellationException)
  }

  @Test
  fun aServerTooSlowGivesTheCacheAfterFiveSeconds() = runTest {
    val query = windowQuery()
    // Never completes, like a server that doesn't answer
    every { query.get(Source.DEFAULT) } returns TaskCompletionSource<QuerySnapshot>().task
    every { query.get(Source.CACHE) } returns
        Tasks.forResult(queryResult(document(overnight), fromCache = true))

    val read = repository.getOccurrences(circleId, day, days = 1)

    assertEquals(OccurrencesRead(listOf(overnight), isFromCache = true), read.getOrThrow())
    // Written out: the repository waits 5 seconds for the server, then reads the cache
    assertEquals(5_000L, currentTime)
  }

  @Test
  fun aServerThatCantBeReachedGivesFirestoresCacheAnswerMarkedAsSuch() = runTest {
    // The monitor says online, but Firestore can't reach the server and answers from its cache
    val query = windowQuery()
    every { query.get(Source.DEFAULT) } returns
        Tasks.forResult(queryResult(document(physio), document(daily), fromCache = true))

    assertEquals(
        OccurrencesRead(listOf(dailyOfTheDay, physio), isFromCache = true),
        repository.getOccurrences(circleId, day, days = 1).getOrThrow(),
    )
    verify(exactly = 0) { query.get(Source.CACHE) }
  }

  @Test
  fun offlineReadsTheCacheAtOnceWithoutAskingTheServer() = runTest {
    monitor.isOnline.value = false
    val query = windowQuery()
    every { query.get(Source.CACHE) } returns
        Tasks.forResult(queryResult(document(physio), document(daily), fromCache = true))

    val read = repository.getOccurrences(circleId, day, days = 1).getOrThrow()

    assertEquals(OccurrencesRead(listOf(dailyOfTheDay, physio), isFromCache = true), read)
    verify(exactly = 0) { query.get(Source.DEFAULT) }
    // No wait for the server
    assertEquals(0L, currentTime)
  }

  @Test
  fun getAppointmentOfflineReadsOnlyThePhonesCopy() = runTest {
    monitor.isOnline.value = false
    val stored = documentReference("daily")
    every { stored.get(Source.CACHE) } returns Tasks.forResult(document(daily))

    assertEquals(daily, repository.getAppointment(circleId, "daily").getOrThrow())
    verify(exactly = 0) { stored.get(Source.DEFAULT) }
  }

  @Test
  fun aStoppedReadIsPassedOnAndNotReportedAsAFailure() = runTest {
    val query = windowQuery()
    every { query.get(Source.DEFAULT) } returns Tasks.forCanceled()

    val stopped = runCatching { repository.getOccurrences(circleId, day, days = 1) }

    assertTrue(stopped.exceptionOrNull() is CancellationException)
  }

  @Test
  fun getOccurrencesChecksItsInputAndReportsARefusalWithoutReadingTheCache() = runTest {
    assertEquals(
        AppointmentError.InvalidCircleId(),
        repository.getOccurrences("a/b", day, days = 1).exceptionOrNull(),
    )
    verify(exactly = 0) { firestore.collection(any()) }

    val query = windowQuery()
    every { query.get(Source.DEFAULT) } returns
        Tasks.forException(
            FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
        )

    val read = repository.getOccurrences(circleId, day, days = 1)

    assertEquals(AppointmentError.PermissionDenied(), read.exceptionOrNull())
    assertNull(read.getOrNull())
    verify(exactly = 0) { query.get(Source.CACHE) }
  }

  /**
   * Stubs the query of the day: `lastEndAt > dayStart` and `startAt < dayEnd`. Only that query is
   * stubbed, so both ends of the window must be sent to the server.
   *
   * @return the query of the day.
   */
  private fun windowQuery(): Query {
    val notOver = mockk<Query>()
    val ofTheDay = mockk<Query>()
    every { appointments.whereGreaterThan("lastEndAt", dayStart) } returns notOver
    every { notOver.whereLessThan("startAt", dayEnd) } returns ofTheDay
    return ofTheDay
  }

  /**
   * Stubs the query of the day, and its listener. Only the call with INCLUDE is stubbed, so the
   * sync flag must be asked for.
   *
   * @return the slot that receives the snapshot listener.
   */
  private fun stubWindowQuery(): CapturingSlot<EventListener<QuerySnapshot>> {
    val listener = slot<EventListener<QuerySnapshot>>()
    val query = windowQuery()
    every { query.addSnapshotListener(MetadataChanges.INCLUDE, capture(listener)) } returns
        mockk<ListenerRegistration>(relaxed = true)
    return listener
  }

  @Test
  fun getAppointment_mapsEveryFirestoreCodeAsBefore() = runTest {
    val document = documentReference("daily")
    for (code in FirebaseFirestoreException.Code.entries - FirebaseFirestoreException.Code.OK) {
      every { document.get(Source.DEFAULT) } returns
          Tasks.forException(FirebaseFirestoreException("failed", code))

      val error = repository.getAppointment(circleId, "daily").exceptionOrNull()

      // No network error: a read offline falls back on the cache before failing
      val expected =
          when (code) {
            FirebaseFirestoreException.Code.NOT_FOUND -> AppointmentError.NotFound::class
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                AppointmentError.PermissionDenied::class
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                AppointmentError.NotAuthenticated::class
            else -> AppointmentError.Unknown::class
          }
      assertEquals(code.name, expected, error?.let { it::class })
    }
  }

  /** @return the reference of the appointment [appointmentId], whose reads a test stubs. */
  private fun documentReference(appointmentId: String): DocumentReference {
    val reference = mockk<DocumentReference>()
    every { appointments.document(appointmentId) } returns reference
    return reference
  }

  /** @return a query answer holding [documents], from the phone's cache if [fromCache]. */
  private fun queryResult(
      vararg documents: DocumentSnapshot,
      fromCache: Boolean = false,
  ): QuerySnapshot = mockk {
    every { this@mockk.documents } returns documents.toList()
    every { metadata.isFromCache } returns fromCache
  }

  /**
   * @return a document holding [appointment], or one that doesn't exist for null, with a write not
   *   confirmed yet if [pending].
   */
  private fun document(appointment: Appointment?, pending: Boolean = false): DocumentSnapshot =
      mockk {
        every { toObject(Appointment::class.java) } returns appointment
        every { metadata.hasPendingWrites() } returns pending
      }

  /** @return a document this version of the app can't read, for example a field of a wrong type. */
  private fun unreadableDocument(): DocumentSnapshot =
      mockk(relaxed = true) {
        every { toObject(Appointment::class.java) } throws RuntimeException("Could not deserialize")
      }
}
