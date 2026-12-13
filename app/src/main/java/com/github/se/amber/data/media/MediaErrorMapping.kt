// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import com.github.se.amber.data.connectivity.causedByConnection
import com.github.se.amber.data.helpers.FirebaseFailure
import com.github.se.amber.data.helpers.failure
import com.github.se.amber.data.helpers.mapFailure
import com.github.se.amber.data.helpers.resultOf
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException
import java.io.IOException
import org.json.JSONException

/**
 * Runs [block], a [MediaRepository] call, and returns its value, or what it threw as a
 * [MediaError]. A cancellation is rethrown, so the coroutine still stops.
 */
internal inline fun <T> mediaResultOf(block: () -> T): Result<T> =
    resultOf(block).mapFailure { it.toMediaError() }

/** The [MediaError] this exception, thrown by the media layer, means. */
internal fun Exception.toMediaError(): MediaError =
    when {
      this is MediaError -> this
      this is IllegalArgumentException -> MediaError.InvalidMedia(this)
      causedByConnection() -> MediaError.Network(this)
      this is FirebaseFirestoreException ->
          when (failure) {
            FirebaseFailure.PERMISSION_DENIED -> MediaError.PermissionDenied(this)
            FirebaseFailure.NOT_AUTHENTICATED -> MediaError.NotAuthenticated(this)
            FirebaseFailure.NETWORK -> MediaError.Network(this)
            FirebaseFailure.NOT_FOUND -> MediaError.NotFound(this)
            FirebaseFailure.UNKNOWN -> MediaError.Unknown(this)
          }
      this is StorageException ->
          when (errorCode) {
            StorageException.ERROR_NOT_AUTHORIZED -> MediaError.PermissionDenied(this)
            StorageException.ERROR_NOT_AUTHENTICATED -> MediaError.NotAuthenticated(this)
            StorageException.ERROR_OBJECT_NOT_FOUND -> MediaError.NotFound(this)
            else -> MediaError.Unknown(this)
          }
      this is IOException || this is JSONException -> MediaError.LocalStorage(this)
      else -> MediaError.Unknown(this)
    }
