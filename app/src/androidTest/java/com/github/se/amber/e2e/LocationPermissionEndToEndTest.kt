// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.content.Context
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.github.se.amber.AmberApp
import com.github.se.amber.R
import com.github.se.amber.ui.map.MapTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.patient.PatientHomeTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import java.util.UUID
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end journey of the patient allowing her location from the map, through the real app,
 * Android's permission dialog and the real location repository, against the Firebase emulators (see
 * [FirebaseEmulator]). `MediaMapViewModelTest` checks the same flow on a fake repository.
 *
 * Before the app starts, [E2eCaregiver] sets up a caregiver and her circle, then invites Rose, who
 * joins as the patient. The app opens on Rose's home. Nothing grants the permission up front: the
 * orchestrator clears the app's data before each test, which takes it back, so opening the map
 * shows Android's dialog. UiAutomator allows it there, as `GalleryPicture` picks in the photo
 * picker, and the map's position card then stops asking for it.
 *
 * Its own test, not a step of [GuidanceEndToEndTest] or [MediaMapEndToEndTest]: a system dialog is
 * the flakiest part of a journey, and if it failed there, nothing about guidance or the pins would
 * be checked.
 *
 * Skipped when the emulators are not running, unless `requireFirebaseEmulators=true` (see
 * [FirebaseEmulator.requireOrSkip]).
 */
@RunWith(AndroidJUnit4::class)
class LocationPermissionEndToEndTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  /** Never given an account: it stops the app from opening the real account picker. */
  private val googleAccount = FakeGoogleAccount(context)
  private val steps = E2eSteps(composeTestRule)
  private val runId = UUID.randomUUID().toString().take(8)
  private val caregiver = E2eCaregiver(runId)

  /** Sets up the caregiver and Rose, then opens the app on Rose's home. */
  @Before
  fun setUp() {
    FirebaseEmulator.requireOrSkip()
    caregiver.setUp()
    E2eJourneys.warmUpFunctions()
    caregiver.addPatient("rose-$runId@amber.test", PATIENT_NAME, PATIENT_LAST_NAME)
    composeTestRule.setContent { AmberAppTheme { AmberApp(credentialManager = googleAccount) } }
  }

  /** Deletes everything the run created: the caregiver's, Rose's and the circle's. */
  @After
  fun cleanUp() {
    caregiver.cleanUp()
  }

  /**
   * Opening Rose's map asks for her location in Android's dialog. Once she allows it, the position
   * card no longer asks for it. Whether a position is then found depends on the emulator's GPS, so
   * only the asking is checked.
   */
  @Test
  fun allowingTheLocationInAndroidsDialog_stopsThePositionCardAskingForIt() {
    steps.waitFor(PatientHomeTestTags.GREETINGS)
    steps.click(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))

    val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    // "While using the app": the same id since API 30
    val allow =
        checkNotNull(device.wait(Until.findObject(ALLOW_BUTTON), DIALOG_TIMEOUT_MILLIS)) {
          "Android's location dialog didn't show"
        }
    // the dialog floats over the map, whose card asks for the location until it is allowed
    val asking = hasText(context.getString(R.string.patientMapPermissionNeeded))
    steps.waitForNode(asking, "the position card asking for the location")
    allow.click()

    composeTestRule.waitUntil(DIALOG_TIMEOUT_MILLIS) {
      composeTestRule.onAllNodes(asking).fetchSemanticsNodes().isEmpty()
    }
    // still on the map, with a card saying something else
    steps.waitFor(MapTestTags.POSITION_CARD)
  }

  /** Holds the journey's names, the dialog's button and its timeout. */
  private companion object {
    const val PATIENT_NAME = "Rose"
    const val PATIENT_LAST_NAME = "Dupont"
    val ALLOW_BUTTON =
        By.res("com.android.permissioncontroller:id/permission_allow_foreground_only_button")
    // the dialog comes from another app, and the card waits for the map to read the answer
    const val DIALOG_TIMEOUT_MILLIS = 10_000L
  }
}
