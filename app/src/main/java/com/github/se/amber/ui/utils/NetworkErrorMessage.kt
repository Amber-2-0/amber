// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.utils

import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.data.connectivity.ConnectivityMonitor

/**
 * The message for a call that failed to reach the server. A network failure also comes from a
 * timeout or a server that doesn't answer while the phone is online, so only an offline phone is
 * told it is offline.
 *
 * @param onlineRes The message while the phone is online; defaults to the shared server-unreachable
 *   line. Callers with their own copy (guidance, saved places) pass it here.
 */
@StringRes
fun ConnectivityMonitor.networkErrorMessage(
    @StringRes onlineRes: Int = R.string.errorServerUnreachable,
): Int = if (isOnline.value) onlineRes else R.string.errorOffline
