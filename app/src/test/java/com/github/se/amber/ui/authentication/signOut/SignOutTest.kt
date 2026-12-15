// Written by Alaabrine, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication.signOut

import android.content.Context
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class SignOutScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var viewModel: SignOutViewModel
  private lateinit var stateFlow: MutableStateFlow<SignOutUIState>

  private var signedOutCount = 0
  private var backCount = 0

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  @Before
  fun setUp() {
    signedOutCount = 0
    backCount = 0
    stateFlow = MutableStateFlow(SignOutUIState())
    viewModel = mockk(relaxed = true)
    every { viewModel.uiState } returns stateFlow
  }

  private fun setScreen(isPatient: Boolean = false) {
    composeTestRule.setContent {
      AmberAppTheme {
        SignOutScreen(
            isPatient = isPatient,
            viewModel = viewModel,
            onSignedOut = { signedOutCount++ },
            onBack = { backCount++ },
        )
      }
    }
  }

  @Test
  fun signOutScreenDisplaysEverythingWithUnsentWarning() {
    setScreen()

    composeTestRule.onNodeWithTag(SignOutTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(SignOutTestTags.EXPLANATION)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.signOutExplanation))
    composeTestRule
        .onNodeWithTag(SignOutTestTags.UNSENT_WARNING)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.signOutUnsentWarning))
    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsDisplayed()
    verify(exactly = 1) { viewModel.checkUnsentChanges() }
  }

  @Test
  fun caregiverWithNothingUnsentDoesNotSeeTheWarning() {
    stateFlow.value = SignOutUIState(hasUnsentChanges = false)
    setScreen()

    composeTestRule.onNodeWithTag(SignOutTestTags.UNSENT_WARNING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun confirmClickCallsSignOut() {
    setScreen()

    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).performClick()

    verify(exactly = 1) { viewModel.signOut() }
  }

  @Test
  fun backClickInvokesOnBack() {
    setScreen()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCount)
  }

  @Test
  fun patientDoesNotSeeUnsentMediaWarningButSeesTitleAndExplanation() {
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(SignOutTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(SignOutTestTags.EXPLANATION)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.signOutExplanation))
    composeTestRule.onNodeWithTag(SignOutTestTags.UNSENT_WARNING).assertDoesNotExist()
    // A patient adds nothing that could be unsent
    verify(exactly = 0) { viewModel.checkUnsentChanges() }
  }

  @Test
  fun patientSignOutButtonUsesTheNeutralSize() {
    setScreen(isPatient = true)

    // Signing out can be undone: the button is the smaller neutral one, not the red delete one
    composeTestRule
        .onNodeWithTag(SignOutTestTags.BUTTON)
        .assertHeightIsEqualTo(PATIENT_BUTTON_HEIGHT_SMALL)
  }

  @Test
  fun patientConfirmClickCallsSignOut() {
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).performClick()

    verify(exactly = 1) { viewModel.signOut() }
  }

  @Test
  fun patientBackClickInvokesOnBack() {
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCount)
  }

  @Test
  fun patientButtonIsDisabledWhileSigningOut() {
    stateFlow.value = SignOutUIState(isSigningOut = true)
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  fun onSignedOutIsCalledWhenStateIsSignedOut() {
    setScreen()

    stateFlow.value = stateFlow.value.copy(signedOut = true)
    composeTestRule.waitForIdle()

    assertEquals(1, signedOutCount)
  }

  @Test
  fun buttonIsDisabledWhileSigningOut() {
    stateFlow.value = SignOutUIState(isSigningOut = true)
    setScreen()

    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  fun buttonIsDisabledWhenAlreadySignedOut() {
    stateFlow.value = SignOutUIState(signedOut = true)
    setScreen()

    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  fun buttonIsEnabledByDefault() {
    setScreen()

    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsEnabled()
  }

  @Test
  fun errorPopupIsDisplayedWhenErrorIsSet() {
    stateFlow.value = SignOutUIState(errorMsgRes = R.string.signOutError)
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.signOutError))
  }

  @Test
  fun closingTheErrorPopupClearsTheError() {
    stateFlow.value = SignOutUIState(errorMsgRes = R.string.signOutError)
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  @Config(qualifiers = "fr")
  fun errorPopupIsShownInFrench() {
    stateFlow.value = SignOutUIState(errorMsgRes = R.string.signOutError)
    setScreen()

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals("Impossible de se déconnecter. Veuillez réessayer.")
  }

  @Test
  fun patientErrorPopupIsDisplayedAndClosingItClearsTheError() {
    stateFlow.value = SignOutUIState(errorMsgRes = R.string.signOutError)
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsInFrench() {
    setScreen()

    composeTestRule
        .onNodeWithTag(SignOutTestTags.EXPLANATION)
        .assertTextEquals(string(R.string.signOutExplanation))
    composeTestRule
        .onNodeWithTag(SignOutTestTags.UNSENT_WARNING)
        .assertTextEquals(string(R.string.signOutUnsentWarning))

    composeTestRule.onNodeWithText("Déconnexion").assertIsDisplayed()
    composeTestRule.onNodeWithText("Se déconnecter").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun successToastIsShownInFrench() {
    stateFlow.value = SignOutUIState(signedOut = true)
    setScreen()
    composeTestRule.waitForIdle()

    assertEquals("Déconnexion réussie", ShadowToast.getTextOfLatestToast())
  }

  @Test
  fun noToastIsShownWhenThereIsNoError() {
    setScreen()

    composeTestRule.waitForIdle()

    assertEquals(0, ShadowToast.shownToastCount())
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun screenUsesDefaultCallbacksWhenOmitted() {
    composeTestRule.setContent { AmberAppTheme { SignOutScreen(viewModel = viewModel) } }

    composeTestRule.onNodeWithTag(SignOutTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    // Default onBack is a no-op; screen remains displayed.
    composeTestRule.onNodeWithTag(SignOutTestTags.TITLE).assertIsDisplayed()
    assertEquals(0, backCount)
  }

  @Test
  fun previewRendersWithoutCrashing() {
    composeTestRule.setContent { SignOutScreenPreview() }

    composeTestRule.onNodeWithTag(SignOutTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SignOutTestTags.BUTTON).assertIsDisplayed()
  }
}
