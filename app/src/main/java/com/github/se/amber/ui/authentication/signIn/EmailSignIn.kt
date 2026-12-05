// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Composer via Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.authentication.signIn

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.utils.PopupDialogForErrors

/** Test tags of [EmailSignInScreen] and of its private helpers. */
internal object EmailSignInTestTags {
  const val TAGLINE = "email_sign_in_tagline"
  const val DESCRIPTION = "email_sign_in_description"
  const val GOOGLE_BUTTON = "email_sign_in_google_button"
}

/**
 * Displays the initial authentication screen where the user can authenticate using Google.
 *
 * Authentication state is provided by [EmailSignInViewModel]. Navigation is handled outside this
 * composable through callbacks.
 *
 * @param modifier Modifier applied to the root authentication layout.
 * @param context Android context used for Google authentication and to display error toasts.
 * @param credentialManager Credential Manager used for Google authentication.
 * @param onGoogleSignIn Called once a user is authenticated, either after a successful Google
 *   sign-in or because a user was already signed in when the screen opened.
 * @param emailSignInViewModel ViewModel holding the state of the screen.
 */
@Composable
fun EmailSignInScreen(
    modifier: Modifier = Modifier,
    context: Context = LocalContext.current,
    credentialManager: CredentialManager = remember(context) { CredentialManager.create(context) },
    onGoogleSignIn: () -> Unit = {},
    emailSignInViewModel: EmailSignInViewModel = viewModel(),
) {
  val uiState by emailSignInViewModel.uiState.collectAsStateWithLifecycle()
  // Configuration-aware resources, so the toast follows the app language
  val resources = LocalResources.current

  // Always call the latest callback, even if the caller recomposes with a new lambda
  val currentOnGoogleSignIn by rememberUpdatedState(onGoogleSignIn)

  // Navigate away as soon as a user is authenticated
  LaunchedEffect(uiState.user) {
    if (uiState.user != null) {
      currentOnGoogleSignIn()
    }
  }

  // Display an error popup when the error of the uiState is not null.
  // No role is known before sign-in, so the popup keeps the default (patient) style: larger text,
  // readable by everyone.
  uiState.errorMessageRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = emailSignInViewModel::clearError,
        isPatient = true,
    )
  }

  EmailSignInContent(
      modifier = modifier,
      uiState = uiState,
      onGoogleSignIn = { emailSignInViewModel.onGoogleSignInClick(context, credentialManager) },
      onAcceptTerms = { emailSignInViewModel.acceptTerms(context, credentialManager) },
      onDeclineTerms = emailSignInViewModel::declineTerms,
  )
}

/**
 * Stateless content of [EmailSignInScreen], rendered from [uiState] only.
 *
 * @param modifier Modifier applied to the root authentication layout.
 * @param uiState State to display.
 * @param onGoogleSignIn Called when the user presses the Google sign-in button.
 * @param onAcceptTerms Called when the user accepts the terms in the consent popup.
 * @param onDeclineTerms Called when the user closes the consent popup without accepting.
 */
@Composable
internal fun EmailSignInContent(
    modifier: Modifier = Modifier,
    uiState: EmailSignInUIState = EmailSignInUIState(),
    onGoogleSignIn: () -> Unit = {},
    onAcceptTerms: () -> Unit = {},
    onDeclineTerms: () -> Unit = {},
) {
  AuthenticationLayout(modifier = modifier, spacing = CAREGIVER_PADDING_REGULAR) {
    AuthenticationText(
        modifier = Modifier.testTag(EmailSignInTestTags.TAGLINE),
        text = stringResource(R.string.signInTagline),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary,
    )
    // What Amber keeps, shown before it's said
    AuthenticationHighlights(
        modifier = Modifier.padding(top = CAREGIVER_PADDING_MEDIUM),
        icons = signInHighlights,
    )
    AuthenticationText(
        modifier =
            Modifier.padding(bottom = CAREGIVER_PADDING_BIG)
                .testTag(EmailSignInTestTags.DESCRIPTION),
        text = stringResource(R.string.signInDescription),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    AuthenticationButton(
        text =
            stringResource(
                if (uiState.isLoading) R.string.signInGoogleLoading else R.string.signInGoogle
            ),
        onClick = onGoogleSignIn,
        modifier = Modifier.testTag(EmailSignInTestTags.GOOGLE_BUTTON),
        enabled = !uiState.isLoading,
        leadingIcon = painterResource(R.drawable.google_logo),
    )
  }
  if (uiState.isConsentDialogOpen) {
    ConsentDialog(onAccept = onAcceptTerms, onDecline = onDeclineTerms)
  }
}

/** Preview of [EmailSignInContent] with the Google sign-in, using the Amber application theme. */
@Preview(showBackground = true)
@Composable
@NonRestartableComposable
internal fun EmailSignInContentPreview() {
  AmberAppTheme { EmailSignInContent() }
}

/** What Amber keeps, in the order the description says it: photos, voices, places, appointments. */
private val signInHighlights =
    listOf(
        Icons.Outlined.Photo,
        Icons.Outlined.Mic,
        Icons.Outlined.Place,
        Icons.Outlined.Event,
    )
