// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor Agent.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import android.util.Log
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.read
import com.github.se.amber.data.helpers.circleMedia
import com.github.se.amber.data.helpers.newId
import com.github.se.amber.data.helpers.observeSnapshots
import com.github.se.amber.data.helpers.runEveryStep
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.hasStorageBucket
import com.github.se.amber.model.media.CircleMedia
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MediaStatus
import com.github.se.amber.model.media.OutboxEntry
import com.github.se.amber.model.media.SendState
import com.github.se.amber.model.media.isMediaOf
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * The app's [MediaRepository], keeping each media in up to four places:
 * - its details (a [MediaItem]: author, description, date, people shown...) in Firestore, the
 *   database, as one document at `careCircles/{circleId}/media/{mediaId}`;
 * - its file (photo or voice memo; a text has none) in Firebase Storage, in the circle's own
 *   bucket, through [fileStorage];
 * - a copy of each file already downloaded or sent from this phone, in [cache], so it also opens
 *   offline;
 * - each media added on this phone and not in Firebase yet, in [outbox], until its send succeeds.
 *
 * It is also the [MediaSender]: the background job, scheduled through [scheduler] for each media
 * added, calls [send] to move it from the outbox to Firebase. [scheduleWaitingSends] schedules
 * again those whose job was lost. Each [send] is handed to [FirebaseMediaSender].
 *
 * A media document holds the fields of [toDocument]. Once created, only its [EDITABLE_MEDIA_FIELDS]
 * can change.
 *
 * When [connectivityMonitor] says offline, [getMedia] reads the phone's copy only, so it answers at
 * once (see [read]).
 */
