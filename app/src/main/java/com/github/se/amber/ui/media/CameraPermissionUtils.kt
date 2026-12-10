// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import android.Manifest
import android.app.Activity
import android.content.Context
import com.github.se.amber.ui.utils.androidWillAskPermission
import com.github.se.amber.ui.utils.clearPermissionAsked
import com.github.se.amber.ui.utils.hasAskedPermission
import com.github.se.amber.ui.utils.markPermissionAsked

/** Whether the Android camera popup was already requested by this app. */
fun Context.hasAskedCamera(): Boolean = hasAskedPermission(Manifest.permission.CAMERA)

/** Remembers that the Android camera popup was requested; see [hasAskedCamera]. */
fun Context.markCameraAsked() {
  markPermissionAsked(Manifest.permission.CAMERA)
}

/**
 * Forgets that the Android camera popup was requested; see [hasAskedCamera]. Called when the camera
 * is allowed so a later revoke starts again from "never asked".
 */
fun Context.clearCameraAsked() {
  clearPermissionAsked(Manifest.permission.CAMERA)
}

/**
 * Whether Android would still show its camera popup.
 *
 * @param activity the activity asking for the permission, or null if there is none.
 */
fun Context.androidWillAskCamera(activity: Activity?): Boolean =
    androidWillAskPermission(Manifest.permission.CAMERA, activity)
