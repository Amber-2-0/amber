// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Deletes this file.
 *
 * @return true if it is gone, also when it was already gone: `File.delete()` alone returns false
 *   then.
 */
fun File.deleteIfPresent(): Boolean = delete() || !exists()

/**
 * Deletes this file, and logs [message] if it is still there. For a file whose leftover only wastes
 * space, and is deleted later.
 */
fun File.deleteOrWarn(tag: String, message: String = "Couldn't delete $name") {
  if (!deleteIfPresent()) Log.w(tag, message)
}

/**
 * Deletes each of [files], trying them all even if some fail.
 *
 * @param kind what the files are, for the message, e.g. "outbox".
 * @throws IOException if some are still there afterwards, naming how many and the first one.
 */
fun deleteAll(files: List<File>, kind: String) {
  val left = files.filterNot { it.deleteIfPresent() }
  if (left.isNotEmpty()) {
    throw IOException("Could not delete ${left.size} $kind file(s), e.g. ${left.first()}")
  }
}

/** The end of the name of a temporary file, e.g. one [writeAtomically] writes before the move. */
const val TEMPORARY_SUFFIX = ".tmp"

/**
 * Writes this file in one step: [fill] writes a new temporary file of the same folder, which then
 * replaces this file. The file is either the old one or the new one, never half written. The
 * temporary file is deleted even if [fill] or the move fails; if it can't be, it is logged under
 * [tag].
 *
 * @param tempPrefix the start of the temporary file's name.
 * @param tempSuffix the end of the temporary file's name, so a leftover can be found later.
 * @throws IOException if the temporary file can't be written or moved.
 */
fun File.writeAtomically(
    tempPrefix: String,
    tempSuffix: String,
    tag: String,
    fill: (File) -> Unit,
) {
  val temporary = File.createTempFile(tempPrefix, tempSuffix, absoluteFile.parentFile)
  try {
    fill(temporary)
    // In one step, replacing the old file on every platform, unlike File.renameTo
    Files.move(temporary.toPath(), toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
  } finally {
    // Nothing to delete once moved
    temporary.deleteOrWarn(tag)
  }
}

/**
 * Copies the content of [uri] into [file], giving up as soon as it is bigger than [maxBytes], or
 * when the caller is cancelled, as a big file can take a while.
 *
 * @param cannotOpen the message when the resolver has nothing to read.
 * @param tooBig the message when the content is bigger than [maxBytes].
 * @throws IllegalArgumentException if [uri] can't be opened or is bigger than [maxBytes].
 */
suspend fun ContentResolver.copyToFile(
    uri: Uri,
    file: File,
    cannotOpen: String,
    maxBytes: Long = Long.MAX_VALUE,
    tooBig: String = "The content is bigger than $maxBytes bytes",
) {
  val input = requireNotNull(openInputStream(uri)) { cannotOpen }
  input.use { source ->
    file.outputStream().use { destination ->
      val buffer = ByteArray(COPY_BUFFER_BYTES)
      var copied = 0L
      while (true) {
        val read = source.read(buffer)
        if (read < 0) break
        currentCoroutineContext().ensureActive()
        copied += read
        require(copied <= maxBytes) { tooBig }
        destination.write(buffer, 0, read)
      }
    }
  }
}

private const val COPY_BUFFER_BYTES = 64 * 1024
