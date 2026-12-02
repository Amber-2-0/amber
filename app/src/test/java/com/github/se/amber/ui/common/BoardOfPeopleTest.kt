// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// The screens are tall so that the whole grid is composed: a LazyVerticalGrid only composes the
// items that fit on the screen, and the others would not exist for the test.
private const val PHONE_SCREEN = "w360dp-h1200dp"
private const val NARROW_SCREEN = "w320dp-h1200dp"
private const val WIDE_SCREEN = "w900dp-h1200dp"
private const val FRENCH_PHONE_SCREEN = "fr-w360dp-h1200dp"

@RunWith(RobolectricTestRunner::class)
class BoardOfPeopleScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  // ---------------------------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------------------------

  /** Owner whose default `viewModel()` returns [viewModel], so screens can use their defaults. */
  private class FakeViewModelStoreOwner(private val viewModel: BoardOfPeopleViewModel) :
      ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    override val viewModelStore = ViewModelStore()
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory = viewModelFactory {
      initializer { viewModel }
    }
    override val defaultViewModelCreationExtras: CreationExtras = CreationExtras.Empty
  }

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun englishString(id: Int): String {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val englishConfig =
        Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
    return context.createConfigurationContext(englishConfig).getString(id)
  }

  private fun mockedViewModel(
      stateFlow: MutableStateFlow<BoardOfPeopleUIState>
  ): BoardOfPeopleViewModel {
    val mocked = mockk<BoardOfPeopleViewModel>(relaxed = true)
    every { mocked.uiState } returns stateFlow
    return mocked
  }

  /** Shows the screen with a mocked ViewModel that stays in [state]. Returns the mock. */
  private fun setScreen(
      state: BoardOfPeopleUIState,
      onPersonClick: (String) -> Unit = {},
  ): BoardOfPeopleViewModel {
    val mocked = mockedViewModel(MutableStateFlow(state))
    composeTestRule.setContent {
      BoardOfPeopleScreen(viewModel = mocked, onPersonClick = onPersonClick)
    }
    return mocked
  }

  private fun makePerson(id: String, firstName: String, nickname: String? = null) =
      Person(id = id, firstName = firstName, nickname = nickname)

  private fun topOf(tag: String) = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

  /** A mocked view model that stays in the empty state. */
  private fun emptyStateViewModel() =
      mockedViewModel(MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty()))

  /** A role of the current user, and the title of the patient section expected for it. */
  private class RoleCase(
      val name: String,
      val isPatient: Boolean,
      @StringRes val expectedPatientSectionTitle: Int,
  )

  private fun roleCases() =
      listOf(
          RoleCase("patient", true, R.string.boardOfPeoplePatientSectionForPatient),
          RoleCase("caregiver", false, R.string.boardOfPeoplePatientSection),
      )

  /** A content with one person per section, seen by a patient or by a caregiver. */
  private fun contentFor(isPatient: Boolean, careCircleName: String = "Family circle") =
      BoardOfPeopleUIState.Content(
          careCircleName = careCircleName,
          patient = makePerson("p", "Arthur"),
          caregivers = listOf(makePerson("c1", "Alice")),
          others = listOf(makePerson("o1", "Claire")),
          isPatient = isPatient,
      )

  // ---------------------------------------------------------------------------------------------
  // Tests
  // ---------------------------------------------------------------------------------------------

  // ---------- States ----------

  @Test
  fun screen_showsEmptyMessageThenTheCareCircleName_whenTheStateChanges() {
    val circleName = "Family circle"
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty())
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleEmpty))
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertDoesNotExist()

    stateFlow.value = BoardOfPeopleUIState.Content(careCircleName = circleName)
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
        .assertIsDisplayed()
        .assertTextEquals(circleName)
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertDoesNotExist()

    // And back to the empty state
    stateFlow.value = BoardOfPeopleUIState.Empty()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertDoesNotExist()
  }

  @Test
  fun screen_showsTheCareCircleName_whenTheStateIsContentFromTheStart() {
    val circleName = "Arthur's family"
    setScreen(BoardOfPeopleUIState.Content(careCircleName = circleName))

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
        .assertIsDisplayed()
        .assertTextEquals(circleName)
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
  }

  @Test
  fun screen_showsOnlyTheLoadingIndicator_whenTheStateIsLoading() {
    setScreen(BoardOfPeopleUIState.Loading)

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertDoesNotExist()
  }

  @Test
  fun screen_showsTheErrorAndTheRetryButton_whenTheStateIsBlockingError() {
    setScreen(BoardOfPeopleUIState.BlockingError(R.string.mediaCardErrorLoadCircle))

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.ERROR)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.mediaCardErrorLoadCircle))
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.RETRY).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.boardOfPeopleRetry)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertDoesNotExist()
  }

  @Test
  fun screen_showsTheTitle_inEveryState() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    val states =
        listOf(
            BoardOfPeopleUIState.Loading,
            BoardOfPeopleUIState.BlockingError(R.string.mediaCardErrorLoadCircle),
            BoardOfPeopleUIState.Empty(),
            BoardOfPeopleUIState.Empty(isPatient = false),
            BoardOfPeopleUIState.Content(careCircleName = "Family circle"),
            BoardOfPeopleUIState.Content(careCircleName = "Family circle", isPatient = false),
        )
    for (state in states) {
      stateFlow.value = state
      composeTestRule.waitForIdle()

      composeTestRule
          .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
          .assertIsDisplayed()
          .assertTextEquals(string(R.string.boardOfPeopleTitle))
    }
  }

  @Test
  fun screen_showsTheBottomBar_onlyInContentAndEmptyStates() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    val statesAndVisibility: List<Pair<BoardOfPeopleUIState, Boolean>> =
        listOf(
            BoardOfPeopleUIState.Loading to false,
            BoardOfPeopleUIState.BlockingError(R.string.mediaCardErrorLoadCircle) to false,
            BoardOfPeopleUIState.Empty() to true,
            BoardOfPeopleUIState.Empty(isPatient = false) to true,
            contentFor(isPatient = true) to true,
            contentFor(isPatient = false) to true,
        )
    for ((state, isShown) in statesAndVisibility) {
      stateFlow.value = state
      composeTestRule.waitForIdle()

      val bottomBar =
          composeTestRule.onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
      if (isShown) bottomBar.assertIsDisplayed() else bottomBar.assertDoesNotExist()
    }
  }

  @Test
  fun screen_goesFromLoadingToContent_whenTheCareCircleIsLoaded() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.LOADING).assertIsDisplayed()

    stateFlow.value = BoardOfPeopleUIState.Content(careCircleName = "Family circle")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertIsDisplayed()
  }

  // ---------- load() ----------

  @Test
  fun screen_loadsTheCareCircle_whenItIsShown() {
    val mocked = setScreen(BoardOfPeopleUIState.Loading)
    composeTestRule.waitForIdle()

    verify(exactly = 1) { mocked.load() }
  }

  @Test
  fun retryButton_loadsTheCareCircleAgain() {
    val mocked = setScreen(BoardOfPeopleUIState.BlockingError(R.string.mediaCardErrorLoadCircle))
    composeTestRule.waitForIdle()
    verify(exactly = 1) { mocked.load() }

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.RETRY).performClick()

    verify(exactly = 2) { mocked.load() }
  }

  // ---------- Content ----------

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun screen_showsEverySectionWithItsPeople_whenTheStateIsContent() {
    setScreen(
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = makePerson("p", "Arthur", nickname = "Papi"),
            caregivers = listOf(makePerson("c1", "Alice"), makePerson("c2", "Bob")),
            others = listOf(makePerson("o1", "Claire")),
            isPatient = false,
        )
    )

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.PATIENT_TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeoplePatientSection))
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CAREGIVERS_TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleCaregiversSection))
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.OTHERS_TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleOthersSection))
    for (id in listOf("p", "c1", "c2", "o1")) {
      composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.person(id)).assertIsDisplayed()
    }
    // The nickname is shown instead of the first name
    composeTestRule.onNodeWithText("Papi").assertIsDisplayed()
    composeTestRule.onNodeWithText("Arthur").assertDoesNotExist()
    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    composeTestRule.onNodeWithText("Bob").assertIsDisplayed()
    composeTestRule.onNodeWithText("Claire").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun screen_showsTheTitlesOfTheRole_forPatientAndCaregiver() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
    val mocked = mockedViewModel(stateFlow)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mocked) }

    for (case in roleCases()) {
      stateFlow.value = contentFor(isPatient = case.isPatient)
      composeTestRule.waitForIdle()

      composeTestRule
          .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
          .assertIsDisplayed()
          .assertTextEquals(string(R.string.boardOfPeopleTitle))
      composeTestRule
          .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
          .assertIsDisplayed()
          .assertTextEquals("Family circle")
      composeTestRule
          .onNodeWithTag(BoardOfPeopleTestTags.PATIENT_TITLE)
          .assertIsDisplayed()
          .assertTextEquals(string(case.expectedPatientSectionTitle))
      // The other sections have the same title for both roles
      composeTestRule
          .onNodeWithTag(BoardOfPeopleTestTags.CAREGIVERS_TITLE)
          .assertTextEquals(string(R.string.boardOfPeopleCaregiversSection))
      composeTestRule
          .onNodeWithTag(BoardOfPeopleTestTags.OTHERS_TITLE)
          .assertTextEquals(string(R.string.boardOfPeopleOthersSection))
    }
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun screen_showsTheSectionsInOrder_patientThenCaregiversThenOthers() {
    setScreen(
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = makePerson("p", "Arthur"),
            caregivers = listOf(makePerson("c1", "Alice")),
            others = listOf(makePerson("o1", "Claire")),
        )
    )

    val circleName = topOf(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
    val patientTitle = topOf(BoardOfPeopleTestTags.PATIENT_TITLE)
    val caregiversTitle = topOf(BoardOfPeopleTestTags.CAREGIVERS_TITLE)
    val othersTitle = topOf(BoardOfPeopleTestTags.OTHERS_TITLE)

    assertTrue(circleName < patientTitle)
    assertTrue(patientTitle < caregiversTitle)
    assertTrue(caregiversTitle < othersTitle)
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun screen_showsADividerAboveTheCaregiversAndOthersSections_butNotAboveThePatient() {
    setScreen(contentFor(isPatient = true))

    // One divider for the caregivers section, one for the others section (none for the patient)
    val dividers = composeTestRule.onAllNodesWithTag(BoardOfPeopleTestTags.DIVIDER)
    dividers.assertCountEquals(2)

    val patientTitle = topOf(BoardOfPeopleTestTags.PATIENT_TITLE)
    val firstDivider = dividers[0].getUnclippedBoundsInRoot().top
    val caregiversTitle = topOf(BoardOfPeopleTestTags.CAREGIVERS_TITLE)
    val secondDivider = dividers[1].getUnclippedBoundsInRoot().top
    val othersTitle = topOf(BoardOfPeopleTestTags.OTHERS_TITLE)

    // Each divider is drawn above the title of its section
    assertTrue(patientTitle < firstDivider)
    assertTrue(firstDivider < caregiversTitle)
    assertTrue(caregiversTitle < secondDivider)
    assertTrue(secondDivider < othersTitle)
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun screen_hidesTheSectionsWithoutPeople() {
    // The patient has not joined yet and nobody is without an account
    setScreen(
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = null,
            caregivers = listOf(makePerson("c1", "Alice")),
            others = emptyList(),
        )
    )

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CAREGIVERS_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.PATIENT_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.OTHERS_TITLE).assertDoesNotExist()
    composeTestRule.onAllNodesWithTag(BoardOfPeopleTestTags.DIVIDER).assertCountEquals(1)
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun screen_showsNoSection_whenTheCareCircleHasNoPerson() {
    setScreen(BoardOfPeopleUIState.Content(careCircleName = "Family circle"))

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.PATIENT_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CAREGIVERS_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.OTHERS_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.DIVIDER).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun clickingAPerson_callsOnPersonClickWithItsId() {
    val clicked = mutableListOf<String>()
    setScreen(
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = makePerson("p", "Arthur"),
            caregivers = listOf(makePerson("c1", "Alice"), makePerson("c2", "Bob")),
            others = listOf(makePerson("o1", "Claire")),
        ),
        onPersonClick = { clicked.add(it) },
    )

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.person("c2")).performClick()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.person("p")).performClick()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.person("o1")).performClick()

    assertEquals(listOf("c2", "p", "o1"), clicked)
  }

  // ---------- Grid columns ----------

  @Test
  @Config(qualifiers = NARROW_SCREEN)
  fun grid_putsFewPeopleOnARow_onANarrowScreen() {
    setScreen(threeCaregivers())

    // Two columns fit: the third person goes to the next row
    val first = topOf(BoardOfPeopleTestTags.person("c1"))
    val second = topOf(BoardOfPeopleTestTags.person("c2"))
    val third = topOf(BoardOfPeopleTestTags.person("c3"))
    assertEquals(first, second)
    assertTrue(third > first)
  }

  @Test
  @Config(qualifiers = WIDE_SCREEN)
  fun grid_putsMorePeopleOnARow_onAWideScreen() {
    setScreen(threeCaregivers())

    // All three fit on the same row
    val first = topOf(BoardOfPeopleTestTags.person("c1"))
    val second = topOf(BoardOfPeopleTestTags.person("c2"))
    val third = topOf(BoardOfPeopleTestTags.person("c3"))
    assertEquals(first, second)
    assertEquals(first, third)
  }

  private fun threeCaregivers() =
      BoardOfPeopleUIState.Content(
          careCircleName = "Family circle",
          caregivers =
              listOf(
                  makePerson("c1", "Alice"),
                  makePerson("c2", "Bob"),
                  makePerson("c3", "Claire"),
              ),
      )

  // ---------- Navigation and parameters ----------

  @Test
  fun screen_callsGoBack_inBothStates() {
    var goBackClicks = 0
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty())
    composeTestRule.setContent {
      BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow), onBack = { goBackClicks++ })
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, goBackClicks)

    stateFlow.value = BoardOfPeopleUIState.Content(careCircleName = "Family circle")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(2, goBackClicks)
  }

  @Test
  @Config(qualifiers = PHONE_SCREEN)
  fun bottomBar_showsTheTabsOfTheRole_andCallsOnTabSelected() {
    val selected = mutableListOf<Tab>()
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
    val mocked = mockedViewModel(stateFlow)
    composeTestRule.setContent {
      BoardOfPeopleScreen(viewModel = mocked, onTabSelected = { selected.add(it) })
    }

    // Patient: the bar has a Map tab. Caregiver: it has an Upload tab and no Map tab.
    stateFlow.value = contentFor(isPatient = true)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.SeeMedias))
        .performClick()

    stateFlow.value = contentFor(isPatient = false)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertIsDisplayed()
        .performClick()

    // The empty state also shows the bar of the role of the user
    stateFlow.value = BoardOfPeopleUIState.Empty(isPatient = false)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertDoesNotExist()

    assertEquals(listOf<Tab>(PatientTab.SeeMedias, CaregiverTab.Upload), selected)
  }

  @Test
  fun screen_withDefaultParameters_doesNotCrashOnBack() {
    // Default goBack is a no-op. The default viewModel() is provided by this owner, with a fake.
    val owner = FakeViewModelStoreOwner(emptyStateViewModel())

    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { BoardOfPeopleScreen() }
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun screen_recomposesWithSameThenNewParameters() {
    var goBackClicks = 0
    var recompositionTrigger by mutableIntStateOf(0)
    val firstGoBack: () -> Unit = {}
    val secondGoBack: () -> Unit = { goBackClicks++ }
    // Created once, outside the composition, so the screen sees the same instance each time
    val screenViewModel = emptyStateViewModel()

    composeTestRule.setContent {
      // Reading the trigger recomposes this lambda each time it changes
      val goBack = if (recompositionTrigger < 2) firstGoBack else secondGoBack
      BoardOfPeopleScreen(viewModel = screenViewModel, onBack = goBack)
    }

    // Same parameters: Compose skips the screen
    composeTestRule.runOnIdle { recompositionTrigger = 1 }
    // New goBack: the screen runs again with the new callback
    composeTestRule.runOnIdle { recompositionTrigger = 2 }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, goBackClicks)
  }

  @Test
  fun previewRendersWithoutCrashing() {
    // The preview uses the default viewModel(): give it a mocked one.
    val owner = FakeViewModelStoreOwner(emptyStateViewModel())

    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        BoardOfPeopleScreenPreview()
      }
    }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
  }

  // ---------- French ----------

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench_whenEmpty() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty())
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleEmpty))
    assertNotEquals(
        englishString(R.string.boardOfPeopleTitle),
        string(R.string.boardOfPeopleTitle),
    )
    assertNotEquals(
        englishString(R.string.boardOfPeopleEmpty),
        string(R.string.boardOfPeopleEmpty),
    )
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench_whenContent_andTheCircleNameIsNotTranslated() {
    val circleName = "Famille d'Arthur"
    setScreen(BoardOfPeopleUIState.Content(careCircleName = circleName))

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
    // The care circle name is user data: shown exactly as typed
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
        .assertIsDisplayed()
        .assertTextEquals(circleName)
  }

  @Test
  @Config(qualifiers = FRENCH_PHONE_SCREEN)
  fun sectionTitlesAreShownInFrench_withANonBreakingSpaceBeforeTheColon() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Loading)
    val mocked = mockedViewModel(stateFlow)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mocked) }

    for (case in roleCases()) {
      stateFlow.value = contentFor(isPatient = case.isPatient, careCircleName = "Famille d'Arthur")
      composeTestRule.waitForIdle()

      val titles =
          mapOf(
              BoardOfPeopleTestTags.PATIENT_TITLE to case.expectedPatientSectionTitle,
              BoardOfPeopleTestTags.CAREGIVERS_TITLE to R.string.boardOfPeopleCaregiversSection,
              BoardOfPeopleTestTags.OTHERS_TITLE to R.string.boardOfPeopleOthersSection,
          )
      for ((tag, res) in titles) {
        composeTestRule.onNodeWithTag(tag).assertIsDisplayed().assertTextEquals(string(res))
        assertTrue(string(res).endsWith("\u00A0:"))
        assertNotEquals(englishString(res), string(res))
      }
    }
  }

  @Test
  @Config(qualifiers = "fr")
  fun retryButtonIsShownInFrench_whenTheStateIsBlockingError() {
    setScreen(BoardOfPeopleUIState.BlockingError(R.string.mediaCardErrorLoadCircle))

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.RETRY).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.boardOfPeopleRetry)).assertIsDisplayed()
    assertNotEquals(
        englishString(R.string.boardOfPeopleRetry),
        string(R.string.boardOfPeopleRetry),
    )
  }
}
