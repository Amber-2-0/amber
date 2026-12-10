// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.utils

import android.Manifest
import android.app.Activity
import android.app.Application
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

/**
 * Tests the shared runtime-permission helpers: remembering that Android was asked, forgetting it,
 * telling whether Android would still show its popup, and opening the app settings intent.
 */
@RunWith(RobolectricTestRunner::class)
class RuntimePermissionAskedTest {

  private lateinit var context: Application
  private val activity: Activity = mockk()
  private val permission = Manifest.permission.CAMERA

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    mockkStatic(ActivityCompat::class)
  }

  @After
  fun tearDown() {
    unmockkAll()
  }

  private fun rationale(shown: Boolean) {
    every { ActivityCompat.shouldShowRequestPermissionRationale(activity, permission) } returns
        shown
  }

  @Test
  fun askedFlagAndWillAskCoverNeverAskedOneRefusalAndTwoRefusals() {
    assertFalse(context.hasAskedPermission(permission))
    rationale(shown = false)
    assertTrue(context.androidWillAskPermission(permission, activity))

    context.markPermissionAsked(permission)
    assertTrue(context.hasAskedPermission(permission))
    rationale(shown = true)
    assertTrue(context.androidWillAskPermission(permission, activity))

    rationale(shown = false)
    assertFalse(context.androidWillAskPermission(permission, activity))

    context.clearPermissionAsked(permission)
    assertFalse(context.hasAskedPermission(permission))
    assertTrue(context.androidWillAskPermission(permission, activity))
  }

  @Test
  fun withoutActivityAndroidIsSupposedToAsk() {
    context.markPermissionAsked(permission)
    assertTrue(context.androidWillAskPermission(permission, null))
  }

  @Test
  fun openAppSettingsLaunchesTheApplicationDetailsPage() {
    context.openAppSettings()
    val intent = Shadows.shadowOf(context).nextStartedActivity
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    assertEquals("package", intent.data?.scheme)
    assertEquals(context.packageName, intent.data?.schemeSpecificPart)
  }
}
