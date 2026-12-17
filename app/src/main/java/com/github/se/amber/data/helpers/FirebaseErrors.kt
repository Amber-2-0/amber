// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import com.github.se.amber.data.connectivity.causedByConnection
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.StorageException
import java.io.IOException
import kotlinx.coroutines.CancellationException

/**
 * What a Firebase error means for the app, the same for every repository. Each repository turns it
 * into its own error type, with a `when` that lists every value, so none is forgotten. A repository
 * that needs a code these don't cover (e.g. `ALREADY_EXISTS`) checks it first.
 */
enum class FirebaseFailure {
  PERMISSION_DENIED,
  NOT_AUTHENTICATED,

  /** The server can't be reached, or didn't answer in time: it may work later. */
  NETWORK,
  NOT_FOUND,
  UNKNOWN,
}

/** What this Firestore error means for the app. */
val FirebaseFirestoreException.failure: FirebaseFailure
  get() =
      when (code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> FirebaseFailure.PERMISSION_DENIED
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> FirebaseFailure.NOT_AUTHENTICATED
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> FirebaseFailure.NETWORK
        FirebaseFirestoreException.Code.NOT_FOUND -> FirebaseFailure.NOT_FOUND
        else -> FirebaseFailure.UNKNOWN
      }

/** What this Cloud Functions error means for the app. */
val FirebaseFunctionsException.failure: FirebaseFailure
  get() =
      when (code) {
        FirebaseFunctionsException.Code.PERMISSION_DENIED -> FirebaseFailure.PERMISSION_DENIED
        FirebaseFunctionsException.Code.UNAUTHENTICATED -> FirebaseFailure.NOT_AUTHENTICATED
        FirebaseFunctionsException.Code.UNAVAILABLE,
        FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> FirebaseFailure.NETWORK
        // The SDK reports a request that couldn't be sent as INTERNAL, with the IOException as
        // cause
        FirebaseFunctionsException.Code.INTERNAL ->
            if (cause is IOException) FirebaseFailure.NETWORK else FirebaseFailure.UNKNOWN
        FirebaseFunctionsException.Code.NOT_FOUND -> FirebaseFailure.NOT_FOUND
        else -> FirebaseFailure.UNKNOWN
      }

/**
 * What this Firebase Storage error means for the app. A request that got no answer at all is
 * [FirebaseFailure.NETWORK] whatever its code: Storage reports it with the code of the step that
 * failed (see [causedByConnection]).
 */
val StorageException.failure: FirebaseFailure
  get() =
      when {
        errorCode == StorageException.ERROR_NOT_AUTHORIZED -> FirebaseFailure.PERMISSION_DENIED
        errorCode == StorageException.ERROR_NOT_AUTHENTICATED -> FirebaseFailure.NOT_AUTHENTICATED
        causedByConnection() -> FirebaseFailure.NETWORK
        errorCode == StorageException.ERROR_OBJECT_NOT_FOUND -> FirebaseFailure.NOT_FOUND
        else -> FirebaseFailure.UNKNOWN
      }

/**
 * The machine-readable reason a Cloud Function gave in its error's `details`, e.g.
 * `"INVITATION_EXPIRED"`; null if it gave none. The message is for logs only.
 */
val FirebaseFunctionsException.reason: Any?
  get() = (details as? Map<*, *>)?.get(REASON_KEY)

/** The error for an answer of the Cloud Function [function] that doesn't have the expected form. */
fun malformedResponse(function: String): IllegalStateException =
    IllegalStateException("$function returned an invalid response")

/**
 * Runs [block] and returns its value, or the exception it threw as a failure. A cancellation is
 * rethrown, so the coroutine still stops. An [Error] (a bug, or out of memory) isn't caught.
 */
inline fun <T> resultOf(block: () -> T): Result<T> =
    try {
      Result.success(block())
    } catch (exception: CancellationException) {
      throw exception
    } catch (exception: Exception) {
      Result.failure(exception)
    }

/** This result, with its failure, if any, replaced by `transform(failure)`. */
inline fun <T> Result<T>.mapFailure(transform: (Exception) -> Throwable): Result<T> =
    when (val failure = exceptionOrNull()) {
      null -> this
      is Exception -> Result.failure(transform(failure))
      else -> this
    }

private const val REASON_KEY = "reason"
