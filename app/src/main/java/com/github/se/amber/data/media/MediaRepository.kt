// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.CircleMedia
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MediaStatus
import com.github.se.amber.model.media.OutboxEntry
import java.io.File
import kotlinx.coroutines.flow.Flow

/**
 * The media of the care circles: their details ([MediaItem]) and their files. The only media
 * service ViewModels call: they receive it through their constructor, and their factory takes the
 * app's instance from [MediaRepositoryProvider]. Being an interface, it can be replaced by a fake
 * in tests.
 *
 * A media added on this phone first waits in the outbox, pending its send to Firebase: until it is
 * sent, it is listed by [observeOutbox], not by [observeApprovedMedia] or [observeMediaShowing].
 * During its send, these lists may for a moment both show it, or neither: its Firestore document is
 * created before it leaves the outbox, but the Firestore lists learn of the document only once the
 * server sends it back. A screen showing both kinds uses [observeCircleMedia], which lists it
 * exactly once throughout.
 *
 * Calls that may touch a file take the whole [CareCircle], since its files live in its own Storage
 * bucket ([CareCircle.storageBucket]); those that need the bucket fail with
 * [MediaError.InvalidMedia] while it isn't assigned yet. Every failure is a [MediaError]; a
 * cancellation is still thrown. A [MediaItem.Text] has no file: its content is its text.
 */
interface MediaRepository {

  /** A new mediaId for [circleId], generated on the device, so it also works offline. */
  fun newMediaId(circleId: String): String

  /**
   * The media of [circleId] the patient may see ([MediaStatus.APPROVED]), newest first. Emits the
   * list at once, then again whenever a media is added, changed or removed. Offline, it lists the
   * media this phone has already loaded, and catches up once back online. A media this app version
   * can't read (e.g. a kind of media added by a newer version) is left out.
   *
   * If Firebase refuses to answer (e.g. permission denied after the user left the circle), the flow
   * stops with that error. Handle it in the ViewModel (e.g. with `catch`, to show an error state):
   * an error nobody catches crashes the app.
   */
  fun observeApprovedMedia(circleId: String): Flow<List<MediaItem>>

  /**
   * The media of [circleId] whose [MediaItem.shownIds] contain [shownId] (a member uid or a
   * personId of [CareCircle.people]), newest first. Behaves like [observeApprovedMedia]: emits
   * again on every change, works offline with what is loaded, and stops with an error to catch.
   *
   * Unlike [observeApprovedMedia], it lists media of every [MediaStatus]. Today every media is
   * approved, but once moderation exists, a screen showing these to the patient must keep only the
   * [MediaStatus.APPROVED] ones.
   */
  fun observeMediaShowing(circleId: String, shownId: String): Flow<List<MediaItem>>

  /**
   * The media of [circleId] a gallery shows: first those added on this phone and not sent yet
   * ([observeOutbox]), then those in Firebase ([observeApprovedMedia]), each part newest first.
   * Emits again whenever either part changes.
   *
   * A media being sent is listed once, as in Firebase, as soon as its document is there (even
   * before [observeApprovedMedia] shows it), so a list keyed by mediaId never sees the same key
   * twice, and never loses a media between the two parts.
   *
   * Like [observeApprovedMedia], the flow stops with the error if Firebase refuses to answer, and
   * the unsent part stops with it: handle it in the ViewModel (e.g. with `catch`).
   */
  fun observeCircleMedia(circleId: String): Flow<List<CircleMedia>>

  /**
   * The media [mediaId] of [circleId], read once; or null if it doesn't exist (e.g. it was
   * deleted), is still in the outbox, or can't be read by this app version. Offline, it returns the
   * copy this phone already loaded.
   *
   * Fails with a [MediaError] if Firebase refuses it, or the media must be fetched while offline.
   */
  suspend fun getMedia(circleId: String, mediaId: String): Result<MediaItem?>

  /**
   * Adds [item] to [circle]. Returns as soon as it is saved in the outbox on the phone, even
   * offline: this doesn't mean it is in Firebase yet. It is sent later in the background, its file
   * first, then its details, so a Firestore document never points at a missing Storage file. If
   * sending keeps failing, it ends [SendState.FAILED] (see [observeOutbox]).
   *
   * [item]'s id comes from [newMediaId], and its authorId is the signed-in user's uid: Firebase
   * checks it when the media is sent. [file] holds its bytes:
   * - for a [MediaItem.Picture] or a [MediaItem.Audio], required, between 1 byte and 25 MiB, and
   *   [item]'s storagePath must be in [circle]'s media folder, ending with .jpg, .png or .m4a;
   * - for a [MediaItem.Text], null: its content is its text, and its storagePath stays empty.
   *
   * [file] is moved into the outbox: pass a file the app owns, and don't use it afterwards.
   *
   * Fails with [MediaError.InvalidMedia] if [item]'s authorId is blank; if [file] is null, doesn't
   * exist or has the wrong size for a media that needs one, or is given for a [MediaItem.Text]; if
   * [item]'s storagePath doesn't follow the rules above; if [item] has a file and [circle]'s bucket
   * isn't assigned yet; or if [item] is already in the outbox. Fails with [MediaError.LocalStorage]
   * if the media can't be saved on the phone (e.g. disk full). Fails with [MediaError.LocalStorage]
   * if [item] can't be saved as JSON (e.g. a NaN latitude).
   */
  suspend fun addMedia(circle: CareCircle, item: MediaItem, file: File?): Result<Unit>

