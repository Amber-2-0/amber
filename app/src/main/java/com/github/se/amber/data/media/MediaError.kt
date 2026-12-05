// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import com.github.se.amber.data.FirebaseFailure
import com.github.se.amber.data.failure
import com.github.se.amber.data.mapFailure
import com.github.se.amber.data.resultOf
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException
import java.io.IOException
import org.json.JSONException

/**
 * Typed failures returned by [MediaRepository]. Each one keeps what went wrong as its [cause], so a
 * caller can still tell, for example, which connection error it was.
 *
 * Messages are developer-facing diagnostics. The UI must map each subtype to a string resource
 * instead of displaying [message].
 */
sealed class MediaError(message: String, cause: Throwable) : Exception(message, cause) {
  /**
   * The call itself was wrong: a media without an author, a media of another circle, a text asked
   * for its file, an invalid circle id…
   */
  class InvalidMedia(cause: Throwable) : MediaError("Invalid media request", cause)

  /** The server can't be reached, or didn't answer in time: it may work later. */
  class Network(cause: Throwable) : MediaError("Network unavailable", cause)

  /** The security rules refused it, e.g. only its author may edit or delete a media. */
  class PermissionDenied(cause: Throwable) : MediaError("Permission denied", cause)

  /** Nobody is signed in. */
  class NotAuthenticated(cause: Throwable) : MediaError("No user is signed in", cause)

  /** The media or its file isn't there anymore. */
  class NotFound(cause: Throwable) : MediaError("Media not found", cause)

  /** The phone couldn't save, read or delete a file (e.g. disk full). */
  class LocalStorage(cause: Throwable) : MediaError("Local storage failure", cause)

  /** Anything else. */
  class Unknown(cause: Throwable) : MediaError("Unknown media failure", cause)
}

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
