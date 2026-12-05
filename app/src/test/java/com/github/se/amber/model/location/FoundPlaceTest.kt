// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.model.location

import com.github.se.amber.model.location.TestPlaces.GENEVA
import com.github.se.amber.model.location.TestPlaces.LAUSANNE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FoundPlaceTest {

  @Test
  fun theCenterOfPlaces_isTheMiddleOfTheirPoints_leavingOutPlacesThatArentOne() {
    val center =
        listOf(LAUSANNE, GENEVA, GeoLocation(placeName = "Grandma's house"), GeoLocation(0.0, 0.0))
            .centerOrNull()

    val (lausanneLat, lausanneLng) = checkNotNull(LAUSANNE.pointOrNull())
    val (genevaLat, genevaLng) = checkNotNull(GENEVA.pointOrNull())
    val (centerLat, centerLng) = checkNotNull(center?.pointOrNull())
    assertEquals((lausanneLat + genevaLat) / 2, centerLat, DELTA)
    assertEquals((lausanneLng + genevaLng) / 2, centerLng, DELTA)
    assertNull("a center is a point, not a named place", center?.placeName)
    assertEquals(LAUSANNE.copy(placeName = null), listOf(LAUSANNE).centerOrNull())
  }

  @Test
  fun withAddressAsName_namesTheLocationByItsAddress_orKeepsItsNameWithoutOne() {
    val migros = LAUSANNE.copy(placeName = "Migros")

    assertEquals(
        migros.copy(placeName = LAUSANNE_ADDRESS),
        FoundPlace(migros, LAUSANNE_ADDRESS).withAddressAsName(),
    )
    assertEquals(migros, FoundPlace(migros).withAddressAsName())
  }

  @Test
  fun withoutAPointThereIsNoCenter() {
    assertNull(emptyList<GeoLocation>().centerOrNull())
    assertNull(listOf(GeoLocation(placeName = "Grandma's house")).centerOrNull())
  }

  private companion object {
    const val DELTA = 1e-9
  }
}
