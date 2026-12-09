// Written by Alaabrine, with assistance from Cursor Agent.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.hasStorageBucket
import java.io.File
import kotlinx.coroutines.CompletableDeferred

/**
 * An in-memory [PersonPhotoRepository] for unit tests. No Firebase.
 *
 * [calls] records every call, in order: "setPhoto {circleId}:{personId}", "getPhotoFile
 * {circleId}:{storagePath}", "savePendingPhoto", "uploadPendingPhoto {circleId}",
 * "removePendingPhoto", or "clearLocalPhotos". [pendingPhoto] returns the pending file without
 * recording a call. A photo passed to [setPhoto] is kept under the path it records in [photos] and
 * [files], and [getPhotoFile] returns that file. A later [setPhoto] for the same person drops the
 * previous path, because the contract deletes the previous photo. [savePendingPhoto] keeps its file
 * (or [pendingCopy] when set) in [pendingPhoto] and returns it, until [uploadPendingPhoto] stores
 * it (only when the circle has a bucket), or [removePendingPhoto] or [clearLocalPhotos] drops it.
 * Set [error] to make every call fail with it and change nothing: [clearLocalPhotos] throws it, and
 * the others return it. Set [saveFailure] or [uploadFailure] to make that one call throw instead of
 * returning a failure.
 */
class FakePersonPhotoRepository : PersonPhotoRepository {

  /** Every call, in order. */
  val calls = mutableListOf<String>()

  /** When set, every call fails with this and stores nothing. */
  var error: PersonPhotoError? = null

  /** Circle id to the person ids and the storage paths written by [setPhoto]. */
  val photos = mutableMapOf<String, MutableMap<String, String>>()

  /** Storage path to the file [setPhoto] stored, or one a test put here for [getPhotoFile]. */
  val files = mutableMapOf<String, File>()

  /** The circle passed to the last [getPhotoFile], so a test can check the bucket. */
  var lastCircle: CareCircle? = null

  /** The file from the last successful [savePendingPhoto], or null when there is none. */
  var pendingPhoto: File? = null

  /**
   * Where [savePendingPhoto] keeps its copy, as the real repository's single pending file. No bytes
   * are copied. When null, the saved file itself stands for the copy.
   */
  var pendingCopy: File? = null

  /** When set, [uploadPendingPhoto] throws this instead of returning a failure. */
  var uploadFailure: Throwable? = null

  /** When set, [savePendingPhoto] throws this instead of returning a failure. */
  var saveFailure: Throwable? = null

  /** When set, [uploadPendingPhoto] suspends until this completes. */
  var uploadGate: CompletableDeferred<Unit>? = null

  private var nextPhotoId = 0

  override suspend fun setPhoto(circle: CareCircle, personId: String, file: File): Result<Unit> =
      call("setPhoto ${circle.id}:$personId") {
        val people = photos.getOrPut(circle.id) { mutableMapOf() }
        val previous = people[personId]
        val storagePath = "careCircles/${circle.id}/people/$personId/${++nextPhotoId}.jpg"
        people[personId] = storagePath
        if (previous != null) files.remove(previous)
        files[storagePath] = file
      }

  override suspend fun getPhotoFile(circle: CareCircle, storagePath: String): Result<File> =
      call("getPhotoFile ${circle.id}:$storagePath") {
        lastCircle = circle
        files[storagePath]
            ?: throw PersonPhotoError.Unknown(IllegalStateException("No photo at $storagePath"))
      }

  override suspend fun savePendingPhoto(file: File): Result<File> {
    saveFailure?.let {
      calls += "savePendingPhoto"
      throw it
    }
    return call("savePendingPhoto") {
      val kept = pendingCopy ?: file
      pendingPhoto = kept
      kept
    }
  }

  override suspend fun uploadPendingPhoto(circle: CareCircle): Result<Unit> {
    uploadGate?.await()
    uploadFailure?.let {
      calls += "uploadPendingPhoto ${circle.id}"
      throw it
    }
    return call("uploadPendingPhoto ${circle.id}") {
      val file = pendingPhoto
      // A circle with no bucket keeps the file, as the real repository does.
      if (file != null && circle.hasStorageBucket) {
        val storagePath = "careCircles/${circle.id}/people/pending/${++nextPhotoId}.jpg"
        photos.getOrPut(circle.id) { mutableMapOf() }["pending"] = storagePath
        files[storagePath] = file
        pendingPhoto = null
      }
    }
  }

  override suspend fun pendingPhoto(): File? = pendingPhoto

  override suspend fun removePendingPhoto(): Result<Unit> =
      call("removePendingPhoto") { pendingPhoto = null }

  override suspend fun clearLocalPhotos() {
    record("clearLocalPhotos")
    photos.clear()
    files.clear()
    pendingPhoto = null
  }

  /** Records [name], then runs [body]. [error] fails the call before [body] changes anything. */
  private inline fun <T> call(name: String, body: () -> T): Result<T> =
      try {
        record(name)
        Result.success(body())
      } catch (failure: PersonPhotoError) {
        Result.failure(failure)
      }

  private fun record(name: String) {
    calls += name
    error?.let { throw it }
  }
}
