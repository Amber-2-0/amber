// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.location

import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import java.io.IOException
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

  /** Records each search and answers with [answer], which a test can replace. */
  private class FakePlaceSearch : PlaceSearchRepository {
    val queries = mutableListOf<Pair<String, GeoLocation?>>()
    var answer: suspend (String) -> Result<List<FoundPlace>> = { Result.success(emptyList()) }

    override suspend fun searchNear(query: String, near: GeoLocation?): Result<List<FoundPlace>> {
      queries += query to near
      return answer(query)
    }
  }

  private val search = FakePlaceSearch()
  private val dispatcher = StandardTestDispatcher()
  private val scope = TestScope(dispatcher)

  @After
  fun tearDown() {
    scope.cancel()
  }

  private fun newField() = LocationField(search, scope)

  private fun advanceUntilIdle() = dispatcher.scheduler.advanceUntilIdle()

  private fun advanceTimeBy(millis: Long) = dispatcher.scheduler.advanceTimeBy(millis)

  private fun runCurrent() = dispatcher.scheduler.runCurrent()

  @Test
  fun aQueryShorterThanThreeIsNotSearched() {
    val field = newField()

    field.setQuery("La")
    advanceUntilIdle()

    assertTrue(search.queries.isEmpty())
    assertFalse(field.state.value.isSearching)
    assertTrue(field.state.value.suggestions.isEmpty())
  }

  @Test
  fun typingWaitsForThePauseAndSearchesOnlyTheLastText() {
    search.answer = { Result.success(listOf(FoundPlace(lausanne, lausanneAddress))) }
    val field = newField()

    field.setQuery("Lau")
    advanceTimeBy(200)
    field.setQuery("Lausa")
    advanceTimeBy(200)
    field.setQuery("Lausanne")
    advanceTimeBy(299)
    runCurrent()
    assertTrue(search.queries.isEmpty())
    assertTrue(field.state.value.isSearching)

    advanceTimeBy(2)
    runCurrent()

    assertEquals(listOf("Lausanne" to null), search.queries)
    assertEquals(listOf(lausanne.copy(placeName = lausanneAddress)), field.state.value.suggestions)
    assertFalse(field.state.value.isSearching)
  }

  @Test
  fun aResultArrivingAfterAPlaceIsPickedIsIgnored() {
    val reply = CompletableDeferred<Result<List<FoundPlace>>>()
    search.answer = { reply.await() }
    val field = newField()
    field.setQuery("Lausanne")
    advanceUntilIdle()
    assertEquals(listOf("Lausanne" to null), search.queries) // the search is running

    field.select(geneva)
    reply.complete(Result.success(listOf(FoundPlace(lausanne))))
    advanceUntilIdle()

    val state = field.state.value
    assertEquals(geneva, state.pickedPlace)
    assertEquals("Geneva", state.query)
    assertTrue(state.suggestions.isEmpty())
    assertFalse(state.isSearching)
  }

  @Test
  fun aFailedSearchIsFlaggedAndRetrySearchesTheSameTextAgain() {
    search.answer = { Result.failure(IOException("offline")) }
    val field = newField()
    field.setQuery("Lausanne")
    advanceUntilIdle()

    assertTrue(field.state.value.searchFailed)
    assertFalse(field.state.value.isSearching)
    assertTrue(field.state.value.suggestions.isEmpty())

    search.answer = { Result.success(listOf(FoundPlace(lausanne))) }
    field.retry()
    assertTrue(field.state.value.isSearching)
    assertFalse(field.state.value.searchFailed)
    advanceUntilIdle()

    assertEquals(listOf("Lausanne" to null, "Lausanne" to null), search.queries)
    assertEquals(listOf(lausanne), field.state.value.suggestions)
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
    val restored = MediaLocationUIState(query = "Lausanne", pickedPlace = lausanne)
    val field = LocationField(search, scope, restored)
    advanceUntilIdle()

    assertEquals(restored, field.state.value)
    assertTrue(search.queries.isEmpty())
  }

  @Test
  fun selectIgnoresAPlaceWithoutCoordinates() {
    val field = newField()
    field.select(GeoLocation(lat = 46.52, placeName = "Grandma's house"))
    assertEquals(MediaLocationUIState(), field.state.value)
  }
}
