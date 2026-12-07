// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import android.util.Log
import com.github.se.amber.model.media.OutboxEntry
import com.github.se.amber.model.media.SendState
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import org.json.JSONArray
import org.json.JSONObject

/**
 * What [MediaOutbox] keeps of one media: its [entry], as [MediaOutbox.observe] and
 * [MediaOutbox.get] show it, and what only the outbox and the send see: the [storageBucket] its
 * file goes to, and how many of its send attempts failed in a row.
 */
internal data class OutboxRecord(
    val entry: OutboxEntry,
    val storageBucket: String,
    val failedAttempts: Int = 0,
) {
  /** This record with its entry in [state], and the same bucket and failed-attempt count. */
  fun withState(state: SendState) = copy(entry = entry.copy(state = state))
}

/**
 * The files of [MediaOutbox] on disk (see its documentation for the layout). Knows how to read and
 * write them, never what their states mean. Not thread-safe: [MediaOutbox] calls it under its lock
 * only.
 *
 * @param dir the outbox folder; created if missing.
 */
internal class OutboxStore(private val dir: File) {

  /**
   * Reads every record from disk, by circleId then mediaId, and deletes what an interrupted call
   * left behind: `.tmp` files, and `.bin` files without their `.json`. A record that can't be read
   * (e.g. written by a newer app version) is skipped and left on disk.
   */
  fun readAll(): Map<String, Map<String, OutboxRecord>> {
    dir.mkdirs()
    val all = mutableMapOf<String, Map<String, OutboxRecord>>()
    for (folder in dir.listFiles { f -> f.isDirectory }.orEmpty()) {
      val circleId = folder.name
      val files = folder.listFiles().orEmpty()
      val ids = files.filter { it.name.endsWith(JSON) }.map { it.name.removeSuffix(JSON) }.toSet()
      for (leftover in files) {
        val orphanBin = leftover.name.endsWith(BIN) && leftover.name.removeSuffix(BIN) !in ids
        val isLeftover = leftover.name.endsWith(TMP) || orphanBin
        if (isLeftover && !leftover.delete() && leftover.exists()) {
          // only wasted space, never an entry: tried again at the next start
          Log.w(TAG, "Couldn't delete the leftover ${leftover.name} of the outbox")
        }
      }
      val circleRecords =
          ids.mapNotNull { mediaId -> readRecord(circleId, mediaId)?.let { mediaId to it } }.toMap()
      if (circleRecords.isNotEmpty()) all[circleId] = circleRecords
    }
    return all
  }

  /**
   * The record stored in `{mediaId}.json`, or null (logged) if it can't be read. A missing or
   * invalid failed-attempt count reads as 0, a missing or invalid bucket as blank (entries written
   * before the bucket was kept).
   */
  private fun readRecord(circleId: String, mediaId: String): OutboxRecord? {
    val record =
        try {
          val json = JSONObject(jsonFile(circleId, mediaId).readText())
          val state = SendState.entries.find { it.name == json.optString(STATE) }
          val item = mediaItemFromMap(mediaId, json.getJSONObject(ITEM).toMap())
          val failedAttempts = json.optInt(FAILED_ATTEMPTS, 0).coerceAtLeast(0)
          val storageBucket = json.opt(STORAGE_BUCKET) as? String ?: ""
          if (state != null && item != null) {
            OutboxRecord(OutboxEntry(item, state), storageBucket, failedAttempts)
          } else {
            null
          }
        } catch (e: Exception) { // unreadable file or malformed JSON
          Log.w(TAG, "Couldn't read outbox entry $mediaId", e)
          return null
        }
    if (record == null) Log.w(TAG, "Couldn't read outbox entry $mediaId: unknown type or state")
    return record
  }

  /**
   * The `.json` text of [record].
   *
   * @throws org.json.JSONException if it can't be written as JSON (e.g. a NaN latitude).
   */
  fun recordJson(record: OutboxRecord): String =
      JSONObject()
          .put(STATE, record.entry.state.name)
          .put(FAILED_ATTEMPTS, record.failedAttempts)
          .put(STORAGE_BUCKET, record.storageBucket)
          .put(ITEM, record.entry.item.toMap().toJson())
          .toString()

  /** Writes [record], a media of [circleId], to its `.json`, replacing the previous one at once. */
  fun writeRecord(circleId: String, record: OutboxRecord) =
      writeJson(circleId, record.entry.item.id, recordJson(record))

  /**
   * Writes [json] to the `.json` of [mediaId] in the folder of [circleId], created if missing, and
   * replaces the previous one at once.
   */
  fun writeJson(circleId: String, mediaId: String, json: String) {
    val folder = File(dir, circleId).apply { mkdirs() }
    moveIntoPlace(folder, jsonFile(circleId, mediaId)) { it.writeText(json) }
  }

