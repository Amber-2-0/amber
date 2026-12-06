// Written by Neha Chakraborty and Claude Code
// Modified by MeiliV, with assistance from OpenAI Codex
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person

/** Reads care circles the signed-in user belongs to and adds people without accounts. */
interface CareCircleRepository {

  /**
   * Generates a Firestore ID locally without creating a document. Not a suspending function ince
   * generating a document ID is local and has no await().
   */
  fun newId(): String

  /**
   * Loads the care circle stored at careCircles/[circleId].
   *
   * It asks the server first, and reads the phone's cache when the server doesn't answer within a
   * few seconds or can't be reached. A circle never read on this phone waits for the server
   * instead, and fails with `Network` once the server can't be reached.
   *
   * The returned [Result] fails only with [CareCircleError]. Security rules only let members read a
   * circle, and they also deny reads of a circle that does not exist, so a missing circle usually
   * surfaces as `PermissionDenied` rather than `NotFound`. Cancellation is rethrown.
   */
  suspend fun getCircle(circleId: String): Result<CareCircle>

  /**
   * Adds a person without an account to the care circle's [CareCircle.people] map.
   *
   * Requires a nonblank first name. Generates the person's ID, trims the first name, last name, and
   * nickname, and stores a blank nickname as null. This does not add the person to
   * [CareCircle.memberIds] or create a user account.
   *
   * It returns once the phone has saved the person, without waiting for the server, so it works
   * offline: Firestore sends the write once the phone is back online. A refusal that comes later
   * from the server is only logged.
   *
   * A failed [Result] contains a [CareCircleError]. Cancellation is rethrown.
   */
  suspend fun addPerson(circleId: String, person: Person): Result<Person>
}

/** Typed failures returned by [CareCircleRepository]. */
sealed class CareCircleError(message: String) : Exception(message) {
  data object InvalidCircleId : CareCircleError("A valid care circle ID is required")

  data object NotFound : CareCircleError("The care circle does not exist")

  data object NotAuthenticated : CareCircleError("No user is signed in")

  data object PermissionDenied :
      CareCircleError("You do not have permission to access this care circle")

  data object Network : CareCircleError("Unable to reach the care circle")

  data object InvalidPersonName : CareCircleError("A first name is required")

  data object InvalidPlace : CareCircleError("A place needs a name and a point on the map")

  data object InvalidPlaceId : CareCircleError("A valid place ID is required")

  data class Unknown(val source: Throwable) : CareCircleError("The care circle operation failed")
}
