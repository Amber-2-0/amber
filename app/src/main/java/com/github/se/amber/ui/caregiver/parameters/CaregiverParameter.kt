// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Lou-Anne Maier, with assistance from Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.parameters

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconText
import com.github.se.amber.ui.caregiver.DisplayCaregiverSection
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.navigation.AmberTopBar
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.utils.PopupDialogForErrors

/** Test tags of [CaregiverParameterScreen]. */
object CaregiverParametersTestTags {
  const val TITLE = "caregiver_parameter_title"
  const val BOARD_OF_PEOPLE_BUTTON = "caregiver_parameter_board_of_people_button"
  const val CREATE_CARE_CIRCLE_BUTTON = "caregiver_parameter_create_care_circle_button"
  const val SWITCH_CARE_CIRCLE_BUTTON = "caregiver_parameter_switch_care_circle_button"
  const val SAVED_PLACES_BUTTON = "caregiver_parameter_saved_places_button"
  const val CREATE_INVITATION_BUTTON = "caregiver_parameter_create_invitation_button"
  const val ENTER_INVITATION_BUTTON = "caregiver_parameter_enter_invitation_button"
  const val SIGN_OUT_BUTTON = "caregiver_parameter_sign_out_button"
  const val DELETE_ACCOUNT_BUTTON = "caregiver_parameter_delete_account_button"
  const val FAKE_SIGN_IN_BUTTON = "caregiver_parameter_fake_sign_in_button"
  const val PEOPLE_SECTION = "caregiver_parameter_people_section"
  const val PLACES_SECTION = "caregiver_parameter_places_section"
  const val CIRCLES_SECTION = "caregiver_parameter_circles_section"
  const val INVITATIONS_SECTION = "caregiver_parameter_invitations_section"
  const val ACCOUNT_SECTION = "caregiver_parameter_account_section"
}

/**
 * Displays the caregiver parameters screen.
 *
 * Invitation actions stay on this screen. Sign-out is confirmed on a shared screen reached through
 * [onSignOutClick].
 *
 * @param viewModel ViewModel providing the UI state of the screen.
 * @param onTabSelected Callback invoked when the user selects a bottom navigation tab.
 * @param onCreateCareCircleClick Callback invoked when the user creates a new care circle.
 * @param onSwitchCareCircleClick Callback invoked when the user opens care circle selection.
 * @param onSavedPlacesClick Callback invoked when the user opens the saved places list.
 * @param onCreateInvitationClick Callback invoked when the user creates an invitation.
 * @param onEnterInvitationClick Callback invoked when the user enters an invitation.
 * @param onSignOutClick Callback invoked when the user opens the sign-out confirmation screen.
 * @param onDeleteAccountClick Callback invoked when the user opens account deletion.
 * @param onFakeSignInClick Callback invoked when the user opens the fake sign-in screen, shown
 *   during the presentation.
 */