  /**
   * The media of [circleId] added on this phone and not sent yet, oldest first. Emits again
   * whenever one is added, changes [SendState] or leaves the outbox (once sent or discarded).
   */
  fun observeOutbox(circleId: String): Flow<List<OutboxEntry>>

  /**
   * Puts the media [mediaId] of [circleId] whose send failed ([SendState.FAILED]) back to
   * [SendState.WAITING] and schedules its send again, with a new series of attempts; returns
   * without waiting for it. No effect if it isn't in the outbox or hasn't failed.
   *
   * Fails with [MediaError.LocalStorage] if the change can't be saved on the phone; the media then
   * stays [SendState.FAILED].
   */
  suspend fun retrySend(circleId: String, mediaId: String): Result<Unit>

  /**
   * Removes the media [mediaId] of [circleId] from the outbox, with its file if it has one, and
   * cancels its send. No effect if it isn't in the outbox.
   *
   * The media is then lost, so ask the user first. Except if its send was already under way
   * ([SendState.SENDING]): cancelling may come too late, and the media may still reach Firebase. It
   * then appears in [observeApprovedMedia] and can be removed with [deleteMedia].
   *
   * Fails with [MediaError.LocalStorage] if its file can't be deleted.
   */
  suspend fun discardUnsent(circleId: String, mediaId: String): Result<Unit>

  /**
   * Saves [item]'s new details in [circleId]: its description, date, location, people shown
   * ([MediaItem.shownIds]), [MediaItem.authorizedIds], and a text's text or an audio's transcript.
   * Nothing else changes, whatever [item] holds: its author, file, type, status and creation time
   * stay as stored. Needs a connection: it returns once Firebase has saved them, and fails offline
   * instead of waiting for the connection. Not defined yet for a media still in the outbox.
   *
   * Fails with a [MediaError] if Firebase refuses it (only [item]'s author may edit it), can't be
   * reached, or [item] no longer exists (e.g. deleted meanwhile: it isn't created again).
   */
  suspend fun updateMedia(circleId: String, item: MediaItem): Result<Unit>

  /**
   * Deletes [item] from [circle]: its details first, then, if it has a file, the file and its copy
   * on this phone. In that order, Firebase never keeps a media whose file is gone. Needs a
   * connection: offline, it fails instead of waiting for the connection. If it fails halfway (e.g.
   * the connection drops after the details are deleted), call it again: it finishes the job. Not
   * defined yet for a media still in the outbox.
   *
   * Fails with [MediaError.InvalidMedia] if [item] has a file and either isn't a media of [circle]
   * or [circle]'s bucket isn't assigned yet. Fails with a [MediaError] if Firebase refuses it (only
   * [item]'s author may delete it) or can't be reached.
   */
  suspend fun deleteMedia(circle: CareCircle, item: MediaItem): Result<Unit>

  /**
   * The local copy of [item]'s file: the outbox's one if it isn't sent yet, else the cached one,
   * downloaded from [circle]'s bucket only if it isn't cached, so media already loaded also opens
   * offline. Open it right away rather than keeping the [File]: it may be evicted later to make
   * room, and an unsent media's file moves from the outbox to the cache once it is sent. A file
   * already opened stays readable after either. If it is gone when opened (moved or evicted at that
   * moment), call getFile again: it returns where the file is now.
   *
   * Fails with [MediaError.InvalidMedia] if [item] is a [MediaItem.Text] (it has no file), isn't a
   * media of [circle], or its file must be downloaded while [circle]'s bucket isn't assigned yet.
   * Fails with a [MediaError] if its file must be downloaded and the download fails (e.g. offline).
   */
  suspend fun getFile(circle: CareCircle, item: MediaItem): Result<File>

  /**
   * Deletes the media of [circleId] kept on the phone: its cached files and its unsent media, whose
   * sends are cancelled. Nothing already in Firebase is deleted. Call it when the user leaves that
   * circle.
   *
   * Unsent media is lost (except a send already under way, as for [discardUnsent]), so warn the
   * user first if [observeOutbox] isn't empty.
   *
   * Fails with [MediaError.InvalidMedia] if [circleId] isn't a valid circle id (blank, or
   * containing '/' or '_'). Fails with [MediaError.LocalStorage] if some files can't be deleted:
   * that circle's private media may then still be on the device, so report it rather than ignore
   * it.
   */
  suspend fun clearLocalMedia(circleId: String): Result<Unit>

  /**
   * Deletes all media kept on the phone, for every circle, like `clearLocalMedia(circleId)`. Call
   * it on sign-out.
   *
   * Fails with [MediaError.LocalStorage] if some files can't be deleted: private media may then
   * still be on the device, so report it rather than ignore it.
   */
  suspend fun clearLocalMedia(): Result<Unit>
}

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
