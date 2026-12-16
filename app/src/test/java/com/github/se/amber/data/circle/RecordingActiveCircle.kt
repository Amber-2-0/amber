// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Test helper shared by the tests of the active-circle switch: ActiveCircleSwitchTest,
 * CreateCareCircleViewModelTest, InvitationRedemptionViewModelTest, and the CreateCareCircle and
 * InvitationRedemption screen tests, which only pass it so that no Firebase repository is built.
 *
 * Records every [setActiveCircle] as a (uid, circle id) pair in [stored]. [failure] makes every
 * write throw it instead. When [gate] is set, a write waits for it, to act out a slow switch.
 */
class RecordingActiveCircle(var failure: Throwable? = null) : ActiveCircleRepository {
  val stored = mutableListOf<Pair<String, String>>()
  var gate: CompletableDeferred<Unit>? = null

  override fun activeCircleId(uid: String, circleIds: List<String>): Flow<String?> =
      flowOf(stored.lastOrNull { it.first == uid }?.second)

  override suspend fun setActiveCircle(uid: String, id: String) {
    gate?.await()
    failure?.let { throw it }
    stored += uid to id
  }

  override suspend fun clear(uid: String) {
    stored.removeAll { it.first == uid }
  }
}
