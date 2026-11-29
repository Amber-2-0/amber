// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber

import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks that each activity declares portrait orientation in the manifest. Runtime locking is not
 * used; every new activity must set `android:screenOrientation="portrait"` itself.
 */
@RunWith(RobolectricTestRunner::class)
class PortraitLockTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun mainActivityIsLockedToPortraitInManifest() {
    val info =
        context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            PackageManager.GET_META_DATA,
        )
    assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
  }

  @Test
  fun secondActivityIsLockedToPortraitInManifest() {
    val info =
        context.packageManager.getActivityInfo(
            ComponentName(context, SecondActivity::class.java),
            PackageManager.GET_META_DATA,
        )
    assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, info.screenOrientation)
  }
}
