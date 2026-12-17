// Written by Neha Chakraborty and Claude Code
// Modified by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.helpers.WriteFailure
import com.github.se.amber.data.helpers.WriteKind
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.TestPlaces.LAUSANNE
import com.github.se.amber.model.user.Person
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.EventListener
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import io.mockk.CapturingSlot
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class FirebaseCareCircleRepositoryTest {
  private val circleId = "circle-456"
  private val circle =
      CareCircle(
          id = circleId,
          name = "Family",
          memberIds = listOf("caregiver-123"),
          createdBy = "caregiver-123",
          createdAt = 1_700_000_000_000L,
      )

  private lateinit var firestore: FirebaseFirestore
  private lateinit var circles: CollectionReference
  private lateinit var circleDocument: DocumentReference
  private lateinit var repository: FirebaseCareCircleRepository
  private val monitor = FakeConnectivityMonitor()

  @Before
  fun setUp() {
    firestore = mockk()
    circles = mockk()
    circleDocument = mockk()

    every { firestore.collection("careCircles") } returns circles
    every { circles.document(circleId) } returns circleDocument

    repository = FirebaseCareCircleRepository(monitor, firestore)
  }

  @Test
  fun getCircle_returnsStoredCircle() = runTest {
    stubSnapshot(circleSnapshot(circle))

    val result = repository.getCircle(circleId)

    assertEquals(circle, result.getOrThrow())
    verify(exactly = 1) { circles.document(circleId) }
  }

  @Test
  fun getCircle_offline_readsOnlyThePhonesCopy() = runTest {
    monitor.isOnline.value = false
    every { circleDocument.get(Source.CACHE) } returns Tasks.forResult(circleSnapshot(circle))

    assertEquals(circle, repository.getCircle(circleId).getOrThrow())
    verify(exactly = 0) { circleDocument.get(Source.DEFAULT) }
  }

  @Test
  fun getCircle_offline_aCircleNeverReadOnThisPhoneFailsAsNetwork() = runTest {
    monitor.isOnline.value = false
    every { circleDocument.get(Source.CACHE) } returns
        Tasks.forException(
            FirebaseFirestoreException(
                "not on the phone",
                FirebaseFirestoreException.Code.UNAVAILABLE,
            )
        )

    assertFailure<CareCircleError.Network>(repository.getCircle(circleId))
  }

  @Test
  fun getCircle_takesIdFromDocumentIdRatherThanStoredFields() = runTest {
    stubSnapshot(circleSnapshot(circle.copy(id = "")))

    val result = repository.getCircle(circleId)

    assertEquals(circleId, result.getOrThrow().id)
  }

  @Test
  fun getCircle_rejectsBlankIdBeforeAccessingFirestore() = runTest {
    val result = repository.getCircle("  ")

    assertFailure<CareCircleError.InvalidCircleId>(result)
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun getCircle_rejectsUntrimmedIdBeforeAccessingFirestore() = runTest {
    val result = repository.getCircle(" $circleId ")

    assertFailure<CareCircleError.InvalidCircleId>(result)
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun getCircle_rejectsIdWithSlashBeforeAccessingFirestore() = runTest {
    val result = repository.getCircle("$circleId/media/m1")

    assertFailure<CareCircleError.InvalidCircleId>(result)
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun getCircle_reportsMissingDocumentAsNotFound() = runTest {
    stubSnapshot(circleSnapshot(circle = null, exists = false))

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.NotFound>(result)
  }

  @Test
  fun getCircle_reportsNullMappedObjectAsNotFound() = runTest {
    stubSnapshot(circleSnapshot(circle = null))

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.NotFound>(result)
  }

  @Test
  fun getCircle_wrapsDecodingFailure() = runTest {
    val source = RuntimeException("Could not deserialize object")
    stubSnapshot(
        mockk {
          every { exists() } returns true
          every { toObject(CareCircle::class.java) } throws source
        }
    )

    val result = repository.getCircle(circleId)

    assertUnknownFailure(result, source)
  }

  @Test
  fun getCircle_rethrowsCancellationFromCancelledTask() = runTest {
    // A cancelled task, so the cancellation comes from await() rather than from get() itself.
    val cancelled =
        mockk<Task<DocumentSnapshot>> {
          every { isComplete } returns true
          every { isCanceled } returns true
          every { exception } returns null
        }
    every { circleDocument.get(Source.DEFAULT) } returns cancelled

    try {
      repository.getCircle(circleId)
      fail("Cancellation should be rethrown")
    } catch (_: CancellationException) {}
  }

  @Test
  fun getCircle_mapsNotFoundFirestoreFailure() = runTest {
    stubFailure(FirebaseFirestoreException("missing", FirebaseFirestoreException.Code.NOT_FOUND))

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.NotFound>(result)
  }

  @Test
  fun getCircle_mapsPermissionDeniedFirestoreFailure() = runTest {
    stubFailure(
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    )

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.PermissionDenied>(result)
  }

  @Test
  fun getCircle_mapsUnauthenticatedFirestoreFailure() = runTest {
    stubFailure(
        FirebaseFirestoreException("signed out", FirebaseFirestoreException.Code.UNAUTHENTICATED)
    )

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.NotAuthenticated>(result)
  }

  @Test
  fun getCircle_mapsUnavailableFirestoreFailureToNetwork() = runTest {
    stubFailure(FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE))

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.Network>(result)
  }

  @Test
  fun getCircle_mapsDeadlineExceededFirestoreFailureToNetwork() = runTest {
    stubFailure(
        FirebaseFirestoreException("timed out", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)
    )

    val result = repository.getCircle(circleId)

    assertFailure<CareCircleError.Network>(result)
  }

  @Test
  fun getCircle_wrapsUnexpectedFirestoreFailure() = runTest {
    val source = FirebaseFirestoreException("failed", FirebaseFirestoreException.Code.INTERNAL)
    stubFailure(source)

    val result = repository.getCircle(circleId)

    assertUnknownFailure(result, source)
  }

  @Test
  fun getCircle_wrapsUnexpectedFailure() = runTest {
    val source = IllegalStateException("failed")
    stubFailure(source)

    val result = repository.getCircle(circleId)

    assertUnknownFailure(result, source)
  }

  @Test
  fun addPerson_writesOneEntryUnderPeopleAndReturnsSavedPerson() = runTest {
    val personDocument = mockk<DocumentReference> { every { id } returns "person-789" }
    val writtenField = slot<FieldPath>()
    val writtenPerson = slot<Person>()
    every { circles.document() } returns personDocument
    every { circleDocument.update(capture(writtenField), capture(writtenPerson)) } returns
        Tasks.forResult(null)

    val result = repository.addPerson(circleId, Person(firstName = "Anne"))

    val savedPerson = result.getOrThrow()
    // Check that the targeted update happened
    assertEquals(FieldPath.of("people", "person-789"), writtenField.captured)
    assertEquals(savedPerson, writtenPerson.captured)
    assertEquals("person-789", savedPerson.id)

    // Check that circleDocument.set(...) was never called
    // It's indeed the case that would wipe the whole map if called
    verify(exactly = 0) { circleDocument.set(any()) }
    verify(exactly = 0) { circleDocument.set(any(), any()) }
  }

  @Test
  fun addPerson_trimsNamesAndClearsBlankNickname() = runTest {
    val writtenPerson = slot<Person>()
    stubPersonWrite(writtenPerson)

    val result =
        repository.addPerson(
            circleId,
            Person(firstName = "  Anne  ", lastName = "  Dupont  ", nickname = "  "),
        )

    assertEquals("Anne", result.getOrThrow().firstName)
    assertEquals("Dupont", writtenPerson.captured.lastName)
    assertNull(writtenPerson.captured.nickname)
  }

  @Test
  fun addPerson_trimsNonBlankNickname() = runTest {
    val writtenPerson = slot<Person>()
    stubPersonWrite(writtenPerson)

    val saved =
        repository
            .addPerson(
                circleId,
                Person(firstName = "Anne", nickname = " Nana "),
            )
            .getOrThrow()

    assertEquals("Nana", saved.nickname)
    assertEquals("Nana", writtenPerson.captured.nickname)
  }

  @Test
  fun addPerson_replacesCallerProvidedIdWithGeneratedId() = runTest {
    val writtenPerson = slot<Person>()
    stubPersonWrite(writtenPerson)

    val result = repository.addPerson(circleId, Person(id = "caller-id", firstName = "Anne"))

    assertEquals("person-789", result.getOrThrow().id)
    assertEquals("person-789", writtenPerson.captured.id)
  }

  @Test
  fun addPerson_rejectsBlankCircleIdBeforeAccessingFirestore() = runTest {
    assertFailure<CareCircleError.InvalidCircleId>(
        repository.addPerson("  ", Person(firstName = "Anne"))
    )
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun addPerson_rejectsUntrimmedCircleIdBeforeAccessingFirestore() = runTest {
    assertFailure<CareCircleError.InvalidCircleId>(
        repository.addPerson(" $circleId ", Person(firstName = "Anne"))
    )
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun addPerson_rejectsCircleIdWithSlashBeforeAccessingFirestore() = runTest {
    assertFailure<CareCircleError.InvalidCircleId>(
        repository.addPerson("$circleId/other", Person(firstName = "Anne"))
    )
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun addPerson_rejectsBlankFirstNameBeforeAccessingFirestore() = runTest {
    assertFailure<CareCircleError.InvalidPersonName>(
        repository.addPerson(circleId, Person(firstName = "  "))
    )
    verify(exactly = 0) { firestore.collection(any()) }
  }

  @Test
  fun addPerson_returnsTheSavedPersonWithoutWaitingForTheServer() = runTest {
    every { circles.document() } returns mockk { every { id } returns "person-789" }
    val denied =
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    // A server that never answers, as offline, and one that refuses later: the refusal is only
    // logged, since the phone already saved the person
    for (serverAnswer in listOf(TaskCompletionSource<Void>().task, Tasks.forException(denied))) {
      every { circleDocument.update(any<FieldPath>(), any()) } returns serverAnswer

      assertEquals(
          "person-789",
          repository.addPerson(circleId, Person(firstName = "Anne")).getOrThrow().id,
      )
    }
  }

  @Test
  fun addPerson_wrapsAFailureToStartTheWrite() = runTest {
    val source = IllegalStateException("Firestore was terminated")
    every { circles.document() } returns mockk { every { id } returns "person-789" }
    every { circleDocument.update(any<FieldPath>(), any()) } throws source

    val result = repository.addPerson(circleId, Person(firstName = "Anne"))

    assertFalse(result.isSuccess)
    val error = result.exceptionOrNull()
    assertTrue(error is CareCircleError.Unknown)
    assertSame(source, (error as CareCircleError.Unknown).source)
  }

  @Test
  fun getCircle_mapsEveryFirestoreCodeAsBefore() = runTest {
    for (code in FirebaseFirestoreException.Code.entries - FirebaseFirestoreException.Code.OK) {
      stubFailure(FirebaseFirestoreException("failed", code))

      val error = repository.getCircle(circleId).exceptionOrNull()

      val expected =
          when (code) {
            FirebaseFirestoreException.Code.NOT_FOUND -> CareCircleError.NotFound::class
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                CareCircleError.PermissionDenied::class
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                CareCircleError.NotAuthenticated::class
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> CareCircleError.Network::class
            else -> CareCircleError.Unknown::class
          }
      assertEquals(code.name, expected, error?.let { it::class })
    }
  }

  private fun stubPersonWrite(writtenPerson: CapturingSlot<Person>) {
    every { circles.document() } returns mockk { every { id } returns "person-789" }
    every { circleDocument.update(any<FieldPath>(), capture(writtenPerson)) } returns
        Tasks.forResult(null)
  }

  @Test
  fun addPlace_writesOneEntryUnderPlacesWithoutWaitingForTheServer() = runTest {
    val writtenField = slot<FieldPath>()
    val writtenPlace = slot<Place>()
    every { circles.document() } returns mockk { every { id } returns "place-1" }
    // The server never answers, as offline: the place must still be saved
    every { circleDocument.update(capture(writtenField), capture(writtenPlace)) } returns
        TaskCompletionSource<Void>().task

    val saved = repository.addPlace(circleId, home.copy(id = "caller-id", name = "  Home  "))

    assertEquals(home.copy(id = "place-1"), saved.getOrThrow())
    assertEquals(FieldPath.of("places", "place-1"), writtenField.captured)
    assertEquals(home.copy(id = "place-1"), writtenPlace.captured)
    verify(exactly = 0) { circleDocument.set(any()) }
  }

  @Test
  fun placeWrites_rejectInvalidInputWithoutWriting() = runTest {
    every { circles.document() } returns mockk { every { id } returns "place-1" }

    assertFailure<CareCircleError.InvalidCircleId>(repository.addPlace(" ", home))
    assertFailure<CareCircleError.InvalidCircleId>(repository.updatePlace("a/b", home))
    assertFailure<CareCircleError.InvalidCircleId>(repository.deletePlace("", home.id))
    assertFailure<CareCircleError.InvalidPlace>(
        repository.addPlace(circleId, home.copy(name = " "))
    )
    // A place known only by its name can't be walked to
    assertFailure<CareCircleError.InvalidPlace>(
        repository.updatePlace(circleId, home.copy(location = GeoLocation(placeName = "Home")))
    )
    assertFailure<CareCircleError.InvalidPlaceId>(
        repository.updatePlace(circleId, home.copy(id = ""))
    )
    assertFailure<CareCircleError.InvalidPlaceId>(repository.deletePlace(circleId, "a/b"))
    verify(exactly = 0) { circleDocument.update(any<FieldPath>(), any()) }
  }

  @Test
  fun updatePlace_writesThePlaceUnderItsOwnIdWithTrimmedName() = runTest {
    val writtenField = slot<FieldPath>()
    val writtenPlace = slot<Place>()
    every { circleDocument.update(capture(writtenField), capture(writtenPlace)) } returns
        TaskCompletionSource<Void>().task

    val saved = repository.updatePlace(circleId, home.copy(name = " My home "))

    assertEquals(home.copy(name = "My home"), saved.getOrThrow())
    assertEquals(FieldPath.of("places", home.id), writtenField.captured)
    assertEquals(saved.getOrThrow(), writtenPlace.captured)
  }

  @Test
  fun deletePlace_removesOneEntryWithoutWaitingForTheServer() = runTest {
    every { circleDocument.update(any<FieldPath>(), any()) } returns
        TaskCompletionSource<Void>().task

    assertTrue(repository.deletePlace(circleId, home.id).isSuccess)

    verify { circleDocument.update(FieldPath.of("places", home.id), FieldValue.delete()) }
  }

  @Test
  fun placeWrites_wrapAWriteThatCannotStart() = runTest {
    val source = IllegalStateException("Firestore was terminated")
    every { circleDocument.update(any<FieldPath>(), any()) } throws source

    val result = repository.deletePlace(circleId, home.id)

    assertSame(source, (result.exceptionOrNull() as CareCircleError.Unknown).source)
  }

  @Test
  fun placeWrites_reportARefusalTheServerSendsAfterReturning() = runTest {
    val failures = collectFailures()
    every { circles.document() } returns mockk { every { id } returns "place-1" }
    // Completes only when the test says so, like a write made offline
    val pending = TaskCompletionSource<Void>()
    every { circleDocument.update(any<FieldPath>(), any()) } returns pending.task

    assertTrue(repository.addPlace(circleId, home).isSuccess)
    assertEquals(emptyList<WriteFailure<CareCircleError>>(), failures)

    pending.setException(
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    )
    assertEquals(
        listOf(WriteFailure("place-1", WriteKind.ADD, CareCircleError.PermissionDenied)),
        failures,
    )
  }

  @Test
  fun placeWrites_reportEachRefusalWithItsKindEvenTwiceInARow() = runTest {
    val failures = collectFailures()
    every { circles.document() } returns mockk { every { id } returns "place-1" }
    every { circleDocument.update(any<FieldPath>(), any()) } returns
        Tasks.forException(
            FirebaseFirestoreException("gone", FirebaseFirestoreException.Code.NOT_FOUND)
        )

    repository.addPlace(circleId, home).getOrThrow()
    repository.updatePlace(circleId, home).getOrThrow()
    repository.deletePlace(circleId, home.id).getOrThrow()
    repository.deletePlace(circleId, home.id).getOrThrow()
    // A refusal that isn't from Firestore keeps its cause
    val source = IllegalStateException("failed")
    every { circleDocument.update(any<FieldPath>(), any()) } returns Tasks.forException(source)
    repository.deletePlace(circleId, home.id).getOrThrow()

    assertEquals(
        listOf(
            WriteFailure("place-1", WriteKind.ADD, CareCircleError.NotFound),
            WriteFailure(home.id, WriteKind.UPDATE, CareCircleError.NotFound),
            WriteFailure(home.id, WriteKind.DELETE, CareCircleError.NotFound),
            WriteFailure(home.id, WriteKind.DELETE, CareCircleError.NotFound),
            WriteFailure(home.id, WriteKind.DELETE, CareCircleError.Unknown(source)),
        ),
        failures,
    )
  }

  @Test
  fun observePlaces_emitsEachChangeWithIdsFromKeysAndStopsListening() = runTest {
    val listener = slot<EventListener<DocumentSnapshot>>()
    val registration = mockk<ListenerRegistration>(relaxed = true)
    every { circleDocument.addSnapshotListener(capture(listener)) } returns registration
    val emitted = mutableListOf<List<Place>>()
    val collecting =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
          repository.observePlaces(circleId).toList(emitted)
        }

    // Stored under "home" with a stale id field: the key wins
    listener.captured.onEvent(placesSnapshot(mapOf(home.id to home.copy(id = "stale"))), null)
    runCurrent()
    // Another field of the circle changed, such as a nickname: the same places aren't sent again
    listener.captured.onEvent(placesSnapshot(mapOf(home.id to home)), null)
    runCurrent()
    listener.captured.onEvent(placesSnapshot(emptyMap()), null)
    runCurrent()
    listener.captured.onEvent(placesSnapshot(mapOf(home.id to home)), null)
    runCurrent()
    // The circle no longer exists: no places
    listener.captured.onEvent(placesSnapshot(null), null)
    runCurrent()
    collecting.cancel()

    assertEquals(listOf(listOf(home), emptyList(), listOf(home), emptyList()), emitted)
    verify { registration.remove() }
  }

  @Test
  fun observePlaces_leavesOutAPlaceItCannotReadAndKeepsTheOthers() = runTest {
    val listener = slot<EventListener<DocumentSnapshot>>()
    every { circleDocument.addSnapshotListener(capture(listener)) } returns mockk(relaxed = true)
    val emitted = mutableListOf<List<Place>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.observePlaces(circleId).toList(emitted)
    }
    val work = home.copy(id = "work", name = "Work")
    val snapshot = placesSnapshot(mapOf(home.id to null, work.id to work))

    listener.captured.onEvent(snapshot, null)
    runCurrent()

    assertEquals(listOf(listOf(work)), emitted)
    // Only the places are read, so no other field of the circle can stop the list
    verify(exactly = 0) { snapshot.toObject(CareCircle::class.java) }
  }

  @Test
  fun observePlaces_endsWithCareCircleErrors() = runTest {
    val listener = slot<EventListener<DocumentSnapshot>>()
    every { circleDocument.addSnapshotListener(capture(listener)) } returns mockk(relaxed = true)

    // How the flow ends once the listener gets this event
    fun endingAfter(event: () -> Unit): Throwable? {
      var ending: Throwable? = null
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        ending = runCatching { repository.observePlaces(circleId).toList() }.exceptionOrNull()
      }
      event()
      runCurrent()
      return ending
    }

    val denied =
        FirebaseFirestoreException("denied", FirebaseFirestoreException.Code.PERMISSION_DENIED)
    assertSame(
        CareCircleError.PermissionDenied,
        endingAfter { listener.captured.onEvent(null, denied) },
    )
    // Offline, a circle this phone never read isn't a circle without places
    val neverRead =
        mockk<DocumentSnapshot> {
          every { exists() } returns false
          every { metadata.isFromCache } returns true
        }
    assertSame(
        CareCircleError.Network,
        endingAfter { listener.captured.onEvent(neverRead, null) },
    )
    assertSame(
        CareCircleError.InvalidCircleId,
        runCatching { repository.observePlaces(" ").toList() }.exceptionOrNull(),
    )
  }

  private val home = Place(id = "home", name = "Home", location = LAUSANNE)

  /**
   * A circle snapshot with [places] under their keys, or no circle when [places] is null. A null
   * place is one this version of the app can't read.
   */
  private fun placesSnapshot(places: Map<String, Place?>?): DocumentSnapshot {
    val snapshot = mockk<DocumentSnapshot>(relaxed = true)
    // Only the keys are read from the raw map, then each place on its own
    every { snapshot.get("places") } returns places?.mapValues { emptyMap<String, Any>() }
    places?.forEach { (placeId, place) ->
      val field = FieldPath.of("places", placeId)
      if (place == null) {
        every { snapshot.get(field, Place::class.java) } throws RuntimeException("bad place")
      } else {
        every { snapshot.get(field, Place::class.java) } returns place
      }
    }
    return snapshot
  }

  /** Collects [FirebaseCareCircleRepository.writeFailures] from now on, without delay. */
  private fun TestScope.collectFailures(): List<WriteFailure<CareCircleError>> {
    val failures = mutableListOf<WriteFailure<CareCircleError>>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      repository.writeFailures.toList(failures)
    }
    return failures
  }

  private inline fun <reified T : Throwable> assertFailure(result: Result<*>) {
    assertFalse(result.isSuccess)
    assertTrue(result.exceptionOrNull() is T)
  }

  private fun stubSnapshot(snapshot: DocumentSnapshot) {
    every { circleDocument.get(Source.DEFAULT) } returns Tasks.forResult(snapshot)
  }

  private fun stubFailure(error: Exception) {
    every { circleDocument.get(Source.DEFAULT) } returns Tasks.forException(error)
  }

  private fun circleSnapshot(circle: CareCircle?, exists: Boolean = true): DocumentSnapshot =
      mockk {
        every { this@mockk.exists() } returns exists
        every { id } returns circleId
        every { toObject(CareCircle::class.java) } returns circle
      }

  private fun assertUnknownFailure(result: Result<CareCircle>, source: Throwable) {
    assertFalse(result.isSuccess)
    val error = result.exceptionOrNull()
    assertTrue(error is CareCircleError.Unknown)
    assertSame(source, (error as CareCircleError.Unknown).source)
  }
}
