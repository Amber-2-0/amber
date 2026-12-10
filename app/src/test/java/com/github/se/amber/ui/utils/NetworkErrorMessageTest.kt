// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import com.github.se.amber.R
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import org.junit.Assert.assertEquals
import org.junit.Test

class NetworkErrorMessageTest {

  @Test
  fun saysOfflineOnlyWhileThePhoneIsOffline() {
    val monitor = FakeConnectivityMonitor(online = false)
    assertEquals(R.string.errorOffline, monitor.networkErrorMessage())

    monitor.isOnline.value = true
    assertEquals(R.string.errorServerUnreachable, monitor.networkErrorMessage())
  }
}
