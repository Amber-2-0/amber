// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

/** The kinds of writes a repository reports in its `writeFailures`. */
enum class WriteKind {
  /** Adds a new document. */
  ADD,

  /** Changes a document that is already there. */
  UPDATE,

  /** Deletes a document. */
  DELETE,
}

/**
 * A write the server refused after the call had returned, reported in a repository's
 * `writeFailures` (saved places, appointments). Only reported while the app runs: a write made
 * offline is still sent after a restart, and if the server refuses it then, nothing is reported.
 *
 * @property id the id of the document the write was for (the place or the appointment).
 * @property write the kind of write that was refused.
 * @property error why the server refused it, as the repository's own error type. Usually permission
 *   denied or not found.
 */
data class WriteFailure<out E>(val id: String, val write: WriteKind, val error: E)
