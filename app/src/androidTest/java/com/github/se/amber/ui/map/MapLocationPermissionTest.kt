// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.map

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.github.se.amber.R
import com.github.se.amber.data.location.FusedLocationUpdatesRepository
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The location permission's real path on the map: Android's own dialog, then the app's real
 * location repository, then the position card. `MapScreenTest` checks the same flow with a fake
 * repository and a fake dialog; the map's data stays local here too, as it isn't what is checked.
 *
 * Nothing grants the permission up front: the orchestrator clears the app's data before each test,
 * which takes it back, so opening the map shows Android's dialog. UiAutomator answers it, as
 * `GalleryPicture` picks in the photo picker. It is a class of its own because `MapScreenTest`
 * grants the permission to all its tests.
 */
@RunWith(AndroidJUnit4::class)
class MapLocationPermissionTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  /**
   * Opening the map asks for the location in Android's dialog. Once it is allowed, the card says
   * where the position is at instead. Whether one is found depends on the emulator's GPS, so any
   * state that follows the permission will do.
   */
  @Test
  fun allowingTheLocationInAndroidsDialog_letsThePositionCardLookForThePosition() {
    val location = FusedLocationUpdatesRepository(composeTestRule.activity)
    composeTestRule.setContent {
      AmberAppTheme { MapScreen(viewModel = mapTestViewModel(location)) }
    }

    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    // "While using the app": the same id since API 30. While the dialog is in front, the map's
    // Compose content can't be read, so the card is only checked once it is answered.
    checkNotNull(device.wait(Until.findObject(ALLOW_BUTTON), TIMEOUT_MILLIS)) {
          "Android's location dialog didn't show"
        }
        .click()

    val afterPermission =
        AFTER_PERMISSION.map { hasText(composeTestRule.activity.getString(it)) }
            .reduce { either, other -> either or other }
    composeTestRule.waitUntil(TIMEOUT_MILLIS) {
      composeTestRule.onAllNodes(afterPermission).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.patientMapPermissionNeeded))
        .assertDoesNotExist()
  }

  /** Holds the dialog's button, the card's states once allowed, and the wait for both. */
  private companion object {
    val ALLOW_BUTTON =
        By.res("com.android.permissioncontroller:id/permission_allow_foreground_only_button")
    // the dialog comes from another app, and the card waits for the map to read the answer
    const val TIMEOUT_MILLIS = 10_000L
    /** What the card can say once the location is allowed, as in `MapPositionCard`. */
    val AFTER_PERMISSION =
        listOf(
            R.string.patientMapLocationOff,
            R.string.patientMapSearching,
            R.string.patientMapLocationUnavailable,
            R.string.patientMapLastKnown,
            R.string.patientMapLocationFound,
        )
  }
}
