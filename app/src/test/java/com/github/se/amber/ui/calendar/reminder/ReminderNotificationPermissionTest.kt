// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.data.appointment.reminder.AndroidAppointmentReminderNotifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Tests [rememberReminderNotificationsAllowed]: when Android's popup asks for the permission, and
 * what the screen knows after the popup, a recreation, or a visit to the settings. A turned off
 * reminder channel shows the reminders as off without asking again.
 */
@RunWith(RobolectricTestRunner::class)
class ReminderNotificationPermissionTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val app: Application
    get() = ApplicationProvider.getApplicationContext()

  private fun grantPermission() =
      shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

  private fun turnOffAppNotifications() =
      shadowOf(app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
          .setNotificationsEnabled(false)

  /**
   * Android's popup, answered with [answer]. An answer of true grants the permission, as Android
   * would. It records each permission asked.
   */
  private inner class FakePermissionPopup(private val answer: Boolean) :
      ActivityResultRegistryOwner {
    val asked = mutableListOf<Any?>()

    override val activityResultRegistry =
        object : ActivityResultRegistry() {
          override fun <I, O> onLaunch(
              requestCode: Int,
              contract: ActivityResultContract<I, O>,
              input: I,
              options: ActivityOptionsCompat?,
          ) {
            asked += input
            if (answer) grantPermission()
            dispatchResult(requestCode, answer)
          }
        }
  }

  /** A screen whose lifecycle the test moves, to leave it and come back. */
  private class FakeScreenLifecycle : LifecycleOwner {
    val registry =
        LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
    override val lifecycle: Lifecycle
      get() = registry
  }

  private var allowed: Boolean? = null

  /**
   * Shows a screen that uses [rememberReminderNotificationsAllowed], with [popup] and [lifecycle].
   */
  private fun showScreen(
      popup: FakePermissionPopup = FakePermissionPopup(answer = false),
      lifecycle: LifecycleOwner = FakeScreenLifecycle(),
  ) {
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalActivityResultRegistryOwner provides popup,
          LocalLifecycleOwner provides lifecycle,
      ) {
        allowed = rememberReminderNotificationsAllowed()
      }
    }
    composeTestRule.waitForIdle()
  }

  @Test
  fun thePermissionIsAskedAndAllowedWhenTheUserAccepts() {
    val popup = FakePermissionPopup(answer = true)
    showScreen(popup)
    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), popup.asked)
    assertEquals(true, allowed)
  }

  @Test
  fun aGrantedPermissionIsNotAskedAgain() {
    grantPermission()
    val popup = FakePermissionPopup(answer = false)
    showScreen(popup)
    assertTrue(popup.asked.isEmpty())
    assertEquals(true, allowed)
  }

  @Test
  fun aTurnedOffChannelShowsRemindersAsOffWithoutAskingAGrantedPermission() {
    grantPermission()
    app.getSystemService(NotificationManager::class.java)
        .createNotificationChannel(
            NotificationChannel(
                AndroidAppointmentReminderNotifier.CHANNEL_ID,
                "Appointment reminders",
                NotificationManager.IMPORTANCE_NONE,
            )
        )
    val popup = FakePermissionPopup(answer = true)
    showScreen(popup)
    assertTrue(popup.asked.isEmpty())
    assertEquals(false, allowed)
  }

  @Test
  @Config(sdk = [32])
  fun beforeAndroid13NotificationsTurnedOffAreShownAsOffWithoutAsking() {
    turnOffAppNotifications()
    val popup = FakePermissionPopup(answer = true)
    showScreen(popup)
    assertTrue(popup.asked.isEmpty())
    assertEquals(false, allowed)
  }

  @Test
  fun aRecreatedScreenDoesNotAskAgain() {
    val popup = FakePermissionPopup(answer = false)
    val restorationTester = StateRestorationTester(composeTestRule)
    restorationTester.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides popup) {
        allowed = rememberReminderNotificationsAllowed()
      }
    }
    composeTestRule.waitForIdle()
    restorationTester.emulateSavedInstanceStateRestore()
    composeTestRule.waitForIdle()
    assertEquals(1, popup.asked.size)
    assertEquals(false, allowed)
  }

  @Test
  fun notificationsTurnedOnInTheSettingsAreSeenWhenTheScreenComesBack() {
    val lifecycle = FakeScreenLifecycle()
    showScreen(lifecycle = lifecycle)
    assertEquals(false, allowed)

    // The user leaves for the settings, turns the notifications on and comes back
    composeTestRule.runOnIdle { lifecycle.registry.currentState = Lifecycle.State.STARTED }
    grantPermission()
    composeTestRule.runOnIdle { lifecycle.registry.currentState = Lifecycle.State.RESUMED }
    composeTestRule.waitForIdle()

    assertEquals(true, allowed)
  }
}
