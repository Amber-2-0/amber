// Written with the aid of AI
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Grok (xAI) via Cursor.

package com.github.se.amber.ui.authentication

import android.content.Context
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.github.se.amber.R
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.consent.FakeTermsConsentRepository
import com.github.se.amber.data.consent.TermsConsentRepositoryProvider
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.ui.authentication.signIn.EmailSignInUIState
import com.github.se.amber.ui.authentication.signIn.EmailSignInViewModel
import com.github.se.amber.ui.utils.UiText
import com.google.firebase.FirebaseNetworkException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests [com.github.se.amber.ui.authentication.signIn.EmailSignInViewModel] state and Google
 * sign-in behavior.
 *
 * Mocked Credential Manager and repository responses cover successful sign-in, failures,
 * cancellation, missing credentials, and repeated attempts without live services.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EmailSignInViewModelTest {
  private val repository = mockk<AuthRepository>()
  private val context = mockk<Context>()
  private val credentialManager = mockk<CredentialManager>()
  private val terms = FakeTermsConsentRepository()
  private val connectivity = FakeConnectivityMonitor(online = true)
  private lateinit var viewModel: EmailSignInViewModel

  /** Stubs Credential Manager to return a credential for repository sign-in tests. */
  private fun stubCredential(): Credential {
    val credential = mockk<Credential>()
    val response = mockk<GetCredentialResponse>()
    every { response.credential } returns credential
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } returns
        response
    return credential
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
    every { repository.currentUser } returns null
    every { context.getString(R.string.default_web_client_id) } returns "client-id"
    viewModel = EmailSignInViewModel(repository, terms, connectivity)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun initialStateIsIdleAndEmpty() {
    assertEquals(EmailSignInUIState(), viewModel.uiState.value)
  }

  @Test
  fun initialStateIncludesExistingUser() {
    val user = AuthUser("existing-user")
    every { repository.currentUser } returns user

    assertEquals(
        user,
        EmailSignInViewModel(repository, terms, FakeConnectivityMonitor(online = true))
            .uiState
            .value
            .user,
    )
  }

  @Test
  fun defaultConstructorUsesProviderRepository() {
    val user = AuthUser("provider-user")
    every { repository.currentUser } returns user
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.repository } returns repository
    mockkObject(TermsConsentRepositoryProvider.Companion)
    every { TermsConsentRepositoryProvider.default } returns
        TermsConsentRepositoryProvider { terms }
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.monitor } returns FakeConnectivityMonitor(online = true)
    try {
      assertEquals(user, EmailSignInViewModel().uiState.value.user)
    } finally {
      unmockkObject(
          AuthRepositoryProvider,
          TermsConsentRepositoryProvider.Companion,
          ConnectivityMonitorProvider,
      )
    }
  }

  @Test
  fun aFirstSignIn_asksToAcceptTheTerms_withoutStartingSignIn() = runTest {
    viewModel.onGoogleSignInClick(context, credentialManager)
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isConsentDialogOpen)
    coVerify(exactly = 0) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
  }

  @Test
  fun declining_closesThePopup_andTryingAgainAsksAgain() = runTest {
    viewModel.onGoogleSignInClick(context, credentialManager)
    advanceUntilIdle()
    viewModel.declineTerms()
    assertFalse(viewModel.uiState.value.isConsentDialogOpen)
    assertFalse(terms.accepted.value)

    viewModel.onGoogleSignInClick(context, credentialManager)
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isConsentDialogOpen)
    coVerify(exactly = 0) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
  }

  @Test
  fun accepting_remembersIt_andSignsIn_evenIfItCantBeRemembered() = runTest {
    val user = AuthUser("signed-in")
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns Result.success(user)

    viewModel.onGoogleSignInClick(context, credentialManager)
    advanceUntilIdle()
    viewModel.acceptTerms(context, credentialManager)
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isConsentDialogOpen)
    assertTrue(terms.accepted.value)
    assertEquals(user, viewModel.uiState.value.user)

    // A full disk: sign-in still goes on, and this phone asks again next time
    val failing = FakeTermsConsentRepository().apply { failAccept = true }
    val other = EmailSignInViewModel(repository, failing, FakeConnectivityMonitor(online = true))
    other.acceptTerms(context, credentialManager)
    advanceUntilIdle()
    assertFalse(failing.accepted.value)
    assertEquals(user, other.uiState.value.user)
  }

  @Test
  fun accepting_waitsForTheSave_beforeSigningIn() = runTest {
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns
        Result.success(AuthUser("signed-in"))
    val save = CompletableDeferred<Unit>()
    terms.saveGate = save

    viewModel.acceptTerms(context, credentialManager)
    advanceUntilIdle()
    // Saving: shown as signing in, so the button can't start a second sign-in meanwhile
    assertTrue(viewModel.uiState.value.isLoading)
    coVerify(exactly = 0) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }

    save.complete(Unit)
    advanceUntilIdle()
    assertTrue(terms.accepted.value)
    coVerify(exactly = 1) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
  }

  @Test
  fun aTapBeforeThePhoneAnswers_waitsForIt_andDoesntAskAgainIfAccepted() = runTest {
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns
        Result.success(AuthUser("signed-in"))
    val slow = FakeTermsConsentRepository(accepted = true).apply { isRead.value = false }
    val waiting = EmailSignInViewModel(repository, slow, FakeConnectivityMonitor(online = true))

    waiting.onGoogleSignInClick(context, credentialManager)
    advanceUntilIdle()
    assertFalse(waiting.uiState.value.isConsentDialogOpen)
    coVerify(exactly = 0) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }

    slow.isRead.value = true
    advanceUntilIdle()
    assertFalse(waiting.uiState.value.isConsentDialogOpen)
    coVerify(exactly = 1) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
  }

  @Test
  fun termsAcceptedBefore_signInStartsAtOnce() = runTest {
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns
        Result.success(AuthUser("signed-in"))
    val accepted =
        EmailSignInViewModel(
            repository,
            FakeTermsConsentRepository(accepted = true),
            FakeConnectivityMonitor(online = true),
        )
    advanceUntilIdle()

    accepted.onGoogleSignInClick(context, credentialManager)
    advanceUntilIdle()

    assertFalse(accepted.uiState.value.isConsentDialogOpen)
    coVerify(exactly = 1) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
  }

  @Test
  fun clearErrorRemovesTheGoogleSignInError() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        IllegalStateException("Credential provider unavailable")
    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()
    assertEquals(UiText.Resource(R.string.signInErrorFailed), viewModel.uiState.value.error)

    viewModel.clearError()

    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun credentialFailureShowsErrorAndStopsLoading() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        IllegalStateException("Credential provider unavailable")

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    // The exception message is for logs; the user sees a translated message
    assertEquals(UiText.Resource(R.string.signInErrorFailed), viewModel.uiState.value.error)
    assertNull(viewModel.uiState.value.user)
  }

  @Test
  fun googleAttemptClearsPreviousErrorWhileLoading() = runTest {
    // A first Google sign-in fails, so an error is already shown
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        IllegalStateException("Credential provider unavailable")
    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()
    assertEquals(UiText.Resource(R.string.signInErrorFailed), viewModel.uiState.value.error)
    val pending = CompletableDeferred<Unit>()
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } coAnswers
        {
          pending.await()
          throw IllegalStateException("failed")
        }

    viewModel.signInWithGoogle(context, credentialManager)
    runCurrent()

    assertTrue(viewModel.uiState.value.isLoading)
    assertNull(viewModel.uiState.value.error)
    pending.complete(Unit)
    advanceUntilIdle()
  }

  // This test confirms that loading stay true and ends with "failed"
  // To prove the second sign-in attempt was ignored, we verify that Credential Manager was called
  // Exactly once: otherwise, the final error cannot tell one attempt from two correctly
  @Test
  fun secondGoogleAttemptWhileLoadingKeepsFirstAttempt() = runTest {
    val pending = CompletableDeferred<Unit>()
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } coAnswers
        {
          pending.await()
          throw IllegalStateException("failed")
        }

    viewModel.signInWithGoogle(context, credentialManager)
    runCurrent()
    viewModel.signInWithGoogle(context, credentialManager)

    assertTrue(viewModel.uiState.value.isLoading)
    pending.complete(Unit)
    advanceUntilIdle()
    coVerify(exactly = 1) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
  }

  @Test
  fun successfulGoogleSignInStoresUser() = runTest {
    val user = AuthUser("signed-in")
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns Result.success(user)

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(user, viewModel.uiState.value.user)
  }

  @Test
  fun successfulGoogleSignInStopsLoading() = runTest {
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns
        Result.success(AuthUser("signed-in"))

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun repositoryFailureShowsGenericMessage() = runTest {
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns
        Result.failure(IllegalStateException("Repository failed"))

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.signInErrorFailed), viewModel.uiState.value.error)
  }

  @Test
  fun cancelledAccountPickerStopsLoading() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        GetCredentialCancellationException()

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun cancelledAccountPickerShowsNoError() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        GetCredentialCancellationException()

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.error)
  }

  @Test
  fun missingGoogleAccountShowsDedicatedMessage() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        NoCredentialException()

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(
        UiText.Resource(R.string.signInErrorNoGoogleAccount),
        viewModel.uiState.value.error,
    )
  }

  @Test
  fun exceptionWithoutMessageShowsDefaultMessage() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        IllegalStateException()

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.signInErrorFailed), viewModel.uiState.value.error)
  }

  @Test
  fun offlineSignInShowsOfflineMessageWithoutRequestingCredential() = runTest {
    connectivity.isOnline.value = false

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    coVerify(exactly = 0) { credentialManager.getCredential(context, any<GetCredentialRequest>()) }
    assertEquals(UiText.Resource(R.string.signInErrorOffline), viewModel.uiState.value.error)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  @Test
  fun firebaseNetworkExceptionShowsOfflineMessage() = runTest {
    val credential = stubCredential()
    coEvery { repository.signInWithGoogle(credential) } returns
        Result.failure(FirebaseNetworkException("Offline"))

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.signInErrorOffline), viewModel.uiState.value.error)
  }

  @Test
  fun interruptedCredentialRequestShowsOfflineMessage() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        GetCredentialInterruptedException()

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.signInErrorOffline), viewModel.uiState.value.error)
  }

  @Test
  fun unknownCredentialExceptionShowsOfflineMessage() = runTest {
    coEvery { credentialManager.getCredential(context, any<GetCredentialRequest>()) } throws
        GetCredentialUnknownException()

    viewModel.signInWithGoogle(context, credentialManager)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.signInErrorOffline), viewModel.uiState.value.error)
  }
}
