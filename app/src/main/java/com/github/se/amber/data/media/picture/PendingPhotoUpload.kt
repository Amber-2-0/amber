// Written by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import android.util.Log
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.helpers.resultOf
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.hasStorageBucket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay

/**
 * Sends the signed-in user's pending profile photo into [circle].
 *
 * Tried three times. A failure is logged once, after the last try, and does not propagate: the
 * caller has already created or joined the circle. Does nothing when there is no pending file or
 * that user already has a photo there. Cancellation is rethrown.
 */
suspend fun uploadPendingProfilePhoto(photos: PersonPhotoRepository, circle: CareCircle) {
  var lastError: Throwable? = null
  repeat(UPLOAD_ATTEMPTS) { attempt ->
    // Its failures, returned or thrown, are one result
    val uploaded = resultOf { photos.uploadPendingPhoto(circle).getOrThrow() }
    if (uploaded.isSuccess) return
    lastError = uploaded.exceptionOrNull()
    if (attempt < UPLOAD_ATTEMPTS - 1) delay(UPLOAD_RETRY_MS)
  }
  Log.e(
      TAG,
      "Couldn't upload the pending photo",
      lastError ?: IllegalStateException("upload failed"),
  )
}

/**
 * Loads [circleId] and sends the pending profile photo there.
 *
 * A circle just created has no bucket until provisioning writes one, so this reads it again until
 * it has one, for about a minute. A circle that cannot be loaded, or that still has no bucket then,
 * is logged, and the pending file stays on the phone. Cancellation is rethrown.
 */
suspend fun uploadPendingProfilePhoto(
    circles: CareCircleRepository,
    photos: PersonPhotoRepository,
    circleId: String,
) {
  val circle = circleWithBucket(circles, circleId) ?: return
  uploadPendingProfilePhoto(photos, circle)
}

/** The circle once its bucket is set, or null when it cannot be loaded or the wait runs out. */
private suspend fun circleWithBucket(
    circles: CareCircleRepository,
    circleId: String,
): CareCircle? {
  repeat(BUCKET_ATTEMPTS) { attempt ->
    val loaded =
        circles.getCircle(circleId).getOrElse { error ->
          Log.e(TAG, "Couldn't upload the pending photo", error)
          return null
        }
    if (loaded.hasStorageBucket) return loaded
    if (attempt < BUCKET_ATTEMPTS - 1) delay(BUCKET_POLL_MS)
  }
  Log.e(TAG, "Couldn't upload the pending photo", PersonPhotoError.NoStorageBucket)
  return null
}

private const val TAG = "PendingPhoto"
private const val BUCKET_ATTEMPTS = 60
private const val BUCKET_POLL_MS = 1_000L
private const val UPLOAD_ATTEMPTS = 3
private const val UPLOAD_RETRY_MS = 1_000L

/**
 * Runs pending-photo work that must keep going after the screen that started it is gone.
 *
 * Creating a circle or redeeming an invitation navigates to a new graph and clears that screen's
 * ViewModel. The upload is still waiting for the circle's bucket then, so it cannot use that
 * screen's viewModelScope. Creating a profile uses the same scope to delete the preview file and
 * discard its capture files after that screen is gone. The repository's pending copy stays.
 */
object PendingPhotoUploadScope {
  val default: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
