// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor Agent.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import android.util.Log
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.SendState
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The media this process sent and the Firestore list may not show yet, by circleId then mediaId.
 * The send creates the document in a transaction, whose write reaches this phone's listeners only
 * when the server sends it back, while the outbox entry is removed at once: without this, the media
 * would be missing from both lists in between. Each media is forgotten once a list shows it in
 * Firestore, when it is deleted, or when its circle's media is cleared; after a restart,
 * Firestore's list already has it.
 */
internal class RecentlySentMedia {
  private val sent = MutableStateFlow<Map<String, Map<String, MediaItem>>>(emptyMap())

  /** Every media remembered, by circleId then mediaId. */
  val all: StateFlow<Map<String, Map<String, MediaItem>>> = sent.asStateFlow()

  /** Keeps [item], whose document now exists, until a list shows it. */
  fun remember(circleId: String, item: MediaItem) = sent.update {
    it + (circleId to (it[circleId].orEmpty() + (item.id to item)))
  }

  /** Forgets [mediaIds] of [circleId], or all of [circleId] if null. */
  fun forget(circleId: String, mediaIds: Collection<String>? = null) = sent.update { all ->
    val left = if (mediaIds == null) emptyMap() else all[circleId].orEmpty() - mediaIds.toSet()
    if (left.isEmpty()) all - circleId else all + (circleId to left)
  }

  /** Forgets every media of every circle. */
  fun forgetAll() {
    sent.value = emptyMap()
  }
}

/**
 * The [MediaSender] of [MediaRepositoryFirebase], which hands each [send] to it: moves a media from
 * the [outbox] to Firebase, its file through [fileStorage] then its document, and keeps the file in
 * the [cache]. A media sent is kept in [recentlySent] until the Firestore list shows it.
 */
