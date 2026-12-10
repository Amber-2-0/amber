// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.audios

import android.Manifest
import android.app.Activity
import android.content.Context
import com.github.se.amber.ui.utils.androidWillAskPermission
import com.github.se.amber.ui.utils.clearPermissionAsked
import com.github.se.amber.ui.utils.hasAskedPermission
import com.github.se.amber.ui.utils.markPermissionAsked

/**
 * Whether the Android microphone popup was already requested by this app. Android does not tell
 * "never asked" from "refused twice" (both look like "no rationale"), so the app remembers it.
 */
fun Context.hasAskedMicrophone(): Boolean = hasAskedPermission(Manifest.permission.RECORD_AUDIO)

/** Remembers that the Android microphone popup was requested; see [hasAskedMicrophone]. */
fun Context.markMicrophoneAsked() {
  markPermissionAsked(Manifest.permission.RECORD_AUDIO)
}

/**
 * Forgets that the Android microphone popup was requested, see [hasAskedMicrophone]. It is called
 * when the microphone is allowed: if the permission is taken back later (e.g. in the phone's
 * settings, or by Android for an unused app), Android starts again from "never asked", and so must
 * the app. Otherwise, it would take that new "never asked" for "refused twice".
 */
fun Context.clearMicrophoneAsked() {
  clearPermissionAsked(Manifest.permission.RECORD_AUDIO)
}

/**
 * Whether Android would still show its microphone popup: it was never requested, or it was refused
 * once (Android then offers a rationale). After two refusals Android shows nothing anymore.
 *
 * @param activity the activity asking for the permission, or null if there is none. It has no
 *   default value on purpose: a default of null would answer "Android will ask" after two refusals,
 *   because without an activity the rationale cannot be read. Callers must pass the activity they
 *   have.
 */
fun Context.androidWillAskMicrophone(activity: Activity?): Boolean =
    androidWillAskPermission(Manifest.permission.RECORD_AUDIO, activity)
