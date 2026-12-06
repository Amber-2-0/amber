// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.AmberApp
import com.github.se.amber.model.user.Role
import com.github.se.amber.ui.caregiver.CaregiverHomeTestTags
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.onboarding.choice.CaregiverChoiceTestTags
import com.github.se.amber.ui.onboarding.createCareCircle.CreateCareCircleTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import java.util.UUID
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end journeys through the real app, its screens and navigation, against the Firebase
 * emulators (see [FirebaseEmulator] for how to start them). Only the Google account picker is
 * faked, by [FakeGoogleAccount].
 *
 * Skipped when the emulators are not running, unless the `requireFirebaseEmulators=true`
 * instrumentation argument (set in CI) makes that a failure. Every user gets a fresh email, so runs
 * don't depend on what earlier runs left in the emulators.
 */
@RunWith(AndroidJUnit4::class)
class InvitationEndToEndTest {

  @get:Rule val composeTestRule = createComposeRule()
  private val googleAccount = FakeGoogleAccount(ApplicationProvider.getApplicationContext())
  private val runId = UUID.randomUUID().toString().take(8)
  private val steps = E2eSteps(composeTestRule)
  private val journeys = E2eJourneys(composeTestRule, steps, googleAccount)

  /**
   * Starts the application against the Firebase emulators and warms up the Functions emulator.
   *
   * The test is skipped when the emulators are unavailable unless they are explicitly required by
   * the instrumentation arguments.
   */
  @Before
  fun startAppOnEmulators() {
    FirebaseEmulator.requireOrSkip()
    FirebaseEmulator.useForDefaultApp()

    E2eJourneys.warmUpFunctions()

    composeTestRule.setContent { AmberAppTheme { AmberApp(credentialManager = googleAccount) } }
  }

  /**
   * Ada signs up, creates a care circle, shares an invitation code from the settings and signs out.
   * Bob signs up on the same phone, joins with Ada's code, and can then invite people to that
   * circle too, which only its members can do.
   */
  @Test
  fun caregiverSharesCode_secondCaregiverJoinsTheCircle() {
    journeys.signInWithGoogle("ada-$runId@amber.test", "Ada", acceptTerms = true)
    journeys.createProfile(firstName = "Ada", lastName = "Lovelace", Role.CAREGIVER)
    steps.click(CaregiverChoiceTestTags.CREATE_BUTTON)
    steps.typeInto(CreateCareCircleTestTags.NAME_FIELD, "Family")
    steps.click(DisplayCaregiverButtonTestTags.BUTTON)
    steps.waitFor(CaregiverHomeTestTags.TITLE)

    val adasCode = journeys.createInvitationCode()
    journeys.signOutCaregiver()

    // the phone remembers that Ada accepted the terms, so Bob isn't asked again
    journeys.signInWithGoogle("bob-$runId@amber.test", "Bob", acceptTerms = false)
    journeys.createProfile(firstName = "Bob", lastName = "Martin", Role.CAREGIVER)

    steps.click(CaregiverChoiceTestTags.JOIN_BUTTON)
    journeys.joinWithCode(adasCode)
    steps.waitFor(CaregiverHomeTestTags.TITLE)

    val bobsCode = journeys.createInvitationCode()
    assertNotEquals(adasCode, bobsCode)
  }
}
