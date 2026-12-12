// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.circle

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Test helper shared by the tests of the active-circle switch: ActiveCircleSwitchTest,
 * CreateCareCircleViewModelTest, InvitationRedemptionViewModelTest, and the CreateCareCircle and
 * InvitationRedemption screen tests, which only pass it so that no Firebase repository is built.
 *
 * Records every [setActiveCircle] as a (uid, circle id) pair in [stored]. [failure] makes every
 * write throw it instead.
 */
class RecordingActiveCircle(var failure: Throwable? = null) : ActiveCircleRepository {
  val stored = mutableListOf<Pair<String, String>>()

  override fun activeCircleId(uid: String, circleIds: List<String>): Flow<String?> =
      flowOf(stored.lastOrNull { it.first == uid }?.second)

  override suspend fun setActiveCircle(uid: String, id: String) {
    failure?.let { throw it }
    stored += uid to id
  }

  override suspend fun clear(uid: String) {
    stored.removeAll { it.first == uid }
  }
}