@Composable
fun CaregiverParameterScreen(
    viewModel: CaregiverParameterViewModel = viewModel(),
    onTabSelected: (Tab) -> Unit = {},
    onBoardOfPeopleClick: () -> Unit = {},
    onCreateCareCircleClick: () -> Unit = {},
    onSwitchCareCircleClick: () -> Unit = {},
    onSavedPlacesClick: () -> Unit = {},
    onCreateInvitationClick: () -> Unit = {},
    onEnterInvitationClick: () -> Unit = {},
    onSignOutClick: () -> Unit = {},
    onDeleteAccountClick: () -> Unit = {},
    onFakeSignInClick: () -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = false,
    )
  }

  Scaffold(
      topBar = {
        AmberTopBar {
          DisplayCaregiverTitle(
              modifier = Modifier.testTag(CaregiverParametersTestTags.TITLE),
              title = stringResource(R.string.caregiverParameterTitle),
          )
        }
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = CaregiverTab.Setting,
            onTabSelected = onTabSelected,
            tabs = CaregiverTab.caregiverTabs,
            modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
        )
      },
      content = { paddingValues ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(CAREGIVER_PADDING_MEDIUM),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_BIG),
        ) {
          DisplayCaregiverSection(
              title = stringResource(R.string.caregiverParameterPeopleSection),
              titleTestTag = CaregiverParametersTestTags.PEOPLE_SECTION,
          ) {
            ParameterRow(
                testTag = CaregiverParametersTestTags.BOARD_OF_PEOPLE_BUTTON,
                icon = Icons.Outlined.PersonSearch,
                text = stringResource(R.string.caregiverParameterBoardOfPeople),
                onClick = onBoardOfPeopleClick,
            )
          }
          DisplayCaregiverSection(
              title = stringResource(R.string.caregiverParameterPlacesSection),
              titleTestTag = CaregiverParametersTestTags.PLACES_SECTION,
          ) {
            ParameterRow(
                testTag = CaregiverParametersTestTags.SAVED_PLACES_BUTTON,
                icon = Icons.Outlined.Place,
                text = stringResource(R.string.caregiverParameterSavedPlaces),
                onClick = onSavedPlacesClick,
            )
          }
          DisplayCaregiverSection(
              title = stringResource(R.string.caregiverParameterCirclesSection),
              titleTestTag = CaregiverParametersTestTags.CIRCLES_SECTION,
          ) {
            ParameterRow(
                testTag = CaregiverParametersTestTags.SWITCH_CARE_CIRCLE_BUTTON,
                icon = Icons.Outlined.SwapHoriz,
                text = stringResource(R.string.caregiverParameterSwitchCareCircle),
                onClick = onSwitchCareCircleClick,
            )
            ParameterRow(
                testTag = CaregiverParametersTestTags.CREATE_CARE_CIRCLE_BUTTON,
                icon = Icons.Outlined.Add,
                text = stringResource(R.string.caregiverParameterCreateCareCircle),
                onClick = onCreateCareCircleClick,
            )
          }
          DisplayCaregiverSection(
              title = stringResource(R.string.caregiverParameterInvitationsSection),
              titleTestTag = CaregiverParametersTestTags.INVITATIONS_SECTION,
          ) {
            ParameterRow(
                testTag = CaregiverParametersTestTags.CREATE_INVITATION_BUTTON,
                icon = Icons.Outlined.PersonAdd,
                text = stringResource(R.string.caregiverParameterCreateInvitation),
                onClick = onCreateInvitationClick,
            )
            ParameterRow(
                testTag = CaregiverParametersTestTags.ENTER_INVITATION_BUTTON,
                icon = Icons.Outlined.Mail,
                text = stringResource(R.string.caregiverParameterEnterInvitation),
                onClick = onEnterInvitationClick,
            )
          }
          DisplayCaregiverSection(
              title = stringResource(R.string.caregiverParameterAccountSection),
              titleTestTag = CaregiverParametersTestTags.ACCOUNT_SECTION,
          ) {
            ParameterRow(
                testTag = CaregiverParametersTestTags.SIGN_OUT_BUTTON,
                icon = Icons.AutoMirrored.Outlined.Logout,
                text = stringResource(R.string.caregiverParameterSignOut),
                onClick = onSignOutClick,
            )
            ParameterRow(
                testTag = CaregiverParametersTestTags.DELETE_ACCOUNT_BUTTON,
                icon = Icons.Outlined.Delete,
                text = stringResource(R.string.caregiverParameterDeleteAccount),
                isDestructive = true,
                onClick = onDeleteAccountClick,
            )
            // For the presentation: shows the sign-in screen without signing out
            ParameterRow(
                testTag = CaregiverParametersTestTags.FAKE_SIGN_IN_BUTTON,
                icon = Icons.AutoMirrored.Outlined.Login,
                text = stringResource(R.string.caregiverParameterFakeSignIn),
                onClick = onFakeSignInClick,
            )
          }
        }
      },
  )
}

/**
 * One action of the parameters screen. Its text names the action, so the icon has no description.
 *
 * @param testTag test tag of the row.
 * @param icon icon of the action.
 * @param text name of the action.
 * @param isDestructive whether the action cannot be undone. The row is then in the error colors.
 * @param onClick called when the row is pressed.
 */
@Composable
internal fun ParameterRow(
    testTag: String = "",
    icon: ImageVector = Icons.Outlined.Add,
    text: String = "",
    isDestructive: Boolean = false,
    onClick: () -> Unit = {},
) {
  val colorScheme = MaterialTheme.colorScheme
  DisplayBoxWithIconText(
      modifier = Modifier.testTag(testTag),
      icon = icon,
      text = text,
      style = MaterialTheme.typography.titleMedium,
      containerColor =
          if (isDestructive) colorScheme.errorContainer else colorScheme.tertiaryContainer,
      contentColor = if (isDestructive) colorScheme.onErrorContainer else colorScheme.onSurface,
      // Like the Upload rows, so the circle stands out from the row
      iconContainerColor = if (isDestructive) colorScheme.error else colorScheme.surface,
      iconColor = if (isDestructive) colorScheme.onError else colorScheme.primary,
      onClick = onClick,
  )
}

/** Preview of [CaregiverParameterScreen], including the create-care-circle button. */
@Preview(name = "Caregiver parameters", showBackground = true, showSystemUi = true)
@Composable
internal fun CaregiverParameterScreenPreview() {
  val viewModel = remember { CaregiverParameterViewModel() }
  AmberAppTheme(dynamicColor = false) { CaregiverParameterScreen(viewModel = viewModel) }
}
