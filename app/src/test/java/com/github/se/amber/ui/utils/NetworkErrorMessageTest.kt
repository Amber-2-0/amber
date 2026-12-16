// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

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

  @Test
  fun usesTheGivenOnlineMessageWhileOnline() {
    val monitor = FakeConnectivityMonitor(online = true)
    assertEquals(
        R.string.guidanceSearchError,
        monitor.networkErrorMessage(onlineRes = R.string.guidanceSearchError),
    )

    monitor.isOnline.value = false
    assertEquals(
        R.string.errorOffline,
        monitor.networkErrorMessage(onlineRes = R.string.guidanceSearchError),
    )
  }
}
