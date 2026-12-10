// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import android.util.Log
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.AppointmentRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.media.MediaRepository
import com.github.se.amber.model.media.MediaRepositoryProvider
import com.github.se.amber.model.user.UserProfile
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reads once, in the background, what the screens of a care circle need, so Firestore saves it on
 * the phone. Without it, a phone that goes offline right after sign-in has never read the circle:
 * the board of people, the media screens, Go somewhere, the map and the calendar then have nothing
 * to show.
 *
 * For each circle of the user it reads the circle (its people and places), the profiles of its
 * members, its approved media (their documents, not their files) and its appointments from the
 * start of this month for [APPOINTMENT_DAYS] days: the month the calendar opens on and the next
 * two. Each read that fails is logged and skipped: the screens then load it themselves, as before.
 *
 * The repositories are built on first use, so creating this doesn't build the media layer.
 *
 * @param scope runs the reads, for as long as the process lives, so leaving the screen that started
 *   them doesn't stop them. Only [cancel] stops them.
 */
class OfflineCircleCache(
    private val circles: () -> CareCircleRepository = {
      CareCircleRepositoryProvider.default.repository
    },
    private val profiles: () -> ProfileRepository = {
      ProfileRepositoryProvider.default.repository
    },
    private val media: () -> MediaRepository = { MediaRepositoryProvider.repository },
    private val appointments: () -> AppointmentRepository = {
      AppointmentRepositoryProvider.default.repository
    },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {

  /**
   * Starts reading every circle of [user], without waiting for it.
   *
   * @return the reads, which end once each one has answered or failed.
   */
  fun load(user: UserProfile): Job = scope.launch {
    user.circleIds
        .filter { it.isNotBlank() }
        .distinct()
        .forEach { circleId -> launch { loadCircle(user.uid, circleId) } }
  }

  /**
   * Stops the reads still running, as the user signs out, so none of them goes on into the next
   * session. Only the reads stop: [load] still works for the next user.
   */
  fun cancel() = scope.coroutineContext.cancelChildren()

  private suspend fun loadCircle(uid: String, circleId: String) {
    val circle =
        readOrLog("the circle $circleId") { circles().getCircle(circleId).getOrThrow() } ?: return
    coroutineScope {
      // The user's own profile was read to find their circles
      (circle.memberIds + circle.patientId)
          .filter { it.isNotBlank() && it != uid }
          .distinct()
          .forEach { memberId ->
            launch {
              readOrLog("the profile $memberId") { profiles().getProfile(memberId).getOrThrow() }
            }
          }
      launch { loadMedia(circleId) }
      launch { loadAppointments(circleId) }
    }
  }

  /** Reads this month's appointments and the next ones', from the server when online. */
  private suspend fun loadAppointments(circleId: String) =
      readOrLog("the appointments of $circleId") {
        val repository = appointments()
        val firstDay = LocalDate.now(repository.zone()).withDayOfMonth(1)
        repository.getOccurrences(circleId, firstDay, APPOINTMENT_DAYS).getOrThrow()
      }

  /**
   * Reads the first list of approved media. On a phone that has none yet, it comes from the server.
   */
  private suspend fun loadMedia(circleId: String) =
      readOrLog("the media of $circleId") {
        withTimeoutOrNull(MEDIA_WAIT) { media().observeApprovedMedia(circleId).first() }
      }

  /**
   * Runs [read] and returns its answer, or logs its failure and returns null, so one failing read,
   * even one that throws, doesn't stop the others. Cancellation still stops it.
   */
  private suspend fun <T> readOrLog(what: String, read: suspend () -> T): T? =
      try {
        read()
      } catch (exception: CancellationException) {
        throw exception
      } catch (exception: Exception) {
        Log.w(TAG, "Couldn't read $what", exception)
        null
      }

  companion object {
    private const val TAG = "OfflineCircleCache"

    /** About three months: this one and the next two. */
    const val APPOINTMENT_DAYS = 93

    /** How long the media list may take before it is left to the media screens. */
    val MEDIA_WAIT: Duration = 10.seconds

    /** The app-wide instance. Don't use it in tests. */
    val default = OfflineCircleCache()
  }
}
