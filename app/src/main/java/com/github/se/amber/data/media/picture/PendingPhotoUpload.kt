// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.data.media.picture

import android.util.Log
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.model.circle.CareCircle
import kotlinx.coroutines.CancellationException

/**
 * Sends the signed-in user's pending profile photo into [circle].
 *
 * A failure is logged and does not propagate: the caller has already created or joined the circle.
 * Does nothing when there is no pending file, [circle] has no bucket, or that user already has a
 * photo there. Cancellation is rethrown.
 */
suspend fun uploadPendingProfilePhoto(photos: PersonPhotoRepository, circle: CareCircle) {
  try {
    photos.uploadPendingPhoto(circle).onFailure { error ->
      Log.e(TAG, "Couldn't upload the pending photo", error)
    }
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Log.e(TAG, "Couldn't upload the pending photo", e)
  }
}

/**
 * Loads [circleId] and sends the pending profile photo there.
 *
 * A circle that cannot be loaded is logged, and the pending file stays on the phone. Cancellation
 * is rethrown.
 */
suspend fun uploadPendingProfilePhoto(
    circles: CareCircleRepository,
    photos: PersonPhotoRepository,
    circleId: String,
) {
  val circle =
      circles.getCircle(circleId).getOrElse { error ->
        Log.e(TAG, "Couldn't upload the pending photo", error)
        return
      }
  uploadPendingProfilePhoto(photos, circle)
}

private const val TAG = "PendingPhoto"
