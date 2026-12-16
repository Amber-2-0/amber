// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import android.util.Log
import com.github.se.amber.model.authentication.AuthRepository
import kotlinx.coroutines.CancellationException

private const val TAG = "ActiveCircleSwitch"

/**
 * Makes [circleId] the care circle the signed-in user works in, so that the screens that follow
 * open it. It is called once the user has created or joined that circle.
 *
 * Does nothing when nobody is signed in. A failure to store the choice is logged and not thrown:
 * the user is in the circle anyway and can still pick it in the change care circle screen.
 * Cancellation is rethrown.
 *
 * No parameter has a default value, unlike the rule in UI_CONVENTIONS_AGENT.md. [circleId] has no
 * meaningful default: it is always the circle that was just created or joined. The repositories are
 * passed by the calling ViewModel, which already holds them (and fakes in its tests). A default
 * read from their providers would open Firebase and the device's DataStore whenever a caller left
 * one out, and would only duplicate the ViewModel's own defaults.
 *
 * @param authRepo the repository used to read the signed-in user.
 * @param activeCircleRepo where the active circle is stored.
 * @param circleId the id of the circle that was just created or joined.
 * @return true when the choice was stored, false otherwise.
 */
suspend fun switchToCircle(
    authRepo: AuthRepository,
    activeCircleRepo: ActiveCircleRepository,
    circleId: String,
): Boolean {
  return try {
    val uid = authRepo.currentUser?.uid ?: return false
    activeCircleRepo.setActiveCircle(uid, circleId)
    true
  } catch (error: CancellationException) {
    throw error
  } catch (error: Exception) {
    Log.e(TAG, "Error switching to the new care circle", error)
    false
  }
}