internal class FirebaseMediaSender(
    private val fileStorage: MediaFileStorage,
    private val cache: MediaFileCache,
    private val outbox: MediaOutbox,
    private val firestore: FirebaseFirestore,
    private val authRepository: AuthRepository,
    private val recentlySent: RecentlySentMedia,
) : MediaSender {

  /**
   * One attempt, in [MediaSender.ATTEMPT_TIMEOUT_MS] at most: the file's upload, the document
   * created only if missing, the file moved into the cache, the entry removed (see [attempt]). A
   * failure is then recorded in the outbox, outside the time limit ([endFailedAttempt]); a
   * cancellation records nothing and only puts the entry back to [SendState.WAITING].
   *
   * An entry already [SendState.SENDING] when the attempt starts gives [SendResult.RETRY], not
   * [SendResult.DONE]: either another job is sending it (only for a moment, after
   * [MediaSendScheduler.reschedule]), or an earlier attempt couldn't put it back, and it stays so
   * until the next start of the app. Ending the job then would leave the entry without one.
   *
   * A [SendState.WAITING] entry is attempted only when someone is signed in and that person is its
   * [MediaItem.authorId] ([isWaitingUnderAnotherAccount]). Otherwise nothing is uploaded or
   * counted, the entry stays [SendState.WAITING], and the result is [SendResult.DONE]: the job
   * stops instead of retrying for hours. It never becomes [SendState.FAILED] for this reason.
   * [MediaRepositoryFirebase.scheduleWaitingSends] schedules it again at the next start of the app.
   */
  override suspend fun send(circleId: String, mediaId: String): SendResult =
      try {
        when {
          isWaitingUnderAnotherAccount(circleId, mediaId) -> SendResult.DONE
          outbox.startSending(circleId, mediaId) -> attemptAndRecord(circleId, mediaId)
          outbox.get(circleId, mediaId)?.state == SendState.SENDING -> SendResult.RETRY
          else -> SendResult.DONE // gone, or FAILED until the user retries
        }
      } catch (e: CancellationException) {
        // without NonCancellable, the outbox's lock and disk work would throw at once
        withContext(NonCancellable) { resetSendingQuietly(circleId, mediaId, e) }
        throw e
      } catch (e: Exception) {
        // only a failed read or write of the outbox gets here (the attempt itself records its own
        // errors): try again later, nothing counted. Left SENDING, the entry would wait for the
        // next start of the app
        Log.w(TAG, "Couldn't update the outbox entry of media $mediaId of $circleId", e)
        resetSendingQuietly(circleId, mediaId, e)
        SendResult.RETRY
      } catch (e: Throwable) {
        // an Error (a bug, or out of memory): not handled, but the entry mustn't stay SENDING
        withContext(NonCancellable) { resetSendingQuietly(circleId, mediaId, e) }
        throw e
      }

  /**
   * Whether the entry [mediaId] of [circleId] is [SendState.WAITING] for someone who isn't signed
   * in: nobody is, their uid is blank, or it isn't the media's [MediaItem.authorId]. The entry is
   * left as it is. Any other entry (missing, already sending, or failed) is not this case, and
   * [send] handles it as before.
   */
  private suspend fun isWaitingUnderAnotherAccount(circleId: String, mediaId: String): Boolean {
    val entry = outbox.get(circleId, mediaId) ?: return false
    if (entry.state != SendState.WAITING) return false
    val uid = authRepository.currentUser?.uid
    if (!uid.isNullOrBlank() && uid == entry.item.authorId) return false
    Log.w(
        TAG,
        "Not sending media $mediaId of $circleId: the signed-in user isn't its author. " +
            "It stays waiting",
    )
    return true
  }

  /**
   * Runs the timed attempt at sending [mediaId] of [circleId], whose entry is now
   * [SendState.SENDING], and records its end. The time limit covers only the attempt, so recording
   * a timeout or a failure always has the time it needs.
   */
  private suspend fun attemptAndRecord(circleId: String, mediaId: String): SendResult {
    val result =
        try {
          // withTimeout would throw a TimeoutCancellationException instead of null, easy to take
          // for a stopped run (or to rethrow by mistake)
          withTimeoutOrNull(MediaSender.ATTEMPT_TIMEOUT_MS) { attempt(circleId, mediaId) }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Send of media $mediaId of $circleId failed", e)
          return endFailedAttempt(circleId, mediaId, toSendResult(e))
        }
    return when (result) {
      null -> {
        Log.w(TAG, "Send of media $mediaId of $circleId took over the time limit")
        endFailedAttempt(circleId, mediaId, SendResult.RETRY)
      }
      SendResult.FAILED -> endFailedAttempt(circleId, mediaId, SendResult.FAILED)
      else -> result
    }
  }

  /**
   * The steps of one send of [mediaId] of [circleId], each safe to repeat: the file's upload (none
   * for a text), the document created only if missing, the file moved into the cache, the entry
   * removed. Throws the first step's error.
   *
   * @return [SendResult.DONE] once sent, or if the entry was removed meanwhile (e.g. discarded);
   *   [SendResult.FAILED] if the file of a picture or an audio is missing and its document doesn't
   *   exist, so nothing can send it.
   */
  private suspend fun attempt(circleId: String, mediaId: String): SendResult {
    val (item, bucket, file) = outbox.toSend(circleId, mediaId) ?: return SendResult.DONE
    val document = firestore.circleMediaCollection(circleId).document(mediaId)
    if (item !is MediaItem.Text) {
      if (file == null) return sentWithoutFile(circleId, item, document)
      // the outbox kept the circle's bucket: no need to read the circle
      val circle = CareCircle(id = circleId, storageBucket = bucket)
      // the rules would refuse it with "permission denied", which a send could retry forever
      val contentType = requireUploadable(circle, item, file)
      fileStorage.upload(circle, item.storagePath, file, contentType, item.authorId)
    }
    createIfMissing(document, item)
    recentlySent.remember(circleId, item)
    if (file != null) moveToCache(item, file)
    outbox.remove(circleId, mediaId)
    return SendResult.DONE
  }

  /**
   * What to do with an entry whose file is gone: if its document exists, an earlier attempt sent it
   * and moved its file into the cache, then couldn't remove the entry (failed or killed); the entry
   * is removed now. Otherwise nothing can send it: [SendResult.FAILED].
   */
  private suspend fun sentWithoutFile(
      circleId: String,
      item: MediaItem,
      document: DocumentReference,
  ): SendResult {
    // in a transaction, so that offline it fails (and is retried) instead of reading this phone's
    // copy, which may not know the document yet
    val sent = firestore.runTransaction { it.get(document).exists() }.await()
    if (!sent) {
      Log.w(TAG, "Media ${item.id} of $circleId lost its file before being sent")
      return SendResult.FAILED
    }
    recentlySent.remember(circleId, item)
    outbox.remove(circleId, item.id)
    return SendResult.DONE
  }

  /**
   * Creates [item]'s document unless it already exists: an earlier attempt may have created it, and
   * it may have changed since (e.g. its moderation status, or an edit), which must be kept. In a
   * transaction, which fails offline instead of keeping the write on the phone until later.
   */
  private suspend fun createIfMissing(document: DocumentReference, item: MediaItem) {
    firestore
        .runTransaction { transaction ->
          if (!transaction.get(document).exists()) transaction.set(document, item.toDocument())
        }
        .await()
  }

  /**
   * Moves [file], just sent, into the cache, so the media opens without a download. Failing only
   * costs a download later, so it is logged and ignored.
   */
  private suspend fun moveToCache(item: MediaItem, file: File) {
    try {
      cache.put(item.storagePath, file)
    } catch (e: IOException) {
      Log.w(TAG, "Couldn't keep the file of media ${item.id} in the cache", e)
    }
  }

  /**
   * Ends a failed attempt of [mediaId] of [circleId] in the outbox: [SendResult.RETRY] (a failure
   * that may go away) records a failed attempt, [SendResult.FAILED] (one retrying can't fix) marks
   * the entry failed. Returns the result the attempt gives.
   *
   * If the attempt no longer owns its entry (the outbox changes nothing): [SendResult.DONE] if the
   * entry is gone (e.g. discarded meanwhile), else [SendResult.RETRY] without counting. DONE would
   * end the job and leave the entry, e.g. put back to WAITING by another job, without any.
   */
  private suspend fun endFailedAttempt(
      circleId: String,
      mediaId: String,
      failure: SendResult,
  ): SendResult {
    // a run stopped at the same moment as the failure must not count it: it is a cancellation
    currentCoroutineContext().ensureActive()
    val ended =
        if (failure == SendResult.FAILED) {
          SendResult.FAILED.takeIf { outbox.markFailed(circleId, mediaId) }
        } else {
          outbox.recordFailedAttempt(circleId, mediaId, MediaSender.MAX_FAILED_ATTEMPTS)?.let {
            if (it >= MediaSender.MAX_FAILED_ATTEMPTS) SendResult.FAILED else failure
          }
        }
    return ended ?: if (outbox.get(circleId, mediaId) == null) SendResult.DONE else SendResult.RETRY
  }

  /**
   * After a send of [mediaId] of [circleId] ended by [cause] (a cancellation, an outbox write that
   * failed, or an [Error]), puts its entry back to [SendState.WAITING] if still
   * [SendState.SENDING], nothing counted. If that fails too, it is logged, and the send still ends
   * with [cause]: the entry stays [SendState.SENDING], its job retrying without counting ([send]),
   * until the next start of the app resets it and [MediaRepositoryFirebase.scheduleWaitingSends]
   * schedules it.
   */
  private suspend fun resetSendingQuietly(circleId: String, mediaId: String, cause: Throwable) {
    try {
      outbox.resetSending(circleId, mediaId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Couldn't put media $mediaId of $circleId back to waiting after $cause", e)
    }
  }

  /**
   * Whether the failed attempt that threw [error] may succeed later ([SendResult.RETRY]) or never
   * will ([SendResult.FAILED]): Firestore says the user isn't allowed (signed out, no longer a
   * member, or not the media's author), or the media is refused before anything is sent (e.g. an
   * empty file). Everything else may go away: network errors, Firebase unavailable or cancelling a
   * transfer itself (a `StorageException`, not a cancellation of the send), and unexpected errors.
   *
   * Storage's "not authorized" and "not authenticated" may go away too: when Storage can't get the
   * user's token (e.g. on a network that isn't really working yet), it sends the request without
   * it, and the rules refuse it. They are counted like the others, so a send Storage really refuses
   * still ends [SendResult.FAILED], after [MediaSender.MAX_FAILED_ATTEMPTS] attempts.
   */
  private fun toSendResult(error: Exception): SendResult {
    val permanent =
        when (error) {
          is FirebaseFirestoreException -> error.code in PERMANENT_FIRESTORE_CODES
          is IllegalArgumentException -> true
          else -> false
        }
    return if (permanent) SendResult.FAILED else SendResult.RETRY
  }

  private companion object {
    const val TAG = "MediaRepositoryFirebase"

    /** Firestore errors a send can't get past by trying again: the user isn't allowed. */
    val PERMANENT_FIRESTORE_CODES =
        setOf(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.UNAUTHENTICATED,
        )
  }
}
