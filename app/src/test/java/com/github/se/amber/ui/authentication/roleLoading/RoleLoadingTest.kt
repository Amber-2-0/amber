// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.roleloading

import android.content.Context
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import com.github.se.amber.model.user.Role
import com.github.se.amber.ui.authentication.roleLoading.CareCircleDestination
import com.github.se.amber.ui.authentication.roleLoading.RoleLoadingScreen
import com.github.se.amber.ui.authentication.roleLoading.RoleLoadingTestTags
import com.github.se.amber.ui.authentication.roleLoading.RoleLoadingUIState
import com.github.se.amber.ui.authentication.roleLoading.RoleLoadingViewModel
import com.github.se.amber.ui.authentication.roleLoading.RoleState
import com.github.se.amber.ui.authentication.signIn.AuthenticationComponentTestTags
import com.github.se.amber.ui.onboarding.AmberHeaderTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class RoleLoadingScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var viewModel: RoleLoadingViewModel
  private lateinit var stateFlow: MutableStateFlow<RoleLoadingUIState>

  // Spy: onRoleLoaded adds each role it receives to this list (see setScreen),
  // so the tests can check how many times it was called and with which role.
  private val loadedRoles = mutableListOf<Role>()

  // Spy: onSignedOut increments this counter (see setScreen).
  private var signedOutCount = 0

  // Spy: noProfile increments this counter (see setScreen).
  private var noProfileCount = 0

  // Spy: onNeedsCareCircle adds each destination it receives (see setScreen).
  private val careCircleDestinations = mutableListOf<CareCircleDestination>()

  @Before
  fun setUp() {
    loadedRoles.clear()
    signedOutCount = 0
    noProfileCount = 0
    careCircleDestinations.clear()
    stateFlow = MutableStateFlow(RoleLoadingUIState())
    viewModel = mockk(relaxed = true)
    every { viewModel.state } returns stateFlow
  }

  private fun setScreen(initialState: RoleLoadingUIState) {
    stateFlow.value = initialState
    composeTestRule.setContent {
      RoleLoadingScreen(
          onRoleLoaded = { loadedRoles.add(it) },
          noProfile = { noProfileCount++ },
          onNeedsCareCircle = { careCircleDestinations.add(it) },
          onSignedOut = { signedOutCount++ },
          viewModel = viewModel,
      )
    }
  }

  private fun setScreen(roleState: RoleState) = setScreen(RoleLoadingUIState(roleState = roleState))

  private fun assertNoErrorOrBackToLoginShown() {
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.RETRY_BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertDoesNotExist()
  }

  private fun assertSharedAuthenticationLayoutShown() {
    composeTestRule.onNodeWithTag(AmberHeaderTestTags.HEADER).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER).assertIsDisplayed()
  }

  private fun assertSharedAuthenticationLayoutHidden() {
    composeTestRule.onNodeWithTag(AmberHeaderTestTags.HEADER).assertDoesNotExist()
    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER).assertDoesNotExist()
  }

  // ---------- Loading ----------

  @Test
  fun loading_showsProgressIndicator() {
    setScreen(RoleState.Loading)

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.LOADING_INDICATOR).assertIsDisplayed()
  }

  @Test
  fun loading_showsSharedAuthenticationLayout() {
    setScreen(RoleState.Loading)

    assertSharedAuthenticationLayoutShown()
  }

  @Test
  fun loading_doesNotShowErrorNorBackToLogin() {
    setScreen(RoleState.Loading)

    assertNoErrorOrBackToLoginShown()
  }

  @Test
  fun loading_triggersLoadRoleOnce() {
    setScreen(RoleState.Loading)
    composeTestRule.waitForIdle()

    verify(exactly = 1) { viewModel.loadRole() }
  }

  // ---------- Not loading at start: no automatic load ----------

  @Test
  fun initialStateError_doesNotTriggerLoadRole() {
    setScreen(RoleState.Error)
    composeTestRule.waitForIdle()

    verify(exactly = 0) { viewModel.loadRole() }
  }

  @Test
  fun initialStateNoProfile_doesNotTriggerLoadRole() {
    setScreen(RoleState.NoProfile)
    composeTestRule.waitForIdle()

    verify(exactly = 0) { viewModel.loadRole() }
  }

  // ---------- French ----------

  @Test
  @Config(qualifiers = "fr")
  fun error_isShownInFrench() {
    setScreen(RoleState.Error)

    composeTestRule.onNodeWithText("Réessayer").assertIsDisplayed()
    composeTestRule.onNodeWithText("Retour à la connexion").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun errorPopup_isShownInFrench() {
    setScreen(RoleLoadingUIState(errorMsgRes = R.string.signOutError))

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals("Impossible de se déconnecter. Veuillez réessayer.")
  }

  // ---------- Error ----------

  @Test
  fun error_showsMessageAndRetryButton() {
    setScreen(RoleState.Error)

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.ERROR_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.RETRY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun error_showsSharedAuthenticationLayout() {
    setScreen(RoleState.Error)

    assertSharedAuthenticationLayoutShown()
  }

  @Test
  fun error_clickOnRetry_callsLoadRole() {
    setScreen(RoleState.Error)

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.RETRY_BUTTON).performClick()

    verify(exactly = 1) { viewModel.loadRole() }
  }

  @Test
  fun error_doesNotCallCallbacks() {
    setScreen(RoleState.Error)
    composeTestRule.waitForIdle()

    assertTrue(loadedRoles.isEmpty())
    assertEquals(0, signedOutCount)
    assertEquals(0, noProfileCount)
  }

  @Test
  fun error_showsBackToLoginButton() {
    setScreen(RoleState.Error)

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertIsDisplayed()
  }

  @Test
  fun error_backToLoginButton_isEnabledByDefault() {
    setScreen(RoleState.Error)

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertIsEnabled()
  }

  @Test
  fun error_clickOnBackToLogin_callsSignOut() {
    setScreen(RoleState.Error)

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).performClick()

    verify(exactly = 1) { viewModel.signOut() }
  }

  @Test
  fun error_backToLoginButton_isDisabledWhileSigningOut() {
    setScreen(RoleLoadingUIState(roleState = RoleState.Error, isSigningOut = true))

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun error_backToLoginButton_isDisabledOnceSignedOut() {
    setScreen(RoleLoadingUIState(roleState = RoleState.Error, signedOut = true))

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun transitionToSigningOut_disablesBackToLoginButton() {
    setScreen(RoleState.Error)
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertIsEnabled()

    stateFlow.value = stateFlow.value.copy(isSigningOut = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.BACK_TO_LOGIN_BUTTON).assertIsNotEnabled()
  }

  // ---------- Sign-out ----------

  @Test
  fun signedOut_callsOnSignedOutOnce() {
    setScreen(RoleLoadingUIState(roleState = RoleState.Error, signedOut = true))
    composeTestRule.waitForIdle()

    assertEquals(1, signedOutCount)
    assertEquals(0, noProfileCount)
    assertTrue(loadedRoles.isEmpty())
  }

  @Test
  fun notSignedOut_doesNotCallOnSignedOut() {
    setScreen(RoleState.Error)
    composeTestRule.waitForIdle()

    assertEquals(0, signedOutCount)
  }

  // ---------- Error message ----------

  @Test
  fun errorMsg_showsErrorPopup() {
    setScreen(RoleLoadingUIState(roleState = RoleState.Error, errorMsgRes = R.string.signOutError))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(
            ApplicationProvider.getApplicationContext<Context>().getString(R.string.signOutError)
        )
  }

  @Test
  fun errorMsg_closingThePopupClearsTheError() {
    setScreen(RoleLoadingUIState(roleState = RoleState.Error, errorMsgRes = R.string.signOutError))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  fun noErrorMsg_doesNotShowErrorPopup() {
    setScreen(RoleState.Error)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    verify(exactly = 0) { viewModel.clearErrorMsg() }
  }

  // ---------- NoProfile ----------

  @Test
  fun noProfile_callsNoProfileCallback() {
    setScreen(RoleState.NoProfile)
    composeTestRule.waitForIdle()

    assertEquals(1, noProfileCount)
    assertTrue(loadedRoles.isEmpty())
    assertTrue(careCircleDestinations.isEmpty())
    assertEquals(0, signedOutCount)
  }

  // ---------- NeedsCareCircle ----------

  @Test
  fun needsCareCircle_callsCallbackWithDestination() {
    setScreen(RoleState.NeedsCareCircle(CareCircleDestination.Choice))
    composeTestRule.waitForIdle()

    assertEquals(listOf(CareCircleDestination.Choice), careCircleDestinations)
    assertEquals(0, noProfileCount)
    assertTrue(loadedRoles.isEmpty())

    stateFlow.value =
        RoleLoadingUIState(roleState = RoleState.NeedsCareCircle(CareCircleDestination.Invitation))
    composeTestRule.waitForIdle()

    assertEquals(
        listOf(CareCircleDestination.Choice, CareCircleDestination.Invitation),
        careCircleDestinations,
    )
    assertEquals(0, noProfileCount)
  }

  @Test
  fun needsCareCircle_displaysNothing() {
    setScreen(RoleState.NeedsCareCircle(CareCircleDestination.Invitation))
    composeTestRule.waitForIdle()

    assertNoErrorOrBackToLoginShown()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.LOADING_INDICATOR).assertDoesNotExist()
    assertSharedAuthenticationLayoutHidden()
  }

  @Test
  fun noProfile_displaysNothing() {
    setScreen(RoleState.NoProfile)
    composeTestRule.waitForIdle()

    assertNoErrorOrBackToLoginShown()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.LOADING_INDICATOR).assertDoesNotExist()
    assertSharedAuthenticationLayoutHidden()
  }

  // ---------- Loaded ----------

  @Test
  fun loadedPatient_callsOnRoleLoadedWithPatient() {
    setScreen(RoleState.Loaded(Role.PATIENT))
    composeTestRule.waitForIdle()

    assertEquals(listOf(Role.PATIENT), loadedRoles)
    assertEquals(0, signedOutCount)
    assertEquals(0, noProfileCount)
  }

  @Test
  fun loadedCaregiver_callsOnRoleLoadedWithCaregiver() {
    setScreen(RoleState.Loaded(Role.CAREGIVER))
    composeTestRule.waitForIdle()

    assertEquals(listOf(Role.CAREGIVER), loadedRoles)
    assertEquals(0, signedOutCount)
    assertEquals(0, noProfileCount)
  }

  @Test
  fun loaded_displaysNothing() {
    setScreen(RoleState.Loaded(Role.PATIENT))
    composeTestRule.waitForIdle()

    assertNoErrorOrBackToLoginShown()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.LOADING_INDICATOR).assertDoesNotExist()
    assertSharedAuthenticationLayoutHidden()
  }

  // ---------- State transitions ----------

  @Test
  fun transitionLoadingToLoaded_callsOnRoleLoaded() {
    setScreen(RoleState.Loading)
    composeTestRule.waitForIdle()
    assertTrue(loadedRoles.isEmpty())

    stateFlow.value = RoleLoadingUIState(roleState = RoleState.Loaded(Role.CAREGIVER))
    composeTestRule.waitForIdle()

    assertEquals(listOf(Role.CAREGIVER), loadedRoles)
  }

  @Test
  fun transitionLoadingToError_showsRetry() {
    setScreen(RoleState.Loading)
    composeTestRule.waitForIdle()

    stateFlow.value = RoleLoadingUIState(roleState = RoleState.Error)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(RoleLoadingTestTags.RETRY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun transitionLoadingToNoProfile_callsNoProfile() {
    setScreen(RoleState.Loading)
    composeTestRule.waitForIdle()
    assertEquals(0, noProfileCount)

    stateFlow.value = RoleLoadingUIState(roleState = RoleState.NoProfile)
    composeTestRule.waitForIdle()

    assertEquals(1, noProfileCount)
  }

  // ---------- Default arguments (Sonar branch coverage) ----------

  @Test
  fun screen_withDefaultCallbacks_stillLoadsRole() {
    stateFlow.value = RoleLoadingUIState(roleState = RoleState.Loading)
    composeTestRule.setContent {
      RoleLoadingScreen(
          modifier = Modifier.testTag(SCREEN_ROOT),
          viewModel = viewModel,
      )
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(SCREEN_ROOT).assertExists()
    composeTestRule.onNodeWithTag(RoleLoadingTestTags.LOADING_INDICATOR).assertIsDisplayed()
    verify(exactly = 1) { viewModel.loadRole() }
  }

  private companion object {
    const val SCREEN_ROOT = "roleLoading_screenRoot"
  }
}
