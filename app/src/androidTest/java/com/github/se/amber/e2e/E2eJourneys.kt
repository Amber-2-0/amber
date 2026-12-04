// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.content.Context
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.user.Role
import com.github.se.amber.ui.authentication.signIn.AuthenticationComponentTestTags
import com.github.se.amber.ui.authentication.signIn.EmailSignInTestTags
import com.github.se.amber.ui.authentication.signOut.SignOutTestTags
import com.github.se.amber.ui.caregiver.parameters.CaregiverParametersTestTags
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileTestTags
import com.github.se.amber.ui.onboarding.invitationRedemption.InvitationRedemptionTestTags
import com.google.firebase.Firebase
import com.google.firebase.functions.functions
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The journeys several end-to-end tests share, on the app's own screens: signing in with Google,
 * creating a profile, sharing an invitation code, signing out, and joining a circle with a code.
 *
 * @param rule the compose rule the app runs in
 * @param steps the steps the journeys take, on [rule]
 * @param googleAccount the fake Google account picker the app was started with
 */
class E2eJourneys(
    private val rule: ComposeContentTestRule,
    private val steps: E2eSteps,
    private val googleAccount: FakeGoogleAccount,
) {
  private val context = ApplicationProvider.getApplicationContext<Context>()

  /**
   * Signs in through the fake Google account picker.
   *
   * @param email the email address of the fake account
   * @param name the display name of the fake account
   * @param acceptTerms whether the popup with the terms, which the first sign-in on a phone opens,
   *   is expected and accepted (true), or must not show (false: the phone remembers the terms were
   *   accepted). Null when it depends on the tests that ran before: accepted only if it shows.
   */
  fun signInWithGoogle(email: String, name: String, acceptTerms: Boolean?) {
    googleAccount.switchTo(email, name)
    steps.click(EmailSignInTestTags.GOOGLE_BUTTON)
    val consent = AuthenticationComponentTestTags.CONSENT_ACCEPT
    when (acceptTerms) {
      true -> steps.click(consent)
      false -> Unit
      null -> {
        // A new user goes on to the profile screen, unless the terms show first
        steps.waitForNode(
            hasTestTag(consent) or hasTestTag(CreateProfileTestTags.NAME_INPUT),
            "the terms or the profile screen",
        )
        if (rule.onAllNodesWithTag(consent).fetchSemanticsNodes().isNotEmpty()) steps.click(consent)
      }
    }
  }

  /**
   * Fills in a profile and chooses its role, which creates it.
   *
   * @param firstName the user's first name
   * @param lastName the user's last name
   * @param role the role to choose: a caregiver goes on to create or join a circle, a patient to
   *   enter an invitation code
   */
  fun createProfile(firstName: String, lastName: String, role: Role) {
    steps.typeInto(CreateProfileTestTags.NAME_INPUT, firstName)
    steps.typeInto(CreateProfileTestTags.SURNAME_INPUT, lastName)
    when (role) {
      Role.CAREGIVER -> steps.click(CreateProfileTestTags.CAREGIVER_BUTTON)
      // The patient's button has no test tag: it is found by its text, in the app's language
      Role.PATIENT -> {
        val patient = hasText(context.getString(R.string.createProfilePatient)) and isEnabled()
        steps.waitForNode(patient, "the enabled patient button")
        rule.onNode(patient).performClick()
      }
    }
  }

  /**
   * Goes from the bottom bar to the invitation screen and creates an invitation code, as a
   * caregiver.
   *
   * @return the new invitation code
   */
  fun createInvitationCode(): String {
    steps.click(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Setting))
    steps.click(CaregiverParametersTestTags.CREATE_INVITATION_BUTTON)
    steps.click(CreateInvitationTestTags.CREATE_CARD)
    val placeholder = context.getString(R.string.createInvitationPlaceholder)
    rule.waitUntil(E2eSteps.DEFAULT_TIMEOUT_MILLIS) {
      steps.textOf(CreateInvitationTestTags.HINT_BOX)?.let {
        it.isNotBlank() && it != placeholder
      } == true
    }
    val code = checkNotNull(steps.textOf(CreateInvitationTestTags.HINT_BOX))
    // the new invitation also reached the list
    steps.waitFor(CreateInvitationTestTags.codeRow(code))
    return code
  }

  /** Signs a caregiver out from the settings, back to the sign-in screen. */
  fun signOutCaregiver() {
    steps.click(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Setting))
    steps.waitFor(CaregiverParametersTestTags.TITLE)
    steps.click(CaregiverParametersTestTags.SIGN_OUT_BUTTON)
    steps.click(SignOutTestTags.BUTTON)
    steps.waitFor(EmailSignInTestTags.GOOGLE_BUTTON)
  }

  /**
   * Enters [code] on the invitation screen and joins its circle, as a caregiver choosing to join or
   * as a new patient.
   *
   * @param code the invitation code
   */
  fun joinWithCode(code: String) {
    steps.typeInto(InvitationRedemptionTestTags.CODE_INPUT, code)
    rule
        .onNodeWithTag(InvitationRedemptionTestTags.CODE_INPUT)
        .assert(E2eSteps.hasEditableText(code))
    steps.click(InvitationRedemptionTestTags.SUBMIT_BUTTON)
  }

  /** Holds what the journeys share before the app starts. */
  companion object {
    private const val WARM_UP_MILLIS = 60_000L

    /**
     * Warms up the Functions emulator (worker cold start, failing Installations lookup), so a
     * journey's first call, such as redeeming an invitation, isn't slow. The call is expected to
     * fail; only the round trip matters. Call it from `@Before`, off the main thread, before the
     * app starts; the timeout stops a stuck emulator from hanging the suite.
     */
    fun warmUpFunctions() {
      runBlocking {
        withTimeoutOrNull(WARM_UP_MILLIS.milliseconds) {
          try {
            Firebase.functions
                .getHttpsCallable("redeemInvitation")
                .call(mapOf("code" to "warm-up"))
                .await()
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            // The warm-up only starts the Functions emulator worker.
          }
        }
      }
    }
  }
}
