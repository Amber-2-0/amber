// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createCareCircle

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.RecordingActiveCircle
import com.github.se.amber.data.media.picture.FakeCurrentUser
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.onboarding.OnboardingError
import com.github.se.amber.data.onboarding.OnboardingRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.utils.FrenchTranslationAssertions
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests the care circle form with a local repository and no emulator. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateCareCircleScreenTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val translations = FrenchTranslationAssertions(context)

  /** Text of [id] in the current test language. */
  private fun string(id: Int): String = context.getString(id)

  private lateinit var repository: FakeOnboardingRepository
  private lateinit var viewModel: CreateCareCircleViewModel
  private var backCount = 0

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    repository = FakeOnboardingRepository()
    val circles = mockk<CareCircleRepository>()
    coEvery { circles.getCircle(any()) } returns
        Result.success(CareCircle(id = "circle-1", storageBucket = "bucket"))
    viewModel =
        CreateCareCircleViewModel(
            repository,
            FakePersonPhotoRepository(),
            circles,
            activeCircleRepository = RecordingActiveCircle(),
            authRepository = FakeCurrentUser("user-1"),
        )
    backCount = 0
    showScreen()
  }

  private fun showScreen(onBack: () -> Unit = { backCount++ }) {
    composeTestRule.setContent {
      AmberAppTheme(darkTheme = false, dynamicColor = false) {
        CreateCareCircleScreen(viewModel = viewModel, onBack = onBack)
      }
    }
  }

  @After
  fun tearDown() {
    repository.gate?.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun showsEnteredName() {
    viewModel.onNameChange("Family")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).assertTextContains("Family")
  }

  @Test
  fun typingNameUpdatesTheField() {
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).performTextInput("Family")
    assertEquals("Family", viewModel.uiState.value.name)
  }

  @Test
  fun createButtonSubmitsTheName() {
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    assertEquals(listOf("Family"), repository.submittedNames)
  }

  @Test
  fun showsValidationErrorAsSupportingText() {
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(CreateCareCircleTestTags.NAME_ERROR, useUnmergedTree = true)
        .assertTextEquals(string(R.string.createCareCircleNameRequired))
  }

  @Test
  fun loadingDisablesCreateButton() {
    repository.gate = CompletableDeferred()
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  fun loadingDisablesNameField() {
    repository.gate = CompletableDeferred()
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).assertIsNotEnabled()
  }

  @Test
  fun loadingShowsCreationLabel() {
    repository.gate = CompletableDeferred()
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.onNodeWithText(string(R.string.createCareCircleCreating)).assertExists()
  }

  @Test
  fun cancelWhileTheFormIsIdle_callsOnBackOnceAndDoesNotCreate() {
    composeTestRule.onNodeWithText(string(R.string.navigationCancel)).assertExists()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCount)
    assertEquals(emptyList<String>(), repository.submittedNames)
  }

  @Test
  fun cancelWhileCreationIsInProgress_doesNotCallOnBack() {
    repository.gate = CompletableDeferred()
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(0, backCount)
    assertEquals(listOf("Family"), repository.submittedNames)
  }

  @Test
  fun systemBackWhileCreationIsInProgress_staysOnTheScreen() {
    repository.gate = CompletableDeferred()
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()

    Espresso.pressBack()

    assertEquals(0, backCount)
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).assertExists()
    composeTestRule.onNodeWithText(string(R.string.createCareCircleCreating)).assertExists()
  }

  @Test
  fun cancelAfterTheCircleIsCreated_doesNotCallOnBack() {
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(0, backCount)
    assertEquals(listOf("Family"), repository.submittedNames)
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  fun createdStateKeepsCreateButtonDisabled() {
    viewModel.onNameChange("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  @Config(qualifiers = "fr")
  fun validationErrorIsShownInFrench() {
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(CreateCareCircleTestTags.NAME_ERROR, useUnmergedTree = true)
        .assertTextEquals(string(R.string.createCareCircleNameRequired))
    translations.assertTranslated(R.string.createCareCircleNameRequired)
  }

  @Test
  @Config(qualifiers = "fr")
  fun creationLabelIsShownInFrench() {
    repository.gate = CompletableDeferred()
    viewModel.onNameChange("Famille")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.onNodeWithText(string(R.string.createCareCircleCreating)).assertExists()
    translations.assertTranslated(R.string.createCareCircleCreating)
  }

  @Test
  @Config(qualifiers = "fr")
  fun repositoryFailure_showsTheOfflinePopupLeavesCreateEnabledAndClosingItRemovesIt() {
    repository.failure = OnboardingError.Network
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).performTextInput("Family")
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.errorOffline))
    translations.assertTranslated(R.string.errorOffline)
    // The popup uses the style of the caregiver
    composeTestRule
        .onNode(hasParent(hasTestTag(PopupDialogForErrorsTestTags.DISMISS)), useUnmergedTree = true)
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).assertIsEnabled()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  private class FakeOnboardingRepository : OnboardingRepository {
    val submittedNames = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null
    var failure: Throwable? = null

    override suspend fun createInitialCareCircle(name: String): Result<CareCircle> {
      submittedNames.add(name)
      gate?.await()
      failure?.let {
        return Result.failure(it)
      }
      return Result.success(CareCircle(id = "circle-1", name = name))
    }
  }
}
