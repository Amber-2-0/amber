// Written by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.common.location

import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.theme.MIN_PLACE_QUERY_LENGTH
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests for [LocationField], with a fake [PlaceSearchRepository] that records what it is asked
 * and a [StandardTestDispatcher] driving the 300 ms pause.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LocationFieldTest {
  private val lausanne = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Lausanne")
  private val geneva = GeoLocation(lat = 46.2, lng = 6.14, placeName = "Geneva")
  private val lausanneAddress = "Place de la Gare, 1003 Lausanne"
  private val nearPoint = GeoLocation(lat = 46.5, lng = 6.6, placeName = "near")

  /** Records each search and answers with [answer], which a test can replace. */
  private class FakePlaceSearch : PlaceSearchRepository {
    val queries = mutableListOf<Pair<String, GeoLocation?>>()
    var answer: suspend (String, GeoLocation?) -> Result<List<FoundPlace>> = { _, _ ->
      Result.success(emptyList())
    }
    var nearGate: CompletableDeferred<GeoLocation?>? = null

    override suspend fun searchNear(query: String, near: GeoLocation?): Result<List<FoundPlace>> {
      queries += query to near
      return answer(query, near)
    }
  }

  private val search = FakePlaceSearch()
  private val dispatcher = StandardTestDispatcher()
  private val scope = TestScope(dispatcher)
  private var nearValue: GeoLocation? = null
  private var nearReads = 0

  @After
  fun tearDown() {
    scope.cancel()
  }

  private fun newField(
      near: suspend () -> GeoLocation? = {
        nearReads++
        search.nearGate?.await() ?: nearValue
      },
  ) = LocationField(search, scope, near = near)

  private fun advanceUntilIdle() = dispatcher.scheduler.advanceUntilIdle()

  private fun advanceTimeBy(millis: Long) = dispatcher.scheduler.advanceTimeBy(millis)

  private fun runCurrent() = dispatcher.scheduler.runCurrent()

  @Test
  fun aQueryShorterThanTheMinimumIsNotSearched() {
    val field = newField()

    field.setQuery("L".repeat(MIN_PLACE_QUERY_LENGTH - 1))
    advanceUntilIdle()

    assertTrue(search.queries.isEmpty())
    assertFalse(field.state.value.isSearching)
    assertTrue(field.state.value.suggestions.isEmpty())
  }

  @Test
  fun aShortQueryPaddedWithSpacesIsNotSearched() {
    val field = newField()

    field.setQuery(" " + "L".repeat(MIN_PLACE_QUERY_LENGTH - 1) + " ")
    field.searchNow()
    advanceUntilIdle()

    assertTrue(search.queries.isEmpty())
    assertFalse(field.state.value.isLongEnoughToSearch)
  }

  @Test
  fun typingWaitsForThePauseAndSearchesOnlyTheLastText() {
    search.answer = { _, _ -> Result.success(listOf(FoundPlace(lausanne, lausanneAddress))) }
    val field = newField()
    val pause = LocationField.SEARCH_DEBOUNCE.inWholeMilliseconds

    field.setQuery("Lau")
    advanceTimeBy(pause - 1)
    field.setQuery("Lausa")
    advanceTimeBy(pause - 1)
    field.setQuery("Lausanne")
    advanceTimeBy(pause - 1)
    runCurrent()
    assertTrue(search.queries.isEmpty())
    assertTrue(field.state.value.isSearching)

    advanceTimeBy(2)
    runCurrent()

    assertEquals(listOf("Lausanne" to null), search.queries)
    assertEquals(listOf(FoundPlace(lausanne, lausanneAddress)), field.state.value.suggestions)
    assertFalse(field.state.value.isSearching)
  }

  @Test
  fun eachSearchReadsNearAgainAndPassesIt() {
    nearValue = nearPoint
    search.answer = { _, _ -> Result.success(listOf(FoundPlace(lausanne))) }
    val field = newField()

    field.setQuery("Lausanne")
    advanceUntilIdle()
    nearValue = geneva
    field.setQuery("Geneva")
    advanceUntilIdle()

    assertEquals(listOf("Lausanne" to nearPoint, "Geneva" to geneva), search.queries)
    assertEquals(2, nearReads)
  }

  @Test
  fun aNewerQueryCancelsANearThatIsStillWaiting() {
    val gate = CompletableDeferred<GeoLocation?>()
    search.nearGate = gate
    search.answer = { _, _ -> Result.success(listOf(FoundPlace(lausanne))) }
    val field = newField()

    field.setQuery("Lausanne")
    advanceUntilIdle()
    assertEquals(1, nearReads)
    assertTrue(search.queries.isEmpty())

    field.setQuery("Geneva")
    advanceUntilIdle()
    assertEquals(2, nearReads)

    gate.complete(nearPoint)
    advanceUntilIdle()

    // Only the newer search's near completion should produce a repository call that sticks.
    assertEquals(listOf("Geneva" to nearPoint), search.queries)
  }

  @Test
  fun shorteningTheQueryCancelsThePositionWaitEvenIfItReturnsALatePoint() {
    val gate = CompletableDeferred<GeoLocation?>()
    var cancelled = false
    val field = newField {
      try {
        gate.await()
      } catch (_: CancellationException) {
        cancelled = true
        nearPoint
      }
    }
    field.setQuery("Lausanne")
    advanceUntilIdle()

    field.setQuery("La")
    runCurrent()

    assertTrue(cancelled)
    assertTrue(search.queries.isEmpty())
    assertEquals(LocationUIState(query = "La"), field.state.value)
  }

  @Test
  fun searchNowSkipsTheWaitAndReplacesThePendingSearch() {
    search.answer = { _, _ -> Result.success(listOf(FoundPlace(lausanne))) }
    val field = newField()

    field.setQuery("Lausanne")
    runCurrent()
    assertTrue(search.queries.isEmpty())

    field.searchNow()
    runCurrent()

    assertEquals(listOf("Lausanne" to null), search.queries)
    assertEquals(listOf(FoundPlace(lausanne)), field.state.value.suggestions)
    advanceUntilIdle()
    assertEquals(1, search.queries.size)
  }

  @Test
  fun pickingAPlaceCancelsThePauseAndTheKeyboardDoesNotSearchItsName() {
    val field = newField()
    field.setQuery("Lau")
    field.select(lausanne)
    field.searchNow()
    advanceUntilIdle()

    assertTrue(search.queries.isEmpty())
    assertEquals(lausanne, field.state.value.pickedPlace)
  }

  @Test
  fun aResultArrivingAfterAPlaceIsPickedIsIgnored() {
    val reply = CompletableDeferred<Result<List<FoundPlace>>>()
    search.answer = { _, _ -> reply.await() }
    val field = newField()
    field.setQuery("Lausanne")
    advanceUntilIdle()
    assertEquals(listOf("Lausanne" to null), search.queries)

    field.select(lausanne)
    reply.complete(Result.success(listOf(FoundPlace(geneva))))
    advanceUntilIdle()

    val state = field.state.value
    assertEquals(lausanne, state.pickedPlace)
    assertEquals("Lausanne", state.query)
    assertTrue(state.suggestions.isEmpty())
    assertFalse(state.isSearching)
  }

  @Test
  fun aResultForOlderTextIsIgnoredWhileTheNewTextWaits() {
    val reply = CompletableDeferred<Result<List<FoundPlace>>>()
    search.answer = { q, _ -> if (q == "Lausanne") reply.await() else Result.success(emptyList()) }
    val field = newField()
    field.setQuery("Lausanne")
    advanceUntilIdle()

    field.setQuery("Geneva")
    reply.complete(Result.success(listOf(FoundPlace(lausanne))))
    runCurrent()

    assertTrue(field.state.value.suggestions.isEmpty())
    assertTrue(field.state.value.isSearching)
  }

  @Test
  fun aFailedSearchIsFlaggedAndRetrySearchesTheSameTextAgain() {
    search.answer = { _, _ -> Result.failure(IOException("offline")) }
    val field = newField()
    field.setQuery("Lausanne")
    advanceUntilIdle()

    assertTrue(field.state.value.searchFailed)
    assertFalse(field.state.value.isSearching)
    assertTrue(field.state.value.suggestions.isEmpty())

    search.answer = { _, _ -> Result.success(listOf(FoundPlace(lausanne))) }
    field.retry()
    assertTrue(field.state.value.isSearching)
    assertFalse(field.state.value.searchFailed)
    advanceUntilIdle()

    assertEquals(listOf("Lausanne" to null, "Lausanne" to null), search.queries)
    assertEquals(listOf(FoundPlace(lausanne)), field.state.value.suggestions)
    assertFalse(field.state.value.searchFailed)
    assertFalse(field.state.value.isSearching)
  }

  @Test
  fun retryWithoutAFailureDoesNothing() {
    val field = newField()
    field.setQuery("Lausanne")
    advanceUntilIdle()

    field.retry()
    advanceUntilIdle()

    assertEquals(1, search.queries.size)
    assertFalse(field.state.value.isSearching)
  }

  @Test
  fun toggleSavedPicksTheSavedPlaceThenDropsIt() {
    val field = newField()

    field.toggleSaved("home", lausanne)
    assertEquals("home", field.state.value.selectedPlaceId)
    assertEquals(lausanne, field.state.value.pickedPlace)

    field.toggleSaved("home", lausanne)
    assertNull(field.state.value.selectedPlaceId)
    assertNull(field.state.value.pickedPlace)
    assertEquals("", field.state.value.query)
  }

  @Test
  fun aRestoredStateIsKeptAndNotSearched() {
    val restored = LocationUIState(query = "Lausanne", pickedPlace = lausanne)
    val field = LocationField(search, scope, restored)
    advanceUntilIdle()

    assertEquals(restored, field.state.value)
    assertTrue(search.queries.isEmpty())
  }

  @Test
  fun selectIgnoresAPlaceWithoutCoordinates() {
    val field = newField()
    field.select(GeoLocation(lat = 46.52, placeName = "Grandma's house"))
    assertEquals(LocationUIState(), field.state.value)
  }

  @Test
  fun selectCanShowADifferentDisplayQueryThanThePickedName() {
    val field = newField()
    val namedByAddress = lausanne.copy(placeName = lausanneAddress)

    field.select(namedByAddress, displayQuery = "Lausanne")

    assertEquals("Lausanne", field.state.value.query)
    assertEquals(namedByAddress, field.state.value.pickedPlace)
  }

  @Test
  fun zeroDebounceSearchesWithoutWaiting() {
    search.answer = { _, _ -> Result.success(listOf(FoundPlace(lausanne))) }
    val field = LocationField(search, scope, debounce = 0.milliseconds)

    field.setQuery("Lausanne")
    runCurrent()

    assertEquals(listOf("Lausanne" to null), search.queries)
  }
}
