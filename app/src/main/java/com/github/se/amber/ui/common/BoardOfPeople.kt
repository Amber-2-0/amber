// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.se.amber.R
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.media.DisplayRelatedPersonButton
import com.github.se.amber.ui.navigation.BottomNavigationMenu
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationAction
import com.github.se.amber.ui.navigation.TopNavigationMenu
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.patient.DisplayPatientTitle
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BOARD_OF_PEOPLE_MIN_CELL_WIDTH
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS

/** Test tags used by the Board of people screen. */
object BoardOfPeopleTestTags {
  const val TITLE = "board_of_people_title"
  const val CARE_CIRCLE_NAME = "board_of_people_care_circle_name"
  const val EMPTY = "board_of_people_empty"
  const val LOADING = "board_of_people_loading"
  const val ERROR = "board_of_people_error"
  const val RETRY = "board_of_people_retry"
  const val PATIENT_TITLE = "board_of_people_patient_title"
  const val CAREGIVERS_TITLE = "board_of_people_caregivers_title"
  const val OTHERS_TITLE = "board_of_people_others_title"

  const val DIVIDER = "board_of_people_divider"

  fun person(id: String) = "board_of_people_person_$id"
}

/**
 * Displays the board of all the people of the care circle.
 *
 * @param viewModel The view model that manages the screen state and actions.
 * @param onBack The callback invoked when the user cancels.
 * @param onTabSelected Callback invoked when the user selects a bottom navigation tab.
 * @param onPersonClick The callback invoked with the id of a person when its button is clicked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardOfPeopleScreen(
    viewModel: BoardOfPeopleViewModel = viewModel(),
    onBack: () -> Unit = {},
    onTabSelected: (Tab) -> Unit = {},
    onPersonClick: (String) -> Unit = {},
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  // The role is only known once the profile is loaded: until then, the patient layout is shown
  val isPatient =
      when (val state = uiState) {
        is BoardOfPeopleUIState.Content -> state.isPatient
        is BoardOfPeopleUIState.Empty -> state.isPatient
        else -> true
      }
  // The role is only known in these two states: the title and the bottom bar wait for it
  val isRoleKnown = uiState is BoardOfPeopleUIState.Content || uiState is BoardOfPeopleUIState.Empty

  LaunchedEffect(Unit) { viewModel.load() }

  Scaffold(
      topBar = {
        TopAppBar(
            title = {
              Column(modifier = Modifier.fillMaxWidth().padding(CAREGIVER_PADDING_SMALL)) {
                // This screen will need to have the TopNavigationAction.GO_BACK once it's
                // implemented
                TopNavigationMenu(Modifier, TopNavigationAction.CANCEL, onBack)
                if (isRoleKnown) {
                  if (isPatient) {
                    DisplayPatientTitle(
                        title = stringResource(R.string.boardOfPeopleTitle),
                        testTag = BoardOfPeopleTestTags.TITLE,
                    )
                  } else {
                    DisplayCaregiverTitle(
                        Modifier.testTag(BoardOfPeopleTestTags.TITLE),
                        stringResource(R.string.boardOfPeopleTitle),
                    )
                  }
                }
              }
            }
        )
      },
      bottomBar = {
        if (isRoleKnown) {
          if (isPatient) {
            BottomNavigationMenu(
                selectedTab = PatientTab.Home,
                onTabSelected = onTabSelected,
                tabs = PatientTab.patientTabs,
                modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
            )
          } else {
            BottomNavigationMenu(
                selectedTab = CaregiverTab.Setting,
                onTabSelected = onTabSelected,
                tabs = CaregiverTab.caregiverTabs,
                modifier = Modifier.testTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU),
            )
          }
        }
      },
      content = { paddingValues ->
        val state = uiState
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
                    .padding(CAREGIVER_PADDING_MEDIUM)
        ) {
          when (state) {
            is BoardOfPeopleUIState.Loading -> {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    modifier = Modifier.testTag(BoardOfPeopleTestTags.LOADING)
                )
              }
            }

            is BoardOfPeopleUIState.BlockingError -> {
              Column(
                  modifier = Modifier.fillMaxSize(),
                  verticalArrangement =
                      Arrangement.spacedBy(CAREGIVER_PADDING_SMALL, Alignment.CenterVertically),
                  horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                    text = stringResource(state.errorMsgRes),
                    modifier = Modifier.testTag(BoardOfPeopleTestTags.ERROR),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                DisplayPatientButton(
                    text = stringResource(R.string.boardOfPeopleRetry),
                    onClick = viewModel::load,
                    testTag = BoardOfPeopleTestTags.RETRY,
                )
              }
            }

            is BoardOfPeopleUIState.Empty -> {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.boardOfPeopleEmpty),
                    modifier = Modifier.testTag(BoardOfPeopleTestTags.EMPTY),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
              }
            }

            is BoardOfPeopleUIState.Content -> {
              LazyVerticalGrid(
                  columns = GridCells.Adaptive(minSize = BOARD_OF_PEOPLE_MIN_CELL_WIDTH),
                  modifier = Modifier.fillMaxSize(),
                  horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
                  verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
              ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                  val actualStyle =
                      if (isPatient) {
                        MaterialTheme.typography.headlineLarge
                      } else {
                        MaterialTheme.typography.headlineSmall
                      }
                  Text(
                      text = state.careCircleName,
                      modifier =
                          Modifier.fillMaxWidth().testTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME),
                      style = actualStyle,
                      color = MaterialTheme.colorScheme.onBackground,
                      textAlign = TextAlign.Center,
                      fontWeight = FontWeight.Bold,
                  )
                }
                val patientNaming: Int =
                    if (isPatient) {
                      R.string.boardOfPeoplePatientSectionForPatient
                    } else {
                      R.string.boardOfPeoplePatientSection
                    }
                peopleSection(
                    titleRes = patientNaming,
                    titleTag = BoardOfPeopleTestTags.PATIENT_TITLE,
                    people = listOfNotNull(state.patient),
                    withDivider = false,
                    onPersonClick = onPersonClick,
                    isPatient = isPatient,
                )
                peopleSection(
                    titleRes = R.string.boardOfPeopleCaregiversSection,
                    titleTag = BoardOfPeopleTestTags.CAREGIVERS_TITLE,
                    people = state.caregivers,
                    withDivider = true,
                    onPersonClick = onPersonClick,
                    isPatient = isPatient,
                )
                peopleSection(
                    titleRes = R.string.boardOfPeopleOthersSection,
                    titleTag = BoardOfPeopleTestTags.OTHERS_TITLE,
                    people = state.others,
                    withDivider = true,
                    onPersonClick = onPersonClick,
                    isPatient = isPatient,
                )
              }
            }
          }
        }
      },
  )
}

/**
 * Adds a section of the board to the grid: an optional divider, the title, then one button per
 * person. Nothing is added when [people] is empty.
 *
 * @param titleRes The string resource of the section title.
 * @param titleTag The test tag of the section title.
 * @param people The people of the section.
 * @param withDivider Whether a divider is drawn above the title.
 * @param onPersonClick The callback invoked with the id of a person when its button is clicked.
 * @param isPatient Whether the current user is a patient or a caregiver
 */
