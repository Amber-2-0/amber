// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.data.media.picture

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred

/**
 * An in-memory [CapturedPictureSource] for unit tests. No Android and no files are created.
 *
 * Every [newCaptureUri] returns a new URI, "content://capture/1", "content://capture/2", and so on.
 * [read] returns [files] for the URI, or [fallback] when a test didn't register one.
 *
 * @param fallback the file [read] returns for a URI that has no entry in [files].
 */
class FakeCapturedPictureSource(private val fallback: File = File("unused")) :
    CapturedPictureSource {

  /** The `keeping` argument of every [newCaptureUri] call, in order, so a test can count calls. */
  val kept = mutableListOf<String?>()

  /** Every URI passed to [discard], in order. */
  val discarded = mutableListOf<String>()

  /** The file [read] returns for a URI, for the URIs a test registers. */
  val files = mutableMapOf<String, File>()

  /** When set, [newCaptureUri] throws this after recording the call. */
  var failCreate: Exception? = null

  /** When true, [read] throws an [IOException]. */
  var failRead = false

  /** When set, [read] throws this instead of the [failRead] [IOException]. */
  var failReadWith: Exception? = null

  /** When set, [discard] throws this after recording the URI. */
  var failDiscard: Exception? = null

  /** When set, [newCaptureUri] suspends until this completes, after recording the call. */
  var createGate: CompletableDeferred<Unit>? = null

  /** When set, [read] suspends until this completes. */
  var readGate: CompletableDeferred<Unit>? = null

  private var next = 0

  override suspend fun newCaptureUri(keeping: String?): String {
    kept += keeping
    failCreate?.let { throw it }
    createGate?.await()
    return "content://capture/${++next}"
  }

  override suspend fun read(uri: String): PickedImage {
    readGate?.await()
    failReadWith?.let { throw it }
    if (failRead) throw IOException("unreadable")
    return PickedImage(files[uri] ?: fallback, 4, 6)
  }

  override suspend fun discard(uri: String) {
    discarded += uri
    failDiscard?.let { throw it }
  }
}
