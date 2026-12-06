// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How long [getFromServerOrCache] waits for the server before it reads the phone's cache. A plain
 * `get()` can wait much longer while the phone doesn't know yet that it is offline: about two
 * minutes on a fresh start, as seen on the emulator.
 */
val SERVER_READ_WAIT: Duration = 5.seconds

/**
 * Reads the document from the server, for at most [wait]. Then, or when the server can't be
 * reached, it reads the phone's cache. A document never read on this phone then fails with
 * [FirebaseFirestoreException.Code.UNAVAILABLE], which repositories report as a network error.
 *
 * Any other failure of the server, such as a refused read, is thrown and not hidden by the cache:
 * the cache could hold a document the user may no longer read.
 *
 * @throws FirebaseFirestoreException a refused server read, or a cache that doesn't have it.
 */
suspend fun DocumentReference.getFromServerOrCache(
    wait: Duration = SERVER_READ_WAIT
): DocumentSnapshot {
  // The failure is carried out of the timeout as a value: thrown out of it, it would be a copy
  val server: Result<DocumentSnapshot>? =
      withTimeoutOrNull(wait) {
        try {
          Result.success(get(Source.SERVER).await())
        } catch (exception: CancellationException) {
          throw exception
        } catch (exception: Exception) {
          Result.failure(exception)
        }
      }
  val snapshot = server?.getOrElse { exception ->
    val unreachable =
        exception is FirebaseFirestoreException &&
            exception.code == FirebaseFirestoreException.Code.UNAVAILABLE
    if (!unreachable) throw exception
    null
  }
  return snapshot ?: get(Source.CACHE).await()
}
