// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication.signOut

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.authentication.DisplayAuthenticationButton
import com.github.se.amber.ui.authentication.authenticationTextStyle
import com.github.se.amber.ui.navigation.CancelTopBar
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.utils.PopupDialogForErrors

/** Test tags of [SignOutScreen]. */
object SignOutTestTags {
  const val TITLE = "sign_out_title"
  const val EXPLANATION = "sign_out_explanation"
  const val UNSENT_WARNING = "sign_out_unsent_warning"
  const val BUTTON = "sign_out_button"
}

/**
 * Confirmation screen shared by caregiver and patient parameters.
 *
 * Shows a short explanation and a confirmation button built with the shared patient or caregiver
 * button helper. Navigation after a successful sign-out is handled by [onSignedOut].
 *
 * The screen is shared by both roles: [isPatient] selects the patient or caregiver title, buttons,
 * padding and text size. Patient screens use larger elements.
 *
 * @param isPatient Boolean indicating if the user viewing the screen is a Patient.
 * @param viewModel ViewModel that performs the sign-out.
 * @param onSignedOut Called once sign-out succeeds.
 * @param onBack Called when the user cancels from the top bar.
 */
@Composable
fun SignOutScreen(
    isPatient: Boolean = true,
    viewModel: SignOutViewModel = viewModel(),
    onSignedOut: () -> Unit = {},
    onBack: () -> Unit = {},
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val textStyle = authenticationTextStyle(isPatient)
  val padding = if (isPatient) PATIENT_PADDING_MEDIUM else CAREGIVER_PADDING_BIG
  val resources = LocalResources.current

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = isPatient,
    )
  }

  // Only caregivers add media, places and appointments
  LaunchedEffect(isPatient) { if (!isPatient) viewModel.checkUnsentChanges() }

  LaunchedEffect(uiState.signedOut) {
    if (uiState.signedOut) {
      onSignedOut()
      Toast.makeText(context, resources.getString(R.string.signOutSuccess), Toast.LENGTH_SHORT)
          .show()
    }
  }

  Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentColor = MaterialTheme.colorScheme.onBackground,
      topBar = {
        CancelTopBar(
            title = stringResource(R.string.signOutTitle),
            titleTestTag = SignOutTestTags.TITLE,
            isPatient = isPatient,
            onBackClick = onBack,
        )
      },
      content = { paddingValues ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
          Column(
              modifier =
                  Modifier.fillMaxWidth()
                      .verticalScroll(rememberScrollState())
                      .heightIn(min = maxHeight)
                      .padding(horizontal = padding),
              verticalArrangement = Arrangement.spacedBy(padding, Alignment.CenterVertically),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // The explanation is on a calm card, so the one button below is the only action
            // Orange, like the selected tab: signing out is ordinary, not a deletion
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
              Text(
                  text = stringResource(R.string.signOutExplanation),
                  style = textStyle,
                  textAlign = TextAlign.Center,
                  modifier =
                      Modifier.fillMaxWidth().padding(padding).testTag(SignOutTestTags.EXPLANATION),
              )
            }
            if (!isPatient && uiState.hasUnsentChanges) {
              Surface(
                  shape = MaterialTheme.shapes.large,
                  color = MaterialTheme.colorScheme.errorContainer,
                  contentColor = MaterialTheme.colorScheme.onErrorContainer,
              ) {
                Text(
                    text = stringResource(R.string.signOutUnsentWarning),
                    style = textStyle,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(padding)
                            .testTag(SignOutTestTags.UNSENT_WARNING),
                )
              }
            }
            DisplayAuthenticationButton(
                isPatient = isPatient,
                text = stringResource(R.string.signOutButton),
                onClick = viewModel::signOut,
                enabled = !uiState.signedOut && !uiState.isSigningOut,
                // Signing in again undoes it, so a patient gets the neutral style, not the red one
                isIrreversible = false,
                testTag = SignOutTestTags.BUTTON,
            )
          }
        }
      },
  )
}

/** Preview of [SignOutScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun SignOutScreenPreview() {
  AmberAppTheme(dynamicColor = false) {
    // Omit onSignedOut/onBack so their default branches are exercised by preview/tests.
    // Reuses the preview ViewModel from SignOutUtils (constructed outside a composable).
    SignOutScreen(viewModel = previewSignOutViewModel)
  }
}
