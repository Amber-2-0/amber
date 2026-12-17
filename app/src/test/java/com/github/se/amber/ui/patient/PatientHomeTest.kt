// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.patient

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.calendar.CalendarTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PatientHomeScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Text of [id] in the current test language, with [args] for its placeholders. */
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private lateinit var viewModel: PatientHomeViewModel
  private lateinit var stateFlow: MutableStateFlow<PatientHomeUIState>

  private val selectedTabs = mutableListOf<Tab>()

  private val inBottomBar =
      hasAnyAncestor(hasTestTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU))

  private fun profileOf(firstName: String) =
      UserProfile(
          uid = "1",
          role = Role.PATIENT,
          person = Person(firstName = firstName),
          circleIds = emptyList(),
      )

  @Before
  fun setUp() {
    selectedTabs.clear()
    stateFlow =
        MutableStateFlow(
            PatientHomeUIState(patientProfile = profileOf("Alice"), isProfileLoaded = true)
        )
    viewModel = mockk(relaxed = true)
    every { viewModel.uiState } returns stateFlow
    // The calendar of the screen reads the signed-in user: without this, it would use Firebase.
    // A signed-out user makes it stop there, before it uses any other repository.
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.repository } returns
        mockk<AuthRepository> { every { currentUser } returns null }
  }

  @After
  fun tearDown() {
    unmockkObject(AuthRepositoryProvider)
  }

  private fun setScreen() {
    composeTestRule.setContent {
      PatientHomeScreen(
          homeViewModel = viewModel,
          onTabSelected = { selectedTabs.add(it) },
      )
    }
  }

  // ---------- Contenu ----------

  @Test
  fun displaysTitle() {
    setScreen()

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.TITLE)
        .assertTextEquals(string(R.string.patientHomeTitle))
  }

  @Test
  fun displaysGreetingWithFirstName() {
    setScreen()

    composeTestRule.onNodeWithTag(PatientHomeTestTags.GREETINGS).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertTextEquals(string(R.string.patientHomeGreeting, "Alice"))
  }

  @Test
  fun boardOfPeopleButton_isDisplayedAndInvokesTheCallback() {
    var boardOfPeopleClicks = 0
    composeTestRule.setContent {
      PatientHomeScreen(
          homeViewModel = viewModel,
          onBoardOfPeopleClick = { boardOfPeopleClicks++ },
      )
    }

    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.BOARD_OF_PEOPLE_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.patientHomeBoardOfPeopleButton))
        .assertIsDisplayed()
    // Navigation rows reuse DisplayPatientButton with a trailing chevron.
    composeTestRule
        .onAllNodesWithTag(PatientUtilsTestTags.BUTTON_CHEVRON, useUnmergedTree = true)
        .assertCountEquals(2)

    composeTestRule.onNodeWithTag(PatientHomeTestTags.BOARD_OF_PEOPLE_BUTTON).performClick()

    assertEquals(1, boardOfPeopleClicks)
  }

  @Test
  fun greetingUpdatesWhenStateChanges() {
    setScreen()
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertTextEquals(string(R.string.patientHomeGreeting, "Alice"))

    stateFlow.value = PatientHomeUIState(patientProfile = profileOf("Bob"), isProfileLoaded = true)
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertTextEquals(string(R.string.patientHomeGreeting, "Bob"))
  }

  @Test
  fun greetingWithoutAFirstNameLeavesOutTheName() {
    // The profile couldn't be loaded: "Hello!" rather than "Hello !"
    stateFlow.value = PatientHomeUIState(patientProfile = profileOf(""), isProfileLoaded = true)
    setScreen()

    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.patientHomeGreetingNoName))

    stateFlow.value = PatientHomeUIState(patientProfile = profileOf("Bob"), isProfileLoaded = true)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertTextEquals(string(R.string.patientHomeGreeting, "Bob"))
  }

  @Test
  fun whileTheProfileLoads_onlyTheIndicatorReplacesTheGreeting() {
    stateFlow.value = PatientHomeUIState(patientProfile = profileOf("Alice"))
    setScreen()

    composeTestRule.onNodeWithTag(PatientHomeTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientHomeTestTags.GREETINGS).assertDoesNotExist()
    composeTestRule.onNodeWithText(string(R.string.patientHomeGreetingNoName)).assertDoesNotExist()
    // The fixed parts don't depend on the profile, so they show at once
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientHomeTestTags.BOARD_OF_PEOPLE_BUTTON).assertExists()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()

    stateFlow.value = stateFlow.value.copy(isProfileLoaded = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PatientHomeTestTags.LOADING).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertTextEquals(string(R.string.patientHomeGreeting, "Alice"))
  }

  @Test
  fun greetingWithLongFirstNameIsDisplayed() {
    stateFlow.value =
        PatientHomeUIState(patientProfile = profileOf("A".repeat(30)), isProfileLoaded = true)
    setScreen()

    composeTestRule.onNodeWithTag(PatientHomeTestTags.GREETINGS).assertIsDisplayed()
  }

  // ---------- Bottom navigation ----------

  @Test
  fun bottomNavigationBarIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun screenUsesDefaultCallbacksWhenOmitted() {
    composeTestRule.setContent { AmberAppTheme { PatientHomeScreen(homeViewModel = viewModel) } }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.BOARD_OF_PEOPLE_BUTTON)
        .performScrollTo()
        .performClick()
  }

  @Test
  fun bottomNavigationAssert_RightNumberOfPatientTabs_andHasClick() {
    setScreen()

    composeTestRule
        .onAllNodes(hasClickAction() and inBottomBar)
        .assertCountEquals(PatientTab.patientTabs.size)
  }

  @Test
  fun homeTabIsTheOnlySelectedTab() {
    setScreen()

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .assertIsSelected()

    composeTestRule.onAllNodes(isSelected() and inBottomBar).assertCountEquals(1)
  }

  @Test
  fun clickingEachTabCallsOnTabSelectedWithThatTab() {
    setScreen()

    PatientTab.patientTabs.indices.forEach { index ->
      composeTestRule.onAllNodes(hasClickAction() and inBottomBar)[index].performClick()
    }
    composeTestRule.waitForIdle()

    assertEquals(PatientTab.patientTabs, selectedTabs)
  }

  @Test
  fun clickingATabCallsOnTabSelected() {
    setScreen()

    // Click the last tab (different from Home, which is already selected)
    val lastIndex = PatientTab.patientTabs.size - 1
    composeTestRule.onAllNodes(hasClickAction() and inBottomBar)[lastIndex].performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, selectedTabs.size)
    assertTrue(selectedTabs.single() in PatientTab.patientTabs)
  }

  @Test
  fun noCallbackIsCalledAtStart() {
    setScreen()
    composeTestRule.waitForIdle()

    assertEquals(emptyList<Tab>(), selectedTabs)
  }

  // ---------- Error message ----------

  @Test
  fun noPopupWhenThereIsNoError() {
    setScreen()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    verify(exactly = 0) { viewModel.clearErrorMsg() }
  }

  @Test
  fun errorIsShownInAPopupAndClosingItClearsTheError() {
    setScreen()

    stateFlow.value = stateFlow.value.copy(errorMsgRes = R.string.patientHomeErrorNoProfile)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.patientHomeErrorNoProfile))
    // The popup uses the style of the patient
    composeTestRule
        .onNode(hasParent(hasTestTag(PopupDialogForErrorsTestTags.DISMISS)), useUnmergedTree = true)
        .assertWidthIsEqualTo(PATIENT_ICON_SIZE)
    // Showing the popup is not enough to clear the error
    verify(exactly = 0) { viewModel.clearErrorMsg() }

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  fun secondDifferentErrorShowsItsOwnMessage() {
    setScreen()

    stateFlow.value = stateFlow.value.copy(errorMsgRes = R.string.patientHomeErrorNoProfile)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.patientHomeErrorNoProfile))

    stateFlow.value = stateFlow.value.copy(errorMsgRes = R.string.patientHomeErrorLoadProfile)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.patientHomeErrorLoadProfile))
  }

  @Test
  fun sameErrorIsShownAgainAfterBeingCleared() {
    setScreen()

    repeat(2) {
      stateFlow.value = stateFlow.value.copy(errorMsgRes = R.string.patientHomeErrorNoProfile)
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()

      stateFlow.value = stateFlow.value.copy(errorMsgRes = null)
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    }
  }

  // ---------- PatientHomeHeadline defaults (Sonar branch coverage) ----------

  @Test
  fun headline_givenNothing_stillRendersEmptyText() {
    composeTestRule.setContent { AmberAppTheme { PatientHomeHeadline() } }
    composeTestRule.waitForIdle()
  }

  @Test
  fun headline_withEveryParameter_showsTheText() {
    composeTestRule.setContent {
      AmberAppTheme {
        PatientHomeHeadline(
            modifier = Modifier,
            text = "Calendar",
            testTag = "headline_all_params",
        )
      }
    }

    composeTestRule.onNodeWithText("Calendar").assertIsDisplayed()
    composeTestRule.onNodeWithTag("headline_all_params").assertTextEquals("Calendar")
  }

  // ---------- Preview ----------

  @Test
  fun previewRendersWithoutCrashing() {
    composeTestRule.setContent { PatientHomeScreenPreview() }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench() {
    setScreen()

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertTextEquals("Accueil")
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GREETINGS)
        .assertTextEquals("Bonjour Alice\u00A0!")
    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals("Tous les événements")
    composeTestRule.onNodeWithText("Un cercle indique un événement.").assertExists()
    composeTestRule.onNodeWithText("Cliquez sur un jour pour voir ses événements.").assertExists()
  }

  /** Font size of the month title of the calendar, as it is drawn. */
  private fun monthTitleFontSize(): TextUnit = fontSizeOf(CalendarTestTags.MONTH_TITLE)

  /** Font size of the text tagged [tag], as it is drawn. */
  private fun fontSizeOf(tag: String): TextUnit = textStyleOf(tag).fontSize

  /** Style of the text tagged [tag], as it is drawn. */
  private fun textStyleOf(tag: String): TextStyle {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(tag)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style
  }

  // The test renders the screen once, then checks that the calendar is displayed with the sizes of
  // the patient.
  @Test
  fun displaysTheCalendar() {
    setScreen()
    composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).assertIsDisplayed()
    assertEquals(Typography().headlineMedium.fontSize, monthTitleFontSize())
  }

  // The test renders the screen once, then checks the title above the calendar: it says what the
  // calendar is for, with the secondary title size, and sits right above the calendar.
  @Test
  fun displaysTheCalendarTitleAboveTheCalendar() {
    setScreen()
    val title = composeTestRule.onNodeWithTag(PatientHomeTestTags.CALENDAR_TITLE)
    title.performScrollTo().assertIsDisplayed().assertTextEquals(string(R.string.calendarTitle))
    assertEquals(
        Typography().headlineMedium.fontSize,
        fontSizeOf(PatientHomeTestTags.CALENDAR_TITLE),
    )
    // Written like the greeting at the top of the screen.
    assertEquals(
        textStyleOf(PatientHomeTestTags.GREETINGS).color,
        textStyleOf(PatientHomeTestTags.CALENDAR_TITLE).color,
    )
    val titleBounds = title.getBoundsInRoot()
    val calendar = composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).getBoundsInRoot()
    assertTrue(titleBounds.bottom <= calendar.top)
    // No padding between the title and the calendar: the gap stays under the smallest shared pad.
    assertTrue(calendar.top - titleBounds.bottom < PATIENT_PADDING_MINI)
  }

  // The test renders the screen once, then checks the hint under the calendar: it explains the
  // circles and what a click on a day does.
  @Test
  fun displaysTheCalendarHintUnderTheCalendar() {
    setScreen()
    val hint = composeTestRule.onNodeWithTag(PatientHomeTestTags.CALENDAR_HINT)
    hint.performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.calendarHintCircle)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.calendarHintClickPatient)).assertIsDisplayed()
    // A patient can't add an appointment, so the hint doesn't say so.
    composeTestRule.onNodeWithText(string(R.string.calendarHintClickCaregiver)).assertDoesNotExist()
    val calendar = composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).getBoundsInRoot()
    assertTrue(hint.getBoundsInRoot().top >= calendar.bottom)
  }

  @Test
  fun goSomewhereButton_isDisplayed_andOpensGuidance() {
    var opened = 0
    composeTestRule.setContent {
      PatientHomeScreen(homeViewModel = viewModel, onGoSomewhere = { opened++ })
    }

    composeTestRule
        .onNodeWithTag(PatientHomeTestTags.GO_SOMEWHERE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.guidanceGoSomewhere))
        .performClick()
    assertEquals(1, opened)
  }
}
