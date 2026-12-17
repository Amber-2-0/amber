// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.patient.parameters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.AmberTopBar
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.patient.DisplayPatientBoxWithIconText
import com.github.se.amber.ui.patient.DisplayPatientTitle
import com.github.se.amber.ui.patient.PatientBoxWithIconTextStyle
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.utils.PopupDialogForErrors

/** Test tags of [PatientParameterScreen]. */
object PatientParameterTestTags {
  const val TITLE = "patient_parameter_title"
  const val SIGN_OUT_BUTTON = "patient_parameter_sign_out_button"
  const val DELETE_BUTTON = "patient_parameter_delete_button"
  const val FAKE_SIGN_IN_BUTTON = "patient_parameter_fake_sign_in_button"
}

/**
 * Patient parameters screen.
 *
 * For now it only exposes navigation to the shared sign-out confirmation screen.
 *
 * @param viewModel ViewModel providing the UI state of the screen.
 * @param onTabSelected Callback invoked when the user selects a bottom navigation tab.
 * @param onSignOutClick Callback invoked when the user chooses to open the sign-out screen.
 * @param onDeleteAccountClick Callback invoked when the user chooses to open the delete screen.
 * @param onFakeSignInClick Callback invoked when the user opens the fake sign-in screen, shown
 *   during the presentation.
 */
@Composable
fun PatientParameterScreen(
    viewModel: PatientParameterViewModel = viewModel(),
    onTabSelected: (Tab) -> Unit = {},
    onSignOutClick: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
    onFakeSignInClick: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = true,
    )
  }

  Scaffold(
      topBar = {
        AmberTopBar {
          DisplayPatientTitle(
              title = stringResource(R.string.patientParameterTitle),
              testTag = PatientParameterTestTags.TITLE,
          )
        }
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = PatientTab.Setting,
            onTabSelected = onTabSelected,
            tabs = PatientTab.patientTabs,
            modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(PATIENT_PADDING_MEDIUM),
            verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_MEDIUM),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          DisplayPatientBoxWithIconText(
              modifier = Modifier.testTag(PatientParameterTestTags.SIGN_OUT_BUTTON),
              icon = Icons.AutoMirrored.Outlined.Logout,
              text = stringResource(R.string.patientParameterSignOut),
              onClick = onSignOutClick,
          )
          DisplayPatientBoxWithIconText(
              modifier = Modifier.testTag(PatientParameterTestTags.DELETE_BUTTON),
              icon = Icons.Outlined.Delete,
              text = stringResource(R.string.patientParameterDeleteAccount),
              rowStyle = PatientBoxWithIconTextStyle.ATTENTION,
              onClick = onDeleteAccountClick,
          )
          // For the presentation: shows the sign-in screen without signing out
          DisplayPatientBoxWithIconText(
              modifier = Modifier.testTag(PatientParameterTestTags.FAKE_SIGN_IN_BUTTON),
              icon = Icons.AutoMirrored.Outlined.Login,
              text = stringResource(R.string.caregiverParameterFakeSignIn),
              onClick = onFakeSignInClick,
          )
        }
      },
  )
}

/** Preview of [PatientParameterScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun PatientParameterScreenPreview() {
  AmberAppTheme(dynamicColor = false) { PatientParameterScreen() }
}
