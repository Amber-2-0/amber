// Written by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.UserProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The signed-in user's active circle, shared by every profile photo that only has a person id.
 *
 * The profile and the circle document are read at most once per [MAX_AGE_MS]. A photo someone else
 * just changed can therefore take up to [MAX_AGE_MS] to show on other screens. Coil's memory cache
 * is off for refs, so that delay comes from this cache. The active circle id is read on every call,
 * so switching circle does not keep showing the previous one. A different signed-in user, or
 * nobody, never receives a circle cached for someone else: [AuthRepository.currentUser] is local
 * and is checked on every call.
 *
 * [get] runs one at a time, so a list of photos does not read the profile and the circle once per
 * person. Cancellation is rethrown.
 */
class ActivePhotoCircle(
    private val profiles: ProfileRepository,
    private val activeCircles: ActiveCircleRepository,
    private val circles: CareCircleRepository,
    private val auth: AuthRepository,
    private val now: () -> Long = System::currentTimeMillis,
) {
  private val mutex = Mutex()
  private var profile: UserProfile? = null
  private var circle: CareCircle? = null
  private var readAt = 0L

  /** The active circle, or null when nobody is signed in or they have no circle. */
  suspend fun get(): CareCircle? = mutex.withLock {
    val uid = currentUid()
    if (uid == null) {
      clearLocked()
      return@withLock null
    }
    if (profile?.uid != uid) clearLocked()

    val cachedProfile = profile?.takeIf { now() - readAt < MAX_AGE_MS }
    val user =
        cachedProfile
            ?: profiles.getCurrentProfile().getOrNull()?.takeIf { it.uid == uid }
            ?: return@withLock null
    val id = activeCircles.activeCircleId(user.uid, user.circleIds).first()
    if (id == null) {
      // Keep the profile for the window so the next photo does not read it again. The id is
      // still checked on the next call, so a circle chosen after this is picked up.
      if (cachedProfile == null) remember(user, null)
      return@withLock stillSignedIn(uid, null)
    }

    val cached = circle?.takeIf { cachedProfile != null && it.id == id }
    if (cached != null) return@withLock stillSignedIn(uid, cached)

    val loaded = circles.getCircle(id).getOrNull()
    if (loaded != null) remember(user, loaded)
    stillSignedIn(uid, loaded)
  }

  /** Drops a circle loaded for [uid] when that user is no longer the one signed in. */
  private fun stillSignedIn(uid: String, loaded: CareCircle?): CareCircle? {
    if (currentUid() != uid) {
      clearLocked()
      return null
    }
    return loaded
  }

  private fun remember(user: UserProfile, next: CareCircle?) {
    profile = user
    circle = next
    readAt = now()
  }

  private fun clearLocked() {
    profile = null
    circle = null
    readAt = 0L
  }

  private fun currentUid(): String? = auth.currentUser?.uid?.takeIf { it.isNotBlank() }

  companion object {
    const val MAX_AGE_MS = 30_000L
  }
}
