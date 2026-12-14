// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.patient

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.PersonSearch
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
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.calendar.Calendar
import com.github.se.amber.ui.calendar.calendarBodyTextStyle
import com.github.se.amber.ui.calendar.calendarIconSize
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_BUTTON_WIDTH_BIG
import com.github.se.amber.ui.theme.PATIENT_PADDING_BIG
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.utils.DisplayInformation
import com.github.se.amber.ui.utils.PopupDialogForErrors

/** No-op [ProfileRepository] used by Compose previews (and preview-driven tests). */
private object PreviewPatientHomeProfileRepository : ProfileRepository {
  override suspend fun createProfile(person: Person, role: Role): Result<Unit> =
      Result.success(Unit)

  override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> =
      Result.success(Unit)

  override suspend fun getCurrentProfile(): Result<UserProfile?> = Result.success(null)

  override suspend fun getProfile(uid: String): Result<UserProfile?> = Result.success(null)
}

object PatientHomeTestTags {
  const val GREETINGS = "patient_home_greetings"
  const val LOADING = "patient_home_loading"
  const val TITLE = "patient_home_title"
  const val BOARD_OF_PEOPLE_BUTTON = "patient_home_board_of_people_button"
  const val GO_SOMEWHERE = "patient_home_go_somewhere"
  const val CALENDAR_TITLE = "patient_home_calendar_title"
  const val CALENDAR_HINT = "patient_home_calendar_hint"
}

/**
 * Displays the patient home screen.
 *
 * Sign-out is available from the parameters screen.
 *
 * @param homeViewModel ViewModel providing the patient profile displayed on the screen.
 * @param onTabSelected Callback invoked when the user selects a bottom navigation tab.
 * @param onGoSomewhere Callback invoked when the user wants to be guided somewhere.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientHomeScreen(
    homeViewModel: PatientHomeViewModel = viewModel(),
    onBoardOfPeopleClick: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
    onGoSomewhere: () -> Unit = {},
) {
  val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()

  uiState.errorMsgRes?.let { errorMsgRes ->
    PopupDialogForErrors(
        errorMsgRes = errorMsgRes,
        onDismiss = homeViewModel::clearErrorMsg,
        isPatient = true,
    )
  }

  Scaffold(
      topBar = {
        CenterAlignedTopAppBar(
            title = { DisplayPatientTitle(title = stringResource(R.string.patientHomeTitle)) }
        )
      },
      bottomBar = {
        BottomNavigationMenu(
            selectedTab = PatientTab.Home,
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
                    .padding(PATIENT_PADDING_SMALL),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          if (!uiState.isProfileLoaded) {
            CircularProgressIndicator(modifier = Modifier.testTag(PatientHomeTestTags.LOADING))
          } else {
            val firstName = uiState.patientProfile.person.firstName
            Text(
                modifier = Modifier.fillMaxWidth().testTag(PatientHomeTestTags.GREETINGS),
                text =
                    // Only once the profile load finished: blank name keeps the no-name greeting
                    if (firstName.isBlank()) stringResource(R.string.patientHomeGreetingNoName)
                    else stringResource(R.string.patientHomeGreeting, firstName),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineMedium,
            )
          }
          DisplayPatientButton(
              modifier = Modifier.padding(top = PATIENT_PADDING_BIG),
              buttonWidth = PATIENT_BUTTON_WIDTH_BIG,
              text = stringResource(R.string.patientHomeBoardOfPeopleButton),
              icon = Icons.Outlined.PersonSearch,
              description = stringResource(R.string.patientHomeBoardOfPeopleButtonIcon),
              onClick = onBoardOfPeopleClick,
              testTag = PatientHomeTestTags.BOARD_OF_PEOPLE_BUTTON,
          )
          DisplayPatientButton(
              modifier = Modifier.padding(top = PATIENT_PADDING_MEDIUM),
              buttonWidth = PATIENT_BUTTON_WIDTH_BIG,
              text = stringResource(R.string.guidanceGoSomewhere),
              icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
              description = stringResource(R.string.guidanceGoSomewhere),
              onClick = onGoSomewhere,
              testTag = PatientHomeTestTags.GO_SOMEWHERE,
          )
          DisplayPatientTitle(
              modifier = Modifier.padding(top = PATIENT_PADDING_MEDIUM),
              title = stringResource(R.string.calendarTitle),
              titleStyle = MaterialTheme.typography.headlineMedium,
              testTag = PatientHomeTestTags.CALENDAR_TITLE,
          )
          Calendar(
              isPatient = true,
          )
          DisplayInformation(
              modifier =
                  Modifier.fillMaxWidth()
                      .padding(top = PATIENT_PADDING_MINI)
                      .testTag(PatientHomeTestTags.CALENDAR_HINT),
              sentences =
                  listOf(
                      stringResource(R.string.calendarHintCircle),
                      stringResource(R.string.calendarHintClickPatient),
                  ),
              style = calendarBodyTextStyle(isPatient = true),
              size = calendarIconSize(isPatient = true),
          )
        }
      },
  )
}

private val previewPatientHomeViewModel = PatientHomeViewModel(PreviewPatientHomeProfileRepository)

/** Preview of [PatientHomeScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun PatientHomeScreenPreview() {
  AmberAppTheme(dynamicColor = false) {
    PatientHomeScreen(homeViewModel = previewPatientHomeViewModel)
  }
}
