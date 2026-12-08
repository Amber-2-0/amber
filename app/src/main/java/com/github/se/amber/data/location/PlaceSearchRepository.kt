// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.location

import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation

/**
 * Finds real places from what the user types, so a media's location is always a point on the map
 * and never a free-form name such as "Grandma's house".
 */
fun interface PlaceSearchRepository {

  /**
   * Real places matching [query], best match first, at most a handful. Each has its coordinates and
   * its own name ("Migros", "EPFL"), with its address apart when known (e.g. "Rte Cantonale, 1015
   * Lausanne"). A blank [query] finds nothing.
   *
   * @param query what the user typed.
   * @param near where to look first, e.g. the circle's saved places; places further away can still
   *   come, after the nearer ones. Null to search without a preference.
   * @return the places found. Fails if the search can't be done: no connection, the search service
   *   unavailable, or too many searches today.
   */
  suspend fun searchNear(query: String, near: GeoLocation?): Result<List<FoundPlace>>
}
