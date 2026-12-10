// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Grok (xAI) and Composer via Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.authentication.signIn

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.LinkAnnotation
import androidx.credentials.CredentialManager
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.consent.FakeTermsConsentRepository
import com.github.se.amber.data.consent.TermsConsentRepositoryProvider
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.ui.onboarding.AmberHeaderTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests the sign-in screen's rendering, loading state, and callbacks with Compose.
 *
 * A real [EmailSignInViewModel] covers existing-user navigation. Mocked ViewModels isolate Google
 * button clicks and error-clearing behavior.
 */
@RunWith(RobolectricTestRunner::class)
class EmailSignInScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Text of [id] in the current test language. */
  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  private val repository = mockk<AuthRepository>()
  private val credentialManager = mockk<CredentialManager>()
  private val terms = FakeTermsConsentRepository()
  private val connectivity = FakeConnectivityMonitor()
  private lateinit var viewModel: EmailSignInViewModel
  private var googleSignInCount = 0

  /** Creates a ViewModel with a fixed [state] for UI states and interaction checks. */
  private fun mockViewModel(state: EmailSignInUIState): EmailSignInViewModel =
      mockk<EmailSignInViewModel>(relaxed = true).also {
        every { it.uiState } returns MutableStateFlow(state)
      }

  @Before
  fun setUp() {
    every { repository.currentUser } returns null
    viewModel = EmailSignInViewModel(repository, terms, connectivity)
    googleSignInCount = 0
  }

  /** Composes the screen with [model] and counts navigation callback invocations. */
  private fun setScreen(model: EmailSignInViewModel = viewModel) {
    composeTestRule.setContent {
      EmailSignInScreen(
          credentialManager = credentialManager,
          emailSignInViewModel = model,
          onGoogleSignIn = { googleSignInCount++ },
      )
    }
  }

  // Many small tests so that debugging is easier if several assertions fail
  @Test
  fun screenShowsHeader() {
    setScreen()
    composeTestRule.onNodeWithTag(AmberHeaderTestTags.HEADER).assertIsDisplayed()
  }

  @Test
  fun screenShowsTermsFooter() {
    setScreen()
    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER).assertIsDisplayed()
  }

  @Test
  fun theScreenSaysWhatAmberIsFor_andShowsTheGoogleButton() {
    setScreen()

    composeTestRule
        .onNodeWithTag(EmailSignInTestTags.TAGLINE)
        .assertTextEquals(string(R.string.signInTagline))
    composeTestRule
        .onNodeWithTag(EmailSignInTestTags.DESCRIPTION)
        .assertTextEquals(string(R.string.signInDescription))
    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.HIGHLIGHTS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER)
        .assertTextEquals(
            ApplicationProvider.getApplicationContext<Context>()
                .getString(
                    R.string.signInTermsFooter,
                    string(R.string.termsOfServiceTitle),
                    string(R.string.privacyPolicyTitle),
                )
        )
  }

  @Test
  @Config(qualifiers = "fr")
  fun theScreenIsInFrenchWhenThePhoneIsInFrench() {
    setScreen()

    composeTestRule
        .onNodeWithTag(EmailSignInTestTags.TAGLINE)
        .assertTextEquals("Vos souvenirs, à portée de main")
    composeTestRule
        .onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON)
        .assertTextEquals("Se connecter avec Google")
  }

  @Test
  fun googleButtonIsEnabledByDefault() {
    setScreen()
    composeTestRule.onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun previewShowsTheGoogleButton() {
    composeTestRule.setContent { EmailSignInContentPreview() }
    composeTestRule.onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun googleButtonShowsSigningInTextDuringLoading() {
    setScreen(mockViewModel(EmailSignInUIState(isLoading = true)))
    composeTestRule
        .onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON)
        .assertTextEquals(string(R.string.signInGoogleLoading))
  }

  @Test
  fun googleButtonIsDisabledDuringLoading() {
    setScreen(mockViewModel(EmailSignInUIState(isLoading = true)))
    composeTestRule.onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun existingUserInvokesGoogleNavigationCallback() {
    every { repository.currentUser } returns AuthUser("existing-user")
    setScreen(EmailSignInViewModel(repository, terms, connectivity))
    composeTestRule.waitForIdle()

    assertEquals(1, googleSignInCount)
  }

  @Test
  fun googleButtonClickStartsGoogleSignIn() {
    val model = mockViewModel(EmailSignInUIState())
    setScreen(model)

    composeTestRule.onNodeWithTag(EmailSignInTestTags.GOOGLE_BUTTON).performClick()

    verify(exactly = 1) { model.onGoogleSignInClick(any(), credentialManager) }
  }

  @Test
  fun displayedErrorIsShownInAPopup() {
    setScreen(mockViewModel(EmailSignInUIState(errorMessageRes = R.string.signInErrorFailed)))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.signInErrorFailed))
  }

  @Test
  fun closingTheErrorPopupClearsTheErrorInViewModel() {
    val model = mockViewModel(EmailSignInUIState(errorMessageRes = R.string.signInErrorFailed))
    setScreen(model)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { model.clearError() }
  }

  @Test
  @Config(qualifiers = "fr")
  fun noGoogleAccountErrorPopupIsShownInFrench() {
    setScreen(
        mockViewModel(EmailSignInUIState(errorMessageRes = R.string.signInErrorNoGoogleAccount))
    )

    // Don't assert on the exact text, so rewording it doesn't break the test. The test checks that
    // the popup is shown and that its message isn't in English, which is the default fallback.
    val context = ApplicationProvider.getApplicationContext<Context>()
    val english = Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
    val englishText =
        context.createConfigurationContext(english).getString(R.string.signInErrorNoGoogleAccount)
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText(englishText).assertDoesNotExist()
  }

  @Test
  fun noExistingUserDoesNotInvokeGoogleNavigationCallback() {
    setScreen()
    composeTestRule.waitForIdle()

    assertEquals(0, googleSignInCount)
  }

  @Test
  fun screenWithDefaultArgumentsUsesProviderRepository() {
    every { repository.currentUser } returns AuthUser("existing-user")
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.repository } returns repository
    mockkObject(TermsConsentRepositoryProvider.Companion)
    every { TermsConsentRepositoryProvider.default } returns
        TermsConsentRepositoryProvider { terms }
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.monitor } returns FakeConnectivityMonitor()
    try {
      composeTestRule.setContent { EmailSignInScreen(onGoogleSignIn = { googleSignInCount++ }) }
      composeTestRule.waitForIdle()

      verify { repository.currentUser }
      assertEquals(1, googleSignInCount)
    } finally {
      unmockkObject(
          AuthRepositoryProvider,
          TermsConsentRepositoryProvider.Companion,
          ConnectivityMonitorProvider,
      )
    }
  }

  @Test
  fun theConsentPopup_acceptsOrDeclines_andADeclineSaysWhySignInDidntStart() {
    val model = mockViewModel(EmailSignInUIState(isConsentDialogOpen = true))
    setScreen(model)

    composeTestRule
        .onNodeWithTag(AuthenticationComponentTestTags.CONSENT_DIALOG)
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.consentPointShare)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AuthenticationComponentTestTags.CONSENT_ACCEPT)
        .performScrollTo()
        .performClick()
    verify(exactly = 1) { model.acceptTerms(any(), credentialManager) }
    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.CONSENT_DECLINE).performClick()
    verify(exactly = 1) { model.declineTerms() }
  }

  @Test
  fun eachLinkOfTheFooter_opensItsDocument_untilItIsClosed() {
    setScreen()

    TermsDocument.entries.forEach { document ->
      composeTestRule
          .onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER)
          .performFirstLinkClick { (it.item as LinkAnnotation.Clickable).tag == document.name }
      composeTestRule.onNodeWithText(string(document.titleRes)).assertIsDisplayed()
      composeTestRule.onNodeWithText(string(document.bodyRes)).assertExists()
      composeTestRule
          .onNodeWithTag(AuthenticationComponentTestTags.TERMS_DOCUMENT_ACTION)
          .performScrollTo()
          .performClick()
      composeTestRule
          .onNodeWithTag(AuthenticationComponentTestTags.TERMS_DOCUMENT)
          .assertDoesNotExist()
    }
  }
}