private fun LazyGridScope.peopleSection(
    @StringRes titleRes: Int,
    titleTag: String,
    people: List<Person>,
    withDivider: Boolean,
    onPersonClick: (String) -> Unit,
    isPatient: Boolean = true,
) {
  if (people.isEmpty()) return

  if (withDivider) {
    item(span = { GridItemSpan(maxLineSpan) }) {
      HorizontalDivider(
          modifier = Modifier.testTag(BoardOfPeopleTestTags.DIVIDER),
          thickness = DIVIDER_THICKNESS,
          color = MaterialTheme.colorScheme.tertiary,
      )
    }
  }
  item(span = { GridItemSpan(maxLineSpan) }) {
    val actualStyle =
        if (isPatient) {
          MaterialTheme.typography.headlineSmall
        } else {
          MaterialTheme.typography.titleLarge
        }
    Text(
        text = stringResource(titleRes),
        modifier = Modifier.testTag(titleTag),
        style = actualStyle,
        color = MaterialTheme.colorScheme.onBackground,
    )
  }
  items(people) { person ->
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
      DisplayRelatedPersonButton(
          person = person,
          onClick = onPersonClick,
          testTag = BoardOfPeopleTestTags.person(person.id),
      )
    }
  }
}

/** Preview of [BoardOfPeopleScreen] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun BoardOfPeopleScreenPreview() {
  AmberAppTheme(dynamicColor = false) { BoardOfPeopleScreen() }
}
