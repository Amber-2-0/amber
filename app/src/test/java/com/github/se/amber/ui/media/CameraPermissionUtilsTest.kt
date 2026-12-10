// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import android.Manifest
import android.app.Activity
import android.app.Application
import androidx.core.app.ActivityCompat
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Tests the camera wrappers of the shared runtime-permission helpers. */
@RunWith(RobolectricTestRunner::class)
class CameraPermissionUtilsTest {

  private lateinit var context: Application
  private val activity: Activity = mockk()

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    mockkStatic(ActivityCompat::class)
  }

  @After
  fun tearDown() {
    unmockkAll()
  }

  @Test
  fun cameraAskedFlagAndWillAskFollowTheSharedHelpers() {
    assertFalse(context.hasAskedCamera())
    every {
      ActivityCompat.shouldShowRequestPermissionRationale(
          activity,
          Manifest.permission.CAMERA,
      )
    } returns false
    assertTrue(context.androidWillAskCamera(activity))

    context.markCameraAsked()
    assertTrue(context.hasAskedCamera())
    every {
      ActivityCompat.shouldShowRequestPermissionRationale(
          activity,
          Manifest.permission.CAMERA,
      )
    } returns true
    assertTrue(context.androidWillAskCamera(activity))

    every {
      ActivityCompat.shouldShowRequestPermissionRationale(
          activity,
          Manifest.permission.CAMERA,
      )
    } returns false
    assertFalse(context.androidWillAskCamera(activity))

    context.clearCameraAsked()
    assertFalse(context.hasAskedCamera())
  }
}
