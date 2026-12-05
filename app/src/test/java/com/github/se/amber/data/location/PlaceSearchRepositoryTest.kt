// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.location

import com.github.se.amber.model.location.TestPlaces.GENEVA
import com.github.se.amber.model.location.TestPlaces.LAUSANNE
import com.github.se.amber.model.location.found
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PlaceSearchRepositoryTest {

  @Test
  fun aSearchThatOnlyGivesLocations_findsPlacesWithoutAnAddress_whateverThePoint() {
    val search = PlaceSearchRepository { Result.success(listOf(LAUSANNE, GENEVA)) }

    val found = runBlocking { search.searchNear("Lau", near = LAUSANNE) }.getOrThrow()

    assertEquals(listOf(LAUSANNE, GENEVA).found(), found)
  }

  @Test
  fun aSearchThatFails_failsAroundAPointToo_eachTime() {
    val offline = IllegalStateException("offline")
    val search = PlaceSearchRepository { Result.failure(offline) }

    repeat(2) {
      assertSame(
          offline,
          runBlocking { search.searchNear("Lau", near = LAUSANNE) }.exceptionOrNull(),
      )
    }
  }
}
