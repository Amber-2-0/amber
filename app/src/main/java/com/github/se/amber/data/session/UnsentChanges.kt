// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.session

import android.util.Log
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.AppointmentRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.media.MediaRepository
import com.github.se.amber.model.media.MediaRepositoryProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.first

/** Tells whether this phone has changes that signing out would lose. */
fun interface UnsentChanges {

  /**
   * @return true if something added on this phone hasn't reached the server yet, or if that
   *   couldn't be checked.
   */
  suspend fun any(): Boolean

  companion object {
    /**
     * Checks the media outbox of each of the user's circles, then every pending Firestore write
     * (places, people, appointments; see [AppointmentRepository.hasUnsyncedWrites]). The
     * repositories are built when the check runs, so creating it builds nothing.
     */
    fun device(
        profiles: () -> ProfileRepository = { ProfileRepositoryProvider.default.repository },
        media: () -> MediaRepository = { MediaRepositoryProvider.repository },
        appointments: () -> AppointmentRepository = {
          AppointmentRepositoryProvider.default.repository
        },
    ): UnsentChanges = UnsentChanges {
      try {
        val circleIds = profiles().getCurrentProfile().getOrThrow()?.circleIds.orEmpty()
        circleIds
            .filter { it.isNotBlank() }
            .any { media().observeOutbox(it).first().isNotEmpty() } ||
            appointments().hasUnsyncedWrites()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Couldn't check for unsent changes", exception)
        true
      }
    }

    private const val TAG = "UnsentChanges"
  }
}
