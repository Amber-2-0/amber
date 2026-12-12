// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import com.github.se.amber.data.appointment.reminder.checkRemindersNow
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.resources.C
import com.github.se.amber.ui.media.LocalMediaRetrySignal
import com.github.se.amber.ui.theme.AmberAppTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    enableEdgeToEdge()
    super.onCreate(savedInstanceState)
    setContent {
      // Media images that failed while offline load again by themselves once back online.
      CompositionLocalProvider(
          LocalMediaRetrySignal provides ConnectivityMonitorProvider.default.monitor.backOnline
      ) {
        AmberAppTheme {
          // A surface container using the 'background' color from the theme
          Surface(
              modifier = Modifier.fillMaxSize().semantics { testTag = C.Tag.main_screen_container },
              color = MaterialTheme.colorScheme.background,
          ) {
            AmberApp()
          }
        }
      }
    }
  }

  /**
   * Runs the reminder check each time the app comes to the front. A change made on another phone,
   * or a sign-in, is then seen without waiting for the next check, up to 6 hours later.
   */
  override fun onStart() {
    super.onStart()
    checkRemindersNow(this)
  }
}