  /**
   * Fills a new `.tmp` file of [folder] with [fill], then renames it to [target], replacing it.
   * Both are in [folder], so the rename is atomic: [target] is either the old file or the new one.
   */
  private fun moveIntoPlace(folder: File, target: File, fill: (File) -> Unit) {
    val temp = File.createTempFile("entry", TMP, folder)
    try {
      fill(temp)
      Files.move(temp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    } finally {
      temp.delete() // NOSONAR: no-op once renamed; a leftover is removed at the next start
    }
  }

  /**
   * Moves [file] in as the `.bin` of [mediaId], in the folder of [circleId]. Through a temporary
   * file first: across storage volumes a move is really a copy, and a half-copied file must never
   * appear under its name.
   *
   * @param onMoved told where [file] is each time it moves, so a failed add can give it back.
   * @throws IOException if it can't be moved; [file] is then where [onMoved] last said, or where it
   *   was if [onMoved] wasn't called.
   */
  fun moveIn(circleId: String, mediaId: String, file: File, onMoved: (File) -> Unit) {
    val folder = File(dir, circleId).apply { mkdirs() }
    val temp = File.createTempFile("entry", TMP, folder)
    try {
      Files.move(file.toPath(), temp.toPath(), REPLACE_EXISTING)
    } catch (e: Exception) {
      temp.delete() // NOSONAR: a failed move leaves file where it was; a leftover is removed
      throw e
    }
    onMoved(temp)
    val bin = binFile(circleId, mediaId)
    Files.move(temp.toPath(), bin.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    onMoved(bin)
  }

  /**
   * Moves the file of a failed add of [mediaId] back from [moved] to [source], where the caller had
   * it. If even that fails, the file is lost: it is logged with [mediaId], and the reason is added
   * to [cause].
   */
  fun giveBack(moved: File, source: File, mediaId: String, cause: Exception) {
    try {
      Files.move(moved.toPath(), source.toPath(), REPLACE_EXISTING)
    } catch (e: Exception) {
      cause.addSuppressed(e)
      // its copy in the outbox is a leftover now, removed at the next start
      Log.e(TAG, "Couldn't give back the file of media $mediaId after a failed add: it is lost", e)
    }
  }

  /**
   * Deletes the files of [mediaId] of [circleId]: the `.json` first, since once it is gone a `.bin`
   * left alone is no longer an entry.
   *
   * @throws IOException if some are still there.
   */
  fun delete(circleId: String, mediaId: String) =
      deleteFiles(listOf(jsonFile(circleId, mediaId), binFile(circleId, mediaId)))

  /**
   * Deletes the folder of [circleId] and everything in it, trying every file.
   *
   * @throws IOException if some files are left.
   */
  fun deleteCircle(circleId: String) = deleteFolders(listOf(File(dir, circleId)))

  /** Deletes the folder of every circle, like [deleteCircle] for each. */
  fun deleteEveryCircle() = deleteFolders(dir.listFiles { f -> f.isDirectory }.orEmpty().asList())

  /**
   * Deletes the files of [folders], then the folders themselves, even if some files fail.
   *
   * @throws IOException if some files are left.
   */
  private fun deleteFolders(folders: List<File>) {
    val files = folders.flatMap { it.listFiles().orEmpty().asList() }
    try {
      deleteFiles(files)
    } finally {
      folders.forEach { it.delete() } // NOSONAR: an empty folder left behind is harmless
    }
  }

  /**
   * Deletes each of [files], trying them all even if some fail.
   *
   * @throws IOException if some still exist afterwards.
   */
  private fun deleteFiles(files: List<File>) {
    // File.delete() also returns false when the file was already gone, which is fine
    val left = files.filter { !it.delete() && it.exists() }
    if (left.isNotEmpty()) {
      throw IOException("Could not delete ${left.size} outbox file(s), e.g. ${left.first()}")
    }
  }

  /** Whether the `.json` of [mediaId] of [circleId] is still on disk. */
  fun exists(circleId: String, mediaId: String): Boolean = jsonFile(circleId, mediaId).exists()

  /** The `.bin` of [mediaId] of [circleId], or null if it has none. */
  fun binOf(circleId: String, mediaId: String): File? =
      binFile(circleId, mediaId).takeIf { it.exists() }

  /** Where the `.json` of [mediaId] of [circleId] is, whether or not it exists. */
  private fun jsonFile(circleId: String, mediaId: String) =
      File(File(dir, circleId), mediaId + JSON)

  /** Where the `.bin` of [mediaId] of [circleId] is, whether or not it exists. */
  private fun binFile(circleId: String, mediaId: String) = File(File(dir, circleId), mediaId + BIN)

  private companion object {
    const val TAG = "OutboxStore"
    const val JSON = ".json"
    const val BIN = ".bin"
    const val TMP = ".tmp"
    const val STATE = "state"
    const val FAILED_ATTEMPTS = "failedAttempts"
    const val STORAGE_BUCKET = "storageBucket"
    const val ITEM = "item"

    /** [toMap]'s values as JSON: nested maps become objects, lists arrays, null is left out. */
    fun Map<String, Any?>.toJson(): JSONObject =
        JSONObject().also { json ->
          for ((key, value) in this) if (value != null) json.put(key, value.toJsonValue())
        }

    /** This value of [toMap] as JSON, the way [toJson] writes each value. */
    fun Any.toJsonValue(): Any =
        when (this) {
          is Map<*, *> -> entries.associate { (k, v) -> k.toString() to v }.toJson()
          is List<*> ->
              JSONArray().also { array -> filterNotNull().forEach { array.put(it.toJsonValue()) } }
          else -> this
        }

    /** The plain values of this JSON object, the reverse of [toJson]. */
    fun JSONObject.toMap(): Map<String, Any?> =
        keys().asSequence().associateWith { fromJsonValue(get(it)) }

    /**
     * The plain value of a JSON [value]: null for `JSONObject.NULL`, maps and lists for the rest.
     */
    fun fromJsonValue(value: Any?): Any? =
        when (value) {
          JSONObject.NULL -> null
          is JSONObject -> value.toMap()
          is JSONArray -> (0 until value.length()).map { fromJsonValue(value.get(it)) }
          else -> value
        }
  }
}
