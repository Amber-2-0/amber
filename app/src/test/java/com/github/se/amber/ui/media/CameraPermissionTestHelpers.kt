// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import android.Manifest
import android.app.Activity
import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.core.app.ActivityCompat
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.ui.utils.clearPermissionAsked
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.slot
import org.robolectric.Shadows.shadowOf

/** Grants [Manifest.permission.CAMERA] to the test app. */
fun grantCamera() {
  shadowOf(ApplicationProvider.getApplicationContext<Application>())
      .grantPermissions(Manifest.permission.CAMERA)
}

/** Revokes [Manifest.permission.CAMERA] from the test app. */
fun denyCamera() {
  shadowOf(ApplicationProvider.getApplicationContext<Application>())
      .denyPermissions(Manifest.permission.CAMERA)
}

/** Clears the stored camera "asked" flag for the test app. */
fun clearCameraAsked() {
  ApplicationProvider.getApplicationContext<Application>()
      .clearPermissionAsked(Manifest.permission.CAMERA)
}

/**
 * Stubs [ActivityCompat.shouldShowRequestPermissionRationale] so a camera Deny looks like a real
 * refusal that can still be asked again.
 */
fun rationaleAvailable() {
  mockkStatic(ActivityCompat::class)
  val activity = slot<Activity>()
  every {
    ActivityCompat.shouldShowRequestPermissionRationale(
        capture(activity),
        Manifest.permission.CAMERA,
    )
  } returns true
}

/** The last permission request started on this activity, if any. */
fun Activity.lastRequest() = shadowOf(this).lastRequestedPermission

/**
 * Answers the last camera permission request as if Android's popup had returned [result].
 *
 * @param activity the activity that launched the request.
 * @param result [android.content.pm.PackageManager.PERMISSION_GRANTED] or `PERMISSION_DENIED`.
 */
@Suppress("DEPRECATION")
fun ComposeContentTestRule.answerPopup(activity: ComponentActivity, result: Int) {
  val request = activity.lastRequest()
  runOnUiThread {
    activity.onRequestPermissionsResult(
        request.requestCode,
        request.requestedPermissions,
        intArrayOf(result),
    )
  }
  waitForIdle()
}
