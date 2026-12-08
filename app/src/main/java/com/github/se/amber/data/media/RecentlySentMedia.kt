// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import com.github.se.amber.model.media.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
