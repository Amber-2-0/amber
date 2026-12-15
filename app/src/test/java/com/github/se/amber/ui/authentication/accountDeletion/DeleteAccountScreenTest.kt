// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication.accountDeletion

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.credentials.CredentialManager
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import com.github.se.amber.ui.utils.UiText
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pixel inside a button, past its border and before its text, as in `AuthenticationUtilsTest`. */
private const val CONTAINER_X = 24

@RunWith(RobolectricTestRunner::class)
class DeleteAccountScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private fun string(id: Int, vararg args: Any) =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private val credentialManager = mockk<CredentialManager>()
  private lateinit var viewModel: DeleteAccountViewModel
  private lateinit var stateFlow: MutableStateFlow<DeleteAccountUIState>
  private lateinit var colors: ColorScheme
  private var backCount = 0

  @Before
  fun setUp() {
    stateFlow = MutableStateFlow(DeleteAccountUIState())
    viewModel = mockk(relaxed = true)
    every { viewModel.uiState } returns stateFlow
    backCount = 0
  }

  private fun setScreen(isPatient: Boolean = false) {
    composeTestRule.setContent {
      AmberAppTheme {
        colors = MaterialTheme.colorScheme
        DeleteAccountScreen(
            isPatient = isPatient,
            viewModel = viewModel,
            credentialManager = credentialManager,
            onBack = { backCount++ },
        )
      }
    }
  }

  @Test
  fun loadingShowsExplanationBeforeConfirmation() {
    setScreen()

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DeleteAccountTestTags.EXPLANATION)
        .assertTextEquals(string(R.string.deleteAccountCaregiverExplanation))
    composeTestRule.onNodeWithText(string(R.string.deleteAccountCheckingLabel)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertDoesNotExist()
    verify(exactly = 1) { viewModel.loadWarnings() }
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun warningLoadCompletionReplacesLoadingWithConfirmation() {
    setScreen()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertDoesNotExist()

    stateFlow.value =
        DeleteAccountUIState(
            isLoading = false,
            warningsLoaded = true,
            warnings =
                listOf(
                    UiText.Resource(
                        R.string.deleteAccountLastCaregiverWarning,
                        listOf("Arthur's family"),
                    )
                ),
        )
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithText(string(R.string.deleteAccountCheckingLabel)).assertDoesNotExist()
    composeTestRule
        .onNodeWithText(string(R.string.deleteAccountLastCaregiverWarning, "Arthur's family"))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.WARNINGS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun noWarningShowsNoWarningCard() {
    stateFlow.value = DeleteAccountUIState(warningsLoaded = true, isLoading = false)
    setScreen()

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.WARNINGS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun confirmationCallsViewModel() {
    stateFlow.value = DeleteAccountUIState(warningsLoaded = true, isLoading = false)
    setScreen()

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).performClick()

    verify(exactly = 1) { viewModel.deleteAccount(any(), credentialManager) }
  }

  @Test
  fun cancelCallsBackBeforeDeletion() {
    setScreen()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCount)
  }

  @Test
  fun startedDeletionReplacesActionsButKeepsTitle() {
    stateFlow.value = DeleteAccountUIState(warningsLoaded = true, isLoading = false)
    setScreen()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertIsDisplayed()

    stateFlow.value = stateFlow.value.copy(isDeleting = true)
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.deleteAccountProgress)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertDoesNotExist()
  }

  @Test
  fun systemBackIsConsumedWhileDeleting() {
    stateFlow.value =
        DeleteAccountUIState(warningsLoaded = true, isLoading = false, isDeleting = true)
    composeTestRule.activity.onBackPressedDispatcher.addCallback(
        composeTestRule.activity,
        object : OnBackPressedCallback(true) {
          override fun handleOnBackPressed() {
            backCount++
          }
        },
    )
    setScreen()

    composeTestRule.onNodeWithText(string(R.string.deleteAccountProgress)).assertIsDisplayed()
    composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }

    assertEquals(0, backCount)
  }

  @Test
  fun failedWarningLoadOffersRetry() {
    stateFlow.value = DeleteAccountUIState(isLoading = false)
    setScreen()

    composeTestRule.onNodeWithText(string(R.string.deleteAccountRetryLabel)).performClick()

    verify(exactly = 2) { viewModel.loadWarnings() }
  }

  @Test
  fun finishDeletingActionCallsViewModel() {
    stateFlow.value =
        DeleteAccountUIState(warningsLoaded = true, isLoading = false, localCleanupNeeded = true)
    setScreen()

    composeTestRule.onNodeWithText(string(R.string.deleteAccountCleanupLabel)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).performClick()

    verify(exactly = 1) { viewModel.deleteAccount(any(), credentialManager) }
  }

  @Test
  fun errorPopupIsDisplayedWhenErrorIsSet() {
    stateFlow.value = DeleteAccountUIState(errorMessageRes = R.string.errorOffline)
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.errorOffline))
  }

  @Test
  fun closingTheErrorPopupClearsTheError() {
    stateFlow.value = DeleteAccountUIState(errorMessageRes = R.string.errorOffline)
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearError() }
  }

  @Test
  fun patientSeesTitleAndAdaptedExplanation() {
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DeleteAccountTestTags.EXPLANATION)
        .assertTextEquals(string(R.string.deleteAccountPatientExplanation))
  }

  @Test
  fun patientConfirmationButtonCallsViewModel() {
    stateFlow.value = DeleteAccountUIState(warningsLoaded = true, isLoading = false)
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertIsDisplayed().performClick()

    verify(exactly = 1) { viewModel.deleteAccount(any(), credentialManager) }
  }

  @Test
  fun patientCanRetryFailedWarningLoad() {
    stateFlow.value = DeleteAccountUIState(isLoading = false)
    setScreen(isPatient = true)

    composeTestRule.onNodeWithText(string(R.string.deleteAccountRetryLabel)).performClick()

    verify(exactly = 2) { viewModel.loadWarnings() }
  }

  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE) // captureToImage needs real drawing
  fun patientRetryButtonUsesTheMainStyle() {
    stateFlow.value = DeleteAccountUIState(isLoading = false)
    setScreen(isPatient = true)

    // Retrying deletes nothing: the button has the main style, not the red delete one
    assertEquals(
        colors.tertiaryContainer,
        composeTestRule.onNodeWithText(string(R.string.deleteAccountRetryLabel)).containerColor(),
    )
  }

  /**
   * Color inside the button, past its border and before its text, like `AuthenticationUtilsTest`.
   */
  private fun SemanticsNodeInteraction.containerColor(): Color {
    val pixels = captureToImage().toPixelMap()
    return pixels[CONTAINER_X, pixels.height / 2]
  }

  @Test
  fun patientCancelCallsBackBeforeDeletion() {
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, backCount)
  }

  @Test
  fun patientErrorPopupIsDisplayedAndClosingItClearsTheError() {
    stateFlow.value = DeleteAccountUIState(errorMessageRes = R.string.errorOffline)
    setScreen(isPatient = true)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearError() }
  }

  @Test
  fun patientDeletionInProgressHidesButtonAndCancel() {
    stateFlow.value =
        DeleteAccountUIState(warningsLoaded = true, isLoading = false, isDeleting = true)
    setScreen(isPatient = true)

    // Title stays visible while Cancel is hidden (statusBarsPadding keeps it below the system bar).
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.deleteAccountProgress)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertDoesNotExist()
  }

  @Test
  fun previewRendersWithoutFirebase() {
    composeTestRule.setContent { DeleteAccountScreenPreview() }

    composeTestRule.onNodeWithTag(DeleteAccountTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DeleteAccountTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun warningsPreviewShowsTheWarningOnItsCard() {
    composeTestRule.setContent { DeleteAccountWarningsPreview() }

    composeTestRule
        .onNodeWithText(
            string(R.string.deleteAccountLastCaregiverWarning, string(R.string.title_activity_main))
        )
        .assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun previewUsesFrenchStrings() {
    composeTestRule.setContent { DeleteAccountScreenPreview() }

    composeTestRule
        .onNodeWithTag(DeleteAccountTestTags.TITLE)
        .assertTextEquals(string(R.string.deleteAccountTitle))
    composeTestRule
        .onNodeWithTag(DeleteAccountTestTags.BUTTON)
        .assertTextEquals(string(R.string.deleteAccountTitle))
  }
}
