// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication.accountDeletion

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.authentication.DisplayAuthenticationButton
import com.github.se.amber.ui.authentication.authenticationTextStyle
import com.github.se.amber.ui.navigation.CancelTopBar
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.theme.WEIGHT_FIFTEENTH
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.utils.PopupDialogForErrors
import com.github.se.amber.ui.utils.asString

/** Tags for the title, explanation, and confirmation button. */
object DeleteAccountTestTags {
  const val TITLE = "delete_account_title"
  const val EXPLANATION = "delete_account_explanation"
  const val WARNINGS = "delete_account_warnings"
  const val BUTTON = "delete_account_button"
}

/**
 * Confirms permanent deletion of a caregiver account.
 *
 * Family consequences are loaded before the button appears. During deletion the screen shows
 * progress and prevents leaving through Cancel or system Back. The repository restarts the app on
 * success, so this screen does not navigate after confirmation.
 *
 * The screen is shared by both roles: [isPatient] selects the patient or caregiver title, buttons,
 * padding and text size. Patient screens use larger text.
 *
 * @param isPatient Boolean indicating if the user viewing the screen is a Patient.
 * @param viewModel Owns the warnings, reauthentication, deletion, and retry state.
 * @param credentialManager Requests a fresh Google credential when deletion is confirmed.
 * @param onBack Returns to parameters when deletion is not running.
 */
@Composable
fun DeleteAccountScreen(
    isPatient: Boolean = true,
    viewModel: DeleteAccountViewModel = viewModel(),
    credentialManager: CredentialManager = CredentialManager.create(LocalContext.current),
    onBack: () -> Unit = {},
) {
  val context = LocalContext.current
  val resources = LocalResources.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val textStyle = authenticationTextStyle(isPatient)
  val padding = if (isPatient) PATIENT_PADDING_MEDIUM else CAREGIVER_PADDING_BIG

  // Consume system Back while the deletion request is in progress.
  BackHandler(enabled = uiState.isDeleting) {}
  LaunchedEffect(Unit) { viewModel.loadWarnings() }

  uiState.errorMessageRes?.let { errorMessageRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMessageRes,
        onDismiss = viewModel::clearError,
        isPatient = isPatient,
    )
  }

  Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentColor = MaterialTheme.colorScheme.onBackground,
      topBar = {
        // No way back while the account is being deleted
        CancelTopBar(
            title = stringResource(R.string.deleteAccountTitle),
            titleTestTag = DeleteAccountTestTags.TITLE,
            isPatient = isPatient,
            showCancel = !uiState.isDeleting,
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
                      .padding(
                          start = padding,
                          end = padding,
                          bottom = maxHeight * WEIGHT_FIFTEENTH,
                      ),
              verticalArrangement = Arrangement.spacedBy(padding, Alignment.CenterVertically),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            // The warning is shown even when this account is not the last one in a community
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
              Row(
                  modifier = Modifier.padding(padding),
                  horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null, // the explanation next to it says it
                    modifier = Modifier.size(PATIENT_ICON_SIZE),
                )
                Text(
                    text =
                        stringResource(
                            if (isPatient) R.string.deleteAccountPatientExplanation
                            else R.string.deleteAccountCaregiverExplanation
                        ),
                    style = textStyle,
                    modifier =
                        Modifier.weight(WEIGHT_ONE).testTag(DeleteAccountTestTags.EXPLANATION),
                )
              }
            }
            if (uiState.warnings.isNotEmpty()) {
              DeleteAccountWarnings(
                  modifier = Modifier.testTag(DeleteAccountTestTags.WARNINGS),
                  warnings = uiState.warnings.map { it.asString(resources) },
                  textStyle = textStyle,
                  padding = padding,
              )
            }
            when {
              uiState.isDeleting -> {
                Text(
                    text = stringResource(R.string.deleteAccountProgress),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = textStyle,
                    textAlign = TextAlign.Center,
                )
              }
              uiState.warningsLoaded -> {
                DisplayAuthenticationButton(
                    isPatient = isPatient,
                    text =
                        if (uiState.localCleanupNeeded)
                            stringResource(R.string.deleteAccountCleanupLabel)
                        else stringResource(R.string.deleteAccountTitle),
                    onClick = { viewModel.deleteAccount(context, credentialManager) },
                    isIrreversible = true,
                    testTag = DeleteAccountTestTags.BUTTON,
                )
              }
              uiState.isLoading -> {
                Text(
                    text = stringResource(R.string.deleteAccountCheckingLabel),
                    color = MaterialTheme.colorScheme.onBackground,
                    style = textStyle,
                )
              }
              else -> {
                DisplayAuthenticationButton(
                    isPatient = isPatient,
                    text = stringResource(R.string.deleteAccountRetryLabel),
                    onClick = viewModel::loadWarnings,
                    // Retrying only reloads the warnings: it deletes nothing
                    isIrreversible = false,
                )
              }
            }
          }
        }
      },
  )
}

/**
 * The consequences of the deletion, on one error card with a warning icon: a warning is never told
 * by its color alone.
 *
 * @param padding Padding inside the card, larger for a patient. It has no default on purpose: it
 *   depends on the role, which the screen always knows, so a default would only hide a wrong size.
 * @param modifier Modifier applied to the card.
 * @param warnings The warnings, already translated, one per line.
 * @param textStyle Style of the warnings, larger for a patient.
 */
@Composable
private fun DeleteAccountWarnings(
    padding: Dp,
    modifier: Modifier = Modifier,
    warnings: List<String> = emptyList(),
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
) {
  Surface(
      modifier = modifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.large,
      color = MaterialTheme.colorScheme.errorContainer,
      contentColor = MaterialTheme.colorScheme.onErrorContainer,
  ) {
    Row(
        modifier = Modifier.padding(padding),
        horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Outlined.WarningAmber,
          contentDescription = null, // the warnings next to it say it all
          modifier = Modifier.size(PATIENT_ICON_SIZE),
      )
      Column(
          modifier = Modifier.weight(WEIGHT_ONE),
          verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
      ) {
        warnings.forEach { warning -> Text(text = warning, style = textStyle) }
      }
    }
  }
}

/**
 * Preview of [DeleteAccountWarnings] with a caregiver's padding, using the Amber application theme.
 * It is internal so that a test renders it, which also covers the card's default values.
 */
@Preview(showBackground = true)
@Composable
internal fun DeleteAccountWarningsPreview() {
  AmberAppTheme(dynamicColor = false) {
    DeleteAccountWarnings(
        padding = CAREGIVER_PADDING_BIG,
        warnings =
            listOf(
                stringResource(
                    R.string.deleteAccountLastCaregiverWarning,
                    stringResource(R.string.title_activity_main),
                )
            ),
    )
  }
}
