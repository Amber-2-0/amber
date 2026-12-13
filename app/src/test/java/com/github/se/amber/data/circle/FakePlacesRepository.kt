// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import com.github.se.amber.data.helpers.WriteFailure
import com.github.se.amber.model.location.Place
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * In-memory [SavedPlacesRepository] for unit tests.
 *
 * [initialPlaces] seed [initialCircleId] (the caregiver screen tests use `"c1"`). ViewModel tests
 * usually start empty and assign [places] per circle. [failWith] makes every write fail; [refusals]
 * plays a later server refusal on [writeFailures].
 */
class FakePlacesRepository(
    initialPlaces: List<Place> = emptyList(),
    private val initialCircleId: String = "c1",
) : SavedPlacesRepository {
  val places =
      MutableStateFlow(
          if (initialPlaces.isEmpty()) emptyMap() else mapOf(initialCircleId to initialPlaces)
      )
  val feedFailure = MutableStateFlow<Throwable?>(null)
  var failWith: CareCircleError? = null
  val refusals = MutableSharedFlow<WriteFailure<CareCircleError>>()
  private var lastId = 0

  override val writeFailures: Flow<WriteFailure<CareCircleError>> = refusals

  /** Places currently stored for [circleId] (defaults to the circle seeded in the constructor). */
  fun saved(circleId: String = initialCircleId): List<Place> = places.value[circleId].orEmpty()

  // Like the real listener, a failure already there ends the feed before any list, and one set
  // later ends it after the lists already sent
  override fun observePlaces(circleId: String): Flow<List<Place>> = flow {
    feedFailure.value?.let { throw it }
    emitAll(
        merge(
            places.map { it[circleId].orEmpty() },
            feedFailure.filterNotNull().map<Throwable, List<Place>> { throw it },
        )
    )
  }

  override suspend fun addPlace(circleId: String, place: Place) =
      save(circleId, place.copy(id = "id${++lastId}"))

  override suspend fun updatePlace(circleId: String, place: Place) = save(circleId, place)

  override suspend fun deletePlace(circleId: String, placeId: String): Result<Unit> {
    failWith?.let {
      return Result.failure(it)
    }
    edit(circleId) { list -> list.filterNot { it.id == placeId } }
    return Result.success(Unit)
  }

  private fun save(circleId: String, place: Place): Result<Place> {
    failWith?.let {
      return Result.failure(it)
    }
    edit(circleId) { list -> list.filterNot { it.id == place.id } + place }
    return Result.success(place)
  }

  private fun edit(circleId: String, change: (List<Place>) -> List<Place>) {
    places.value = places.value + (circleId to change(places.value[circleId].orEmpty()))
  }
}