class FirebaseMediaRepository
internal constructor(
    private val fileStorage: MediaFileStorage,
    private val cache: MediaFileCache,
    private val outbox: MediaOutbox,
    private val firestore: FirebaseFirestore,
    private val scheduler: MediaSendScheduler,
    authRepository: AuthRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    /** The media sent and not in the Firestore list yet, for [observeCircleMedia]. */
    private val recentlySent: RecentlySentMedia = RecentlySentMedia(),
) :
    MediaRepository,
    // Its sends are made by FirebaseMediaSender; see [MediaSender.send]
    MediaSender by FirebaseMediaSender(
        fileStorage,
        cache,
        outbox,
        firestore,
        authRepository,
        recentlySent,
    ) {

  override fun newMediaId(circleId: String): String = firestore.newId()

  override fun observeApprovedMedia(circleId: String): Flow<List<MediaItem>> =
      mediaCollection(circleId)
          .whereEqualTo(MEDIA_STATUS_FIELD, MediaStatus.APPROVED.name)
          .orderBy(MEDIA_CREATED_AT_FIELD, Query.Direction.DESCENDING)
          .observeItems()

  override fun observeMediaShowing(circleId: String, shownId: String): Flow<List<MediaItem>> =
      mediaCollection(circleId)
          .whereArrayContains(MEDIA_SHOWN_IDS_FIELD, shownId)
          .orderBy(MEDIA_CREATED_AT_FIELD, Query.Direction.DESCENDING)
          .observeItems()

  /**
   * A media is listed as sent from the moment its send created its document: from [recentlySent]
   * until the Firestore list shows it, then from that list. Its outbox entry, if still there, is
   * then left out. So during a send, the media goes from one part to the other without ever being
   * missing from both, or in both.
   */
  override fun observeCircleMedia(circleId: String): Flow<List<CircleMedia>> =
      combine(outbox.observe(circleId), recentlySent.all, observeApprovedMedia(circleId)) {
              entries,
              allRecent,
              inFirestore ->
            val firestoreIds = inFirestore.mapTo(HashSet()) { it.id }
            val recent = allRecent[circleId].orEmpty()
            val shownByFirestore = recent.keys.filter { it in firestoreIds }
            // Trims recentlySent.
            if (shownByFirestore.isNotEmpty()) recentlySent.forget(circleId, shownByFirestore)
            val notInFirestoreYet = recent.values.filter { it.id !in firestoreIds }
            val sent =
                if (notInFirestoreYet.isEmpty()) inFirestore
                else (notInFirestoreYet + inFirestore).sortedByDescending { it.createdAt }
            val sentIds = firestoreIds + notInFirestoreYet.map { it.id }
            // the outbox lists oldest first
            val unsent =
                entries
                    .asReversed()
                    .filter { it.item.id !in sentIds }
                    .map { CircleMedia(it.item, it.state) }
            unsent + sent.map { CircleMedia(it, sendState = null) }
          }
          // forgetting a recently sent media emits the same list again
          .distinctUntilChanged()

  override suspend fun getMedia(circleId: String, mediaId: String): Result<MediaItem?> =
      mediaResultOf {
        mediaDocument(circleId, mediaId).read(connectivityMonitor).toMediaItem()
      }

  /**
   * What the security rules check is checked here first (as far as the phone can: not that the user
   * is a member of [circle]), so a media they would refuse never waits in the outbox. [send] checks
   * again that the signed-in user is [MediaItem.authorId], because that user can change before the
   * job runs. Membership is still only checked by the rules.
   *
   * If scheduling its send fails once the media is saved, the call still returns normally: the
   * media is saved, and [scheduleWaitingSends] schedules it at the next start of the app.
   */
  override suspend fun addMedia(circle: CareCircle, item: MediaItem, file: File?): Result<Unit> =
      mediaResultOf {
        // when the media is sent, both the Storage and the Firestore rules refuse it unless its
        // authorId is the signed-in user's uid; a blank one could never be sent
        require(item.authorId.isNotBlank()) { "Media ${item.id} has no author" }
        if (item is MediaItem.Text) {
          require(file == null) { "Media ${item.id} is a text: it has no file" }
          require(item.storagePath.isEmpty()) {
            "Text ${item.id} has a storagePath: ${item.storagePath}"
          }
        } else {
          requireNotNull(file) { "Media ${item.id} needs its file" }
          require(file.isFile) { "No file to add at $file" }
          requireUploadable(circle, item, file)
          require(circle.hasStorageBucket) { "Storage is not ready for care circle ${circle.id}" }
        }
        outbox.add(circle, item, file)
        try {
          scheduler.schedule(circle.id, item.id)
        } catch (e: Exception) {
          // throwing would tell the caller nothing was saved, and adding it again would be refused
          Log.w(
              TAG,
              "Couldn't schedule the send of media ${item.id}; it waits for the next start",
              e,
          )
        }
      }

  /**
   * Schedules the send of every [SendState.WAITING] media of the outbox, of every circle; no effect
   * on those already scheduled ([MediaSendScheduler.schedule]). Repairs entries left without a job:
   * the app killed between saving a media and scheduling its send, a job ended while its entry
   * could not be updated, or WorkManager's own data lost. [SendState.FAILED] media are left alone:
   * they are sent again only through [retrySend]. Called by
   * [com.github.se.amber.data.media.MediaRepositoryProvider] once, when it builds the repository.
   *
   * @throws IOException if the outbox can't be read.
   */
  suspend fun scheduleWaitingSends() {
    for ((circleId, mediaId) in outbox.waitingIds()) scheduler.schedule(circleId, mediaId)
  }

  override fun observeOutbox(circleId: String): Flow<List<OutboxEntry>> = outbox.observe(circleId)

  override suspend fun retrySend(circleId: String, mediaId: String): Result<Unit> = mediaResultOf {
    // only the call that moved the entry back schedules: a second tap must not replace that send
    if (outbox.retry(circleId, mediaId)) scheduler.reschedule(circleId, mediaId)
  }

  override suspend fun discardUnsent(circleId: String, mediaId: String): Result<Unit> =
      mediaResultOf {
        scheduler.cancel(circleId, mediaId)
        outbox.remove(circleId, mediaId)
      }

  /**
   * Done in a Firestore transaction: a group of reads and writes that Firebase applies together or
   * not at all, and only with a connection. Here it checks that the document exists, then updates
   * it. Without the transaction, an update made offline would be kept on the phone and sent once
   * back online, and the call would wait until then, however long that takes; with it, the call
   * fails offline instead.
   *
   * A media that no longer exists (e.g. deleted from another phone) fails with NOT_FOUND: it is
   * never created again. Only the [EDITABLE_MEDIA_FIELDS] of [item] are written, over the existing
   * ones (an `update`, not a replacement): its author, file, type, status and creation time are
   * left as stored, even if [item] is an older copy, and the security rules refuse any change to
   * them.
   */
  override suspend fun updateMedia(circleId: String, item: MediaItem): Result<Unit> =
      mediaResultOf {
        val document = mediaDocument(circleId, item.id)
        firestore
            .runTransaction { transaction ->
              if (!transaction.get(document).exists()) {
                throw FirebaseFirestoreException(
                    "Media ${item.id} of care circle $circleId doesn't exist",
                    FirebaseFirestoreException.Code.NOT_FOUND,
                )
              }
              transaction.update(
                  document,
                  item.toDocument().filterKeys { it in EDITABLE_MEDIA_FIELDS },
              )
            }
            .await()
      }

  /**
   * Three steps, in this order: the document, the file in Storage, then the copy on this phone.
   * With the document deleted first, Firebase never keeps a media document whose file is gone: if
   * the call stops halfway, what is left is a file no document points at, never the reverse.
   *
   * What could make a step refuse the call (a media of another circle, a circle without a bucket
   * yet) is checked before the first step, so a refused call deletes nothing.
   *
   * The document is deleted in a transaction, as in [updateMedia], so that offline the call fails.
   * A plain delete would remove the media from this phone's lists right away, but reach Firebase
   * only once back online, and the call would wait until then.
   *
   * If a step fails, calling it again finishes the job: a document already deleted is skipped
   * (Firebase would refuse to delete it: its rules check the document's author, and there is none),
   * and a file already deleted isn't an error ([MediaFileStorage.delete]).
   */
  override suspend fun deleteMedia(circle: CareCircle, item: MediaItem): Result<Unit> =
      mediaResultOf {
        val hasFile = item !is MediaItem.Text
        if (hasFile) {
          requireMediaOf(circle, item)
          // fileStorage.delete checks it too, but only after the document is deleted: too late
          require(circle.hasStorageBucket) { "Storage is not ready for care circle ${circle.id}" }
        }
        val document = mediaDocument(circle.id, item.id)
        firestore
            .runTransaction { transaction ->
              // missing: an earlier call deleted it, and the file is deleted below. Not yet true
              // for a media still in the outbox (see MediaRepository.deleteMedia): its file may
              // already be uploaded while its document isn't written yet, so this would delete a
              // send under way
              if (transaction.get(document).exists()) transaction.delete(document)
            }
            .await()
        recentlySent.forget(circle.id, listOf(item.id))
        if (hasFile) {
          fileStorage.delete(circle, item.storagePath)
          cache.evict(item.storagePath)
        }
      }

  override suspend fun getFile(circle: CareCircle, item: MediaItem): Result<File> = mediaResultOf {
    fileOf(circle, item)
  }

  private suspend fun fileOf(circle: CareCircle, item: MediaItem): File {
    require(item !is MediaItem.Text) { "Media ${item.id} is a text: it has no file" }
    requireMediaOf(circle, item)
    // null too once its send moved the file into the cache, where the next line finds it
    outbox.fileOf(circle.id, item.id)?.let {
      return it
    }
    return cache.getFile(item.storagePath) { fileStorage.download(circle, item.storagePath, it) }
  }

  /**
   * The sends are cancelled first, though a send already under way may still finish: what it leaves
   * behind is cleared all the same. The outbox is cleared before the cache, so its files are gone
   * before a send could move them there, and the cache refuses a file moved in after its clear.
   */
  override suspend fun clearLocalMedia(circleId: String): Result<Unit> = mediaResultOf {
    // checked first, so a bad id clears nothing: the outbox and the cache don't refuse the same ids
    require(
        circleId.isNotBlank() &&
            circleId != "." &&
            circleId != ".." &&
            '/' !in circleId &&
            '_' !in circleId
    ) {
      "Invalid circleId: \"$circleId\""
    }
    recentlySent.forget(circleId)
    runEveryStep(
        { scheduler.cancelCircle(circleId) },
        { outbox.clear(circleId) },
        { cache.clearCircle(circleId) },
    )
  }

  override suspend fun clearLocalMedia(): Result<Unit> = mediaResultOf {
    recentlySent.forgetAll()
    runEveryStep({ scheduler.cancelAll() }, { outbox.clear() }, { cache.clear() })
  }

  /**
   * The media of a circle in Firestore.
   *
   * @param circleId the circle's id
   */
  private fun mediaCollection(circleId: String): CollectionReference =
      firestore.circleMedia(circleId)

  /**
   * One media's document in Firestore, whether it exists or not.
   *
   * @param circleId the id of the circle the media belongs to
   * @param mediaId the media's id
   */
  private fun mediaDocument(circleId: String, mediaId: String): DocumentReference =
      mediaCollection(circleId).document(mediaId)

  /**
   * Watches the media this query finds: emits the list at once, then again each time one of them is
   * added, changed or removed, until the collector stops. It ends with Firebase's error, as
   * explained in [observeSnapshots].
   */
  private fun Query.observeItems(): Flow<List<MediaItem>> =
      observeSnapshots().map { snapshot -> snapshot.documents.mapNotNull { it.toMediaItem() } }

  /**
   * Checks the media's file is stored under this circle, before its file is deleted or read.
   *
   * @param circle the circle the file is looked for in
   * @param item the media whose file is wanted
   * @throws IllegalArgumentException if its file belongs to another circle
   */
  private fun requireMediaOf(circle: CareCircle, item: MediaItem) {
    // a file of another circle would be looked for in this circle's bucket, where its rules refuse
    // it, and its copy on the phone would be missed by clearLocalMedia(circle.id)
    require(item.isMediaOf(circle.id)) {
      "Media ${item.id} (${item.storagePath}) isn't a media of care circle ${circle.id}"
    }
  }

  private companion object {
    const val TAG = "FirebaseMediaRepository"
  }
}
