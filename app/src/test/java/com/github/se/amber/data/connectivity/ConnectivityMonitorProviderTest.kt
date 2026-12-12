// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.connectivity

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Checks how [ConnectivityMonitorProvider] builds the monitor, on Robolectric, where Firebase
 * (which gives it the app's context) is initialized by hand like the app does at startup. Nothing
 * here contacts Firebase.
 */
@RunWith(RobolectricTestRunner::class)
class ConnectivityMonitorProviderTest {

  private val provider = ConnectivityMonitorProvider()

  private val context: Context = RuntimeEnvironment.getApplication()

  @Before
  fun initializeFirebase() {
    if (FirebaseApp.getApps(context).isEmpty()) {
      FirebaseApp.initializeApp(
          context,
          FirebaseOptions.Builder()
              .setApplicationId("1:123456789012:android:abcdef123456")
              .setApiKey("test-api-key")
              .setProjectId("amber-test")
              .build(),
      )
    }
  }

  @Test
  fun monitorIsASingleAndroidInstance() {
    val monitor = provider.monitor

    assertTrue(monitor is AndroidConnectivityMonitor)
    // the whole app must share its one network callback
    assertSame(monitor, provider.monitor)
  }

  @Test
  fun monitorIsBuiltOnceByTheFactoryGiven() {
    val fake = mockk<ConnectivityMonitor>()
    var builds = 0
    val provider = ConnectivityMonitorProvider(factory = { fake.also { builds++ } })

    assertSame(fake, provider.monitor)
    assertSame(fake, provider.monitor)
    assertEquals(1, builds)
  }
}
