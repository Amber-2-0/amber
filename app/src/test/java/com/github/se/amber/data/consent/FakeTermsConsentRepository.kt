// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.consent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter

/**
 * A [TermsConsentRepository] in memory: accepted when [accepted] says so. [isRead] false holds the
 * answer back, as a phone still reading its storage. [failAccept] makes [accept] fail, as a full
 * disk would, and [saveGate] holds the save until it's completed.
 */
class FakeTermsConsentRepository(accepted: Boolean = false) : TermsConsentRepository {
  val accepted = MutableStateFlow(accepted)
  val isRead = MutableStateFlow(true)
  var failAccept = false
  var saveGate: CompletableDeferred<Unit>? = null

  override val hasAccepted: Flow<Boolean> =
      combine(isRead.filter { it }, this.accepted) { _, isAccepted -> isAccepted }

  override suspend fun accept() {
    saveGate?.await()
    if (failAccept) error("disk full")
    accepted.value = true
  }
}
