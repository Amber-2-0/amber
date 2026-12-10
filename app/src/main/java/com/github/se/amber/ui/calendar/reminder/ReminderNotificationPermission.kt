// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.se.amber.data.appointment.reminder.canShowAppointmentReminders
import com.github.se.amber.data.appointment.reminder.hasNotificationPermission

/**
 * Opens the notification settings of the app, where the user can turn the notifications on.
 *
 * @receiver any context of the app.
 */
fun Context.openNotificationSettings() {
  startActivity(
      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
          .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
  )
}

/**
 * Whether the appointment reminders can be shown on this phone, kept up to date.
 *
 * On Android 13 and later, Android's popup asks for the notification permission the first time the
 * caller is shown, unless it is already granted. Reminders can be off while the permission is
 * granted, for example when their channel is off: then nothing is asked. It asks once per screen,
 * so a rotation does not ask again. Android stops showing its popup after the user refuses twice.
 * The value is checked again each time the screen comes back, for example from the phone's
 * settings.
 *
 * @return true when the reminders can be shown.
 */
@Composable
fun rememberReminderNotificationsAllowed(): Boolean {
  val context = LocalContext.current
  var allowed by remember { mutableStateOf(canShowAppointmentReminders(context)) }
  var asked by rememberSaveable { mutableStateOf(false) }
  val launcher =
      rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = canShowAppointmentReminders(context)
      }
  LaunchedEffect(Unit) {
    if (
        !asked &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission(context)
    ) {
      asked = true
      launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { allowed = canShowAppointmentReminders(context) }
  return allowed
}
