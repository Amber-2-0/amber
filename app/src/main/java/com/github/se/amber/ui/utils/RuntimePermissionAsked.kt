// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.edit

/**
 * Remembers whether this app already requested [permission] from Android. Android alone cannot tell
 * "never asked" from "refused twice" (both look like "no rationale"), so the app stores that flag.
 *
 * @param permission the runtime permission whose request history is stored.
 */
fun Context.hasAskedPermission(permission: String): Boolean =
    permissionPrefs(permission).getBoolean(ASKED_KEY, false)

/**
 * Remembers that the Android popup for [permission] was requested; see [hasAskedPermission].
 *
 * @param permission the runtime permission that was just requested.
 */
fun Context.markPermissionAsked(permission: String) {
  permissionPrefs(permission).edit { putBoolean(ASKED_KEY, true) }
}

/**
 * Forgets that the Android popup for [permission] was requested; see [hasAskedPermission]. Call it
 * when the permission is granted: if it is later revoked, Android starts again from "never asked",
 * and so must the app.
 *
 * @param permission the runtime permission whose stored request history is cleared.
 */
fun Context.clearPermissionAsked(permission: String) {
  permissionPrefs(permission).edit { putBoolean(ASKED_KEY, false) }
}

/**
 * Whether Android would still show its popup for [permission]: it was never requested, or it was
 * refused once (Android then offers a rationale). After two refusals Android shows nothing anymore.
 *
 * @param permission the runtime permission being considered.
 * @param activity the activity asking for the permission, or null if there is none. Callers must
 *   pass the activity they have: a missing activity answers "Android will ask", which is wrong
 *   after two refusals.
 */
fun Context.androidWillAskPermission(permission: String, activity: Activity?): Boolean =
    !hasAskedPermission(permission) ||
        (activity?.let { ActivityCompat.shouldShowRequestPermissionRationale(it, permission) }
            ?: true)

/** Opens this app's page in the phone's settings, where the user can grant a refused permission. */
fun Context.openAppSettings() {
  startActivity(
      Intent(
              Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
              Uri.fromParts("package", packageName, null),
          )
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  )
}

private fun Context.permissionPrefs(permission: String) =
    getSharedPreferences(prefsName(permission), Context.MODE_PRIVATE)

private fun prefsName(permission: String): String =
    "runtime_permission_" + permission.substringAfterLast('.')

private const val ASKED_KEY = "asked"
