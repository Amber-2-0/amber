// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.ui.calendar.Calendar
import com.github.se.amber.ui.caregiver.upload.DisplayButton
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialogForErrors
import java.time.LocalDate

object CaregiverHomeTestTags {
  const val TITLE = "caregiver_home_title"
  const val WELCOME_TEXT = "caregiver_home_welcome_text"
  const val CREATE_CARE_CIRCLE_BUTTON = "caregiver_home_create_care_circle_button"
  const val ENTER_INVITATION_BUTTON = "caregiver_home_enter_invitation_button"
  const val CALENDAR_TITLE = "caregiver_home_calendar_title"
  const val CALENDAR_HINT = "caregiver_home_calendar_hint"
  const val LOADING = "caregiver_home_loading"
}

/**
 * Displays the caregiver home screen.
 *
 * It will evolve over the coming weeks. This basic structure is here to enable the implementation
 * of navigation. Sign-out is available from the parameters screen.
 *
 * Until the active care circle is known, only a loading indicator shows under the title. When the
 * caregiver belongs to no care circle, the calendar is replaced by two buttons: one to create a
 * care circle and one to enter an invitation.
 *
 * Otherwise, a click on a day of the calendar opens the popup of that day, from which an
 * appointment can be added on that day.
 *
 * @param viewModel ViewModel providing the patient information displayed on the screen.
 * @param onTabSelected Callback invoked when the user selects a bottom navigation tab.
 * @param onAddAppointmentClick Callback invoked with the day of the popup when its add button is
 *   clicked, the day of the appointment to add.
 * @param onCreateCareCircleClick Callback invoked when the user clicks the button to create a care
 *   circle.
 * @param onEnterInvitationClick Callback invoked when the user clicks the button to enter an
 *   invitation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaregiverHomeScreen(
    viewModel: CaregiverHomeViewModel = viewModel(),
    onTabSelected: (Tab) -> Unit = {},
    onAddAppointmentClick: (LocalDate) -> Unit = {},
    onCreateCareCircleClick: () -> Unit = {},
    onEnterInvitationClick: () -> Unit = {},
) {

  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val shouldShowNoPatient =
      uiState.careCircle.id.isNotBlank() && uiState.careCircle.patientId.isBlank()

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = viewModel::clearErrorMsg,
        isPatient = false,
    )
  }

  Scaffold(
      topBar = {
        CenterAlignedTopAppBar(
            title = {
              DisplayCaregiverTitle(
                  title = stringResource(R.string.caregiverHomeTitle),
                  modifier = Modifier.testTag(CaregiverHomeTestTags.TITLE),
              )
            }
        )
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = CaregiverTab.Home,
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
                    .padding(
                        horizontal = CAREGIVER_PADDING_MEDIUM,
                        vertical = CAREGIVER_PADDING_SMALL,
                    ),
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (uiState.isLoadingCircle) {
            CircularProgressIndicator(
                modifier =
                    Modifier.padding(top = CAREGIVER_PADDING_ENORMOUS)
                        .testTag(CaregiverHomeTestTags.LOADING)
            )
          } else {
            Text(
                text =
                    when {
                      uiState.patient.uid.isNotBlank() ->
                          stringResource(
                              R.string.caregiverHomeWelcomePatient,
                              uiState.patient.person.firstName,
                          )
                      uiState.hasNoCircle ->
                          stringResource(R.string.caregiverHomeWelcomeNoCareCircle)
                      shouldShowNoPatient -> stringResource(R.string.caregiverHomeWelcomeNoPatient)
                      // Keep the welcome area empty until a linked patient's profile has loaded.
                      else -> ""
                    },
                modifier = Modifier.fillMaxWidth().testTag(CaregiverHomeTestTags.WELCOME_TEXT),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (uiState.hasNoCircle) {
              DisplayButton(
                  modifier =
                      Modifier.testTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
                          .padding(top = CAREGIVER_PADDING_ENORMOUS),
                  icon = Icons.Outlined.Add,
                  text = stringResource(R.string.caregiverParameterCreateCareCircle),
                  description = stringResource(R.string.caregiverParameterCreateCareCircle),
                  onClick = onCreateCareCircleClick,
              )
              DisplayButton(
                  modifier = Modifier.testTag(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON),
                  icon = Icons.Outlined.Mail,
                  text = stringResource(R.string.caregiverParameterEnterInvitation),
                  description = stringResource(R.string.caregiverParameterEnterInvitation),
                  onClick = onEnterInvitationClick,
              )
            } else {
              DisplayCaregiverTitle(
                  modifier =
                      Modifier.padding(top = CAREGIVER_PADDING_ENORMOUS)
                          .testTag(CaregiverHomeTestTags.CALENDAR_TITLE),
                  title =
                      if (uiState.careCircle.name.isNotBlank()) {
                        stringResource(R.string.caregiverHomeCalendarTitle, uiState.careCircle.name)
                      } else {
                        // The care circle failed to load, or has no name.
                        stringResource(R.string.calendarTitle)
                      },
                  titleStyle = MaterialTheme.typography.titleLarge,
              )
              Calendar(
                  onAddAppointmentClick = onAddAppointmentClick,
                  isPatient = false,
              )
              // Its default text and icon sizes are the ones of the caregiver calendar.
              DisplayInformation(
                  modifier = Modifier.fillMaxWidth().testTag(CaregiverHomeTestTags.CALENDAR_HINT),
                  sentences =
                      listOf(
                          stringResource(R.string.calendarHintCircle),
                          stringResource(R.string.calendarHintClickCaregiver),
                      ),
              )
            }
          }
        }
      },
  )
}

/** Preview of [CaregiverHomeScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun CaregiverHomeScreenPreview() {
  AmberAppTheme(dynamicColor = false) { CaregiverHomeScreen() }
}
