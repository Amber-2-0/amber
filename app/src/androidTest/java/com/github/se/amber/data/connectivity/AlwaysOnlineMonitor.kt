// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.connectivity

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * A monitor that always says the phone is online.
 *
 * Instrumented tests use it so the repositories read from Firebase as usual. The real monitor could
 * say offline on an emulator whose network Android hasn't checked.
 */
object AlwaysOnlineMonitor : ConnectivityMonitor {
  override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
  override val backOnline: Flow<Unit> = emptyFlow()
}
