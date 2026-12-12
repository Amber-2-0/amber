// Written by Neha Chakraborty and Claude Code
// Modified by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import android.util.Log
import com.github.se.amber.data.FirebaseFailure
import com.github.se.amber.data.OfflineWrites
import com.github.se.amber.data.WriteFailure
import com.github.se.amber.data.WriteKind
import com.github.se.amber.data.careCircle
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.read
import com.github.se.amber.data.failure
import com.github.se.amber.data.isValidDocumentId
import com.github.se.amber.data.mapFailure
import com.github.se.amber.data.newId
import com.github.se.amber.data.observeSnapshots
import com.github.se.amber.data.resultOf
import com.github.se.amber.data.startWithoutWaiting
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.user.Person
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Firebase-backed implementation of [CareCircleRepository] and [SavedPlacesRepository].
 *
 * @param connectivityMonitor when it says offline, [getCircle] reads the phone's copy only, so it
 *   answers at once (see [read]).
 */
class FirebaseCareCircleRepository(
    private val connectivityMonitor: ConnectivityMonitor,
    private val firestore: FirebaseFirestore,
) : CareCircleRepository, SavedPlacesRepository {

  private val placeWrites = OfflineWrites<WriteFailure<CareCircleError>>()

  override val writeFailures: Flow<WriteFailure<CareCircleError>> = placeWrites.refusals

  override fun newId(): String = firestore.newId()

  override suspend fun getCircle(circleId: String): Result<CareCircle> {
    if (!isValidDocumentId(circleId)) {
      return Result.failure(CareCircleError.InvalidCircleId)
    }

    return circleCall {
      val snapshot = circleDocument(circleId).read(connectivityMonitor)
      val circle =
          snapshot.takeIf { it.exists() }?.toObject(CareCircle::class.java)
              ?: return@circleCall Result.failure(CareCircleError.NotFound)

      Result.success(circle.copy(id = snapshot.id))
    }
  }

  override suspend fun addPerson(circleId: String, person: Person): Result<Person> {
    if (!isValidDocumentId(circleId)) {
      return Result.failure(CareCircleError.InvalidCircleId)
    }

    if (!person.hasValidName()) {
      return Result.failure(CareCircleError.InvalidPersonName)
    }

    return circleCall {
      val personId = firestore.newId()
      val savedPerson =
          person.copy(
              id = personId,
              firstName = person.firstName.trim(),
              lastName = person.lastName.trim(),
              nickname = person.nickname?.trim()?.takeIf { it.isNotEmpty() },
          )

      // Writes one entry to CareCircle.people, without waiting for the server (see addPlace)
      startWithoutWaiting({
        circleDocument(circleId).update(FieldPath.of(PEOPLE_FIELD, personId), savedPerson)
      }) { error ->
        Log.e(TAG, "The server refused the person $personId", error)
      }
      Result.success(savedPerson)
    }
  }

  override fun observePlaces(circleId: String): Flow<List<Place>> {
    if (!isValidDocumentId(circleId)) {
      return flow { throw CareCircleError.InvalidCircleId }
    }

    return circleDocument(circleId)
        .observeSnapshots()
        .map { snapshot ->
          // Offline, a circle never read on this phone isn't a circle without places
          if (snapshot.isMissingFromCache()) throw CareCircleError.Network
          snapshot.readPlaces()
        }
        // The listener is on the whole circle: a nickname change sends the same places again
        .distinctUntilChanged()
        .conflate()
        .catch { error -> throw if (error is Exception) error.toCareCircleError() else error }
  }

  /** True when the phone has never seen this document and couldn't ask the server. */
  private fun DocumentSnapshot.isMissingFromCache(): Boolean = !exists() && metadata.isFromCache

  /**
   * Reads only CareCircle.places, one place at a time, so another field of the circle or one
   * unreadable place can't stop the list. A place this version of the app can't read is logged and
   * left out. The key is the place's id, even if the stored id field differs.
   */
  private fun DocumentSnapshot.readPlaces(): List<Place> =
      (get(PLACES_FIELD) as? Map<*, *>).orEmpty().keys.filterIsInstance<String>().mapNotNull {
          placeId ->
        try {
          get(FieldPath.of(PLACES_FIELD, placeId), Place::class.java)?.copy(id = placeId)
        } catch (exception: RuntimeException) {
          Log.w(TAG, "Couldn't read place $placeId of ${reference.path}", exception)
          null
        }
      }

  override suspend fun addPlace(circleId: String, place: Place): Result<Place> {
    if (!isValidDocumentId(circleId)) {
      return Result.failure(CareCircleError.InvalidCircleId)
    }
    return circleCall {
      writePlace(
          circleId,
          place.copy(id = firestore.newId()),
          WriteKind.ADD,
      )
    }
  }

  override suspend fun updatePlace(circleId: String, place: Place): Result<Place> {
    if (!isValidDocumentId(circleId)) {
      return Result.failure(CareCircleError.InvalidCircleId)
    }
    if (!isValidDocumentId(place.id)) {
      return Result.failure(CareCircleError.InvalidPlaceId)
    }
    return circleCall { writePlace(circleId, place, WriteKind.UPDATE) }
  }

  override suspend fun deletePlace(circleId: String, placeId: String): Result<Unit> {
    if (!isValidDocumentId(circleId)) {
      return Result.failure(CareCircleError.InvalidCircleId)
    }
    if (!isValidDocumentId(placeId)) {
      return Result.failure(CareCircleError.InvalidPlaceId)
    }
    return circleCall {
      startPlaceWrite(placeId, WriteKind.DELETE) {
        circleDocument(circleId).update(FieldPath.of(PLACES_FIELD, placeId), FieldValue.delete())
      }
      Result.success(Unit)
    }
  }

  /** Writes one entry of CareCircle.places, without waiting for the server (see [addPlace]). */
  private fun writePlace(circleId: String, place: Place, write: WriteKind): Result<Place> {
    if (!place.isValidToSave()) {
      return Result.failure(CareCircleError.InvalidPlace)
    }
    val savedPlace = place.copy(name = place.name.trim())
    startPlaceWrite(savedPlace.id, write) {
      circleDocument(circleId).update(FieldPath.of(PLACES_FIELD, savedPlace.id), savedPlace)
    }
    return Result.success(savedPlace)
  }

  private fun circleDocument(circleId: String) = firestore.careCircle(circleId)

  /**
   * Starts a write without waiting for the server: the phone saves it at once and sends it once
   * online. A refusal that comes later is reported in [writeFailures]. An exception thrown while
   * starting reaches the caller, through [circleCall].
   */
  private fun startPlaceWrite(
      placeId: String,
      write: WriteKind,
      start: () -> Task<Void>,
  ) = placeWrites.start(start) { WriteFailure(placeId, write, it.toCareCircleError()) }

  /** What [block] gave, or what it threw as a [CareCircleError]. A cancellation is rethrown. */
  private inline fun <T> circleCall(block: () -> Result<T>): Result<T> =
      resultOf(block).mapFailure { it.toCareCircleError() }.getOrElse { Result.failure(it) }

  private fun Exception.toCareCircleError(): CareCircleError =
      when (this) {
        is CareCircleError -> this
        is FirebaseFirestoreException -> toCareCircleError()
        else -> CareCircleError.Unknown(this)
      }

  private fun FirebaseFirestoreException.toCareCircleError(): CareCircleError =
      when (failure) {
        FirebaseFailure.NOT_FOUND -> CareCircleError.NotFound
        FirebaseFailure.PERMISSION_DENIED -> CareCircleError.PermissionDenied
        FirebaseFailure.NOT_AUTHENTICATED -> CareCircleError.NotAuthenticated
        FirebaseFailure.NETWORK -> CareCircleError.Network
        FirebaseFailure.UNKNOWN -> CareCircleError.Unknown(this)
      }

  private companion object {
    const val TAG = "FirebaseCareCircleRepository"
    const val PLACES_FIELD = "places"
    const val PEOPLE_FIELD = "people"
  }
}
