// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks that every app activity declares portrait orientation in the merged manifest. Runtime
 * locking is not used; every new activity must set `android:screenOrientation="portrait"` itself.
 *
 * Only activities under [com.github.se.amber] are checked: the debug build also merges test-only
 * activities (e.g. `ComponentActivity` from ui-test-manifest) that are not portrait.
 */
@RunWith(RobolectricTestRunner::class)
class PortraitLockTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  // Only the app's own activities: the debug build also merges test-only ones
  // (ComponentActivity from ui-test-manifest), which are not portrait-locked.
  private val appActivities: List<ActivityInfo> =
      context.packageManager
          .getPackageInfo(context.packageName, PackageManager.GET_ACTIVITIES)
          .activities
          .orEmpty()
          .filter { it.name.startsWith("${context.packageName}.") }

  @Test
  fun appActivitiesIncludeMainActivity() {
    assertTrue(appActivities.any { it.name == MainActivity::class.java.name })
  }

  @Test
  fun everyAppActivityIsLockedToPortraitInManifest() {
    val notPortrait =
        appActivities
            .filter { it.screenOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            .map { it.name }
    assertEquals(emptyList<String>(), notPortrait)
  }
}
