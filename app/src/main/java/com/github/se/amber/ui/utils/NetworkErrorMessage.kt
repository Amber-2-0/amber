// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import androidx.annotation.StringRes
import com.github.se.amber.R
import com.github.se.amber.data.connectivity.ConnectivityMonitor

/**
 * The message for a call that failed to reach the server. A network failure also comes from a
 * timeout or a server that doesn't answer while the phone is online, so only an offline phone is
 * told it is offline.
 */
@StringRes
fun ConnectivityMonitor.networkErrorMessage(): Int =
    if (isOnline.value) R.string.errorServerUnreachable else R.string.errorOffline
