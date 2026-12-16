// Written by Yuhan YANG, with assistance from Cursor
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.createIntivation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.invitation.InvitationCreationRepository
import com.github.se.amber.data.invitation.InvitationLookupRepository
import com.github.se.amber.data.invitation.InvitationStatus
import com.github.se.amber.data.invitation.InvitationSummary
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationDefaultsPreview
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationScreen
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationScreenPreview
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationTestTags
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationUIState
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationViewModel
import com.github.se.amber.ui.caregiver.parameters.createInvitation.labelRes
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * Tests what [CreateInvitationScreen] draws and which actions a click performs.
 *
 * The ViewModel is mocked, so these tests do not load a profile or call Firebase.
 */
@RunWith(RobolectricTestRunner::class)
class CreateInvitationScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Text of [id] in the current test language. */
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  @Test
  fun showsPlaceholderUsageAndListHeaderWithoutACircleSelector() {
    setScreen(viewModel(CreateInvitationUIState()))

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.HINT_BOX)
        .assertTextContains(string(R.string.createInvitationPlaceholder))
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.USAGE_TEXT)
        .assertTextEquals(*string(R.string.createInvitationUsage).lines().toTypedArray())
    composeTestRule.onNodeWithText(string(R.string.createInvitationListHeader)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.EMPTY_LIST)
        .assertTextEquals(string(R.string.createInvitationListEmpty))
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.COPY_GENERATED_CODE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CREATE_CARD).assertIsEnabled()
    composeTestRule.onNodeWithText(string(R.string.createInvitationHeroTitle)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.createInvitationButton)).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "+en-rUS")
  fun showsCodeInvitationAndErrorAndDisablesCreateWhileCreating() {
    val viewModel =
        viewModel(
            CreateInvitationUIState(
                generatedCode = "AB12CD34",
                invitations = listOf(invitation("AB12CD34")),
                errorMsgRes = R.string.createInvitationErrorNotAuthenticated,
                isCreating = true,
            ),
        )
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(CreateInvitationTestTags.HINT_BOX).assertTextEquals("AB12CD34")
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.COPY_GENERATED_CODE)
        .assertContentDescriptionEquals(string(R.string.createInvitationCopyCode, "AB12CD34"))
        .performClick()
    verify(exactly = 1) { viewModel.copyCode("AB12CD34") }
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.codeRow("AB12CD34"))
        .assertTextEquals(
            "AB12CD34",
            string(R.string.createInvitationCreatedAt, createdAtText(Locale.US)),
            string(R.string.createInvitationStatusActive),
        )
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.EMPTY_LIST).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.ERROR_MESSAGE)
        .assertTextEquals(string(R.string.createInvitationErrorNotAuthenticated))
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CREATE_CARD).assertIsNotEnabled()
  }

  @Test
  fun whileLoading_keepsTheCreateButtonAndPutsTheSpinnerWhereTheTitleAndListGo() {
    val state =
        MutableStateFlow(
            CreateInvitationUIState(isLoadingCircle = true, isLoadingInvitations = true)
        )
    setScreen(viewModel = mockk(relaxed = true) { every { uiState } returns state })

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.TITLE)
        .assertTextEquals(string(R.string.createInvitationTitle))
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
    // The create button stays; it was only disabled before this PR
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CREATE_CARD).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.USAGE_TEXT).assertIsDisplayed()
    // Spinners replace the card title and the list; not the fallback title or "no invitation yet"
    composeTestRule.onAllNodesWithTag(CreateInvitationTestTags.LOADING).assertCountEquals(2)
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CIRCLE_NAME).assertDoesNotExist()
    composeTestRule.onNodeWithText(string(R.string.createInvitationHeroTitle)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.EMPTY_LIST).assertDoesNotExist()

    // The name is known, but the list is not yet: create is enabled again; only the list spins
    state.value =
        CreateInvitationUIState(circleName = "Grandma's circle", isLoadingInvitations = true)
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.CIRCLE_NAME)
        .assertTextEquals(string(R.string.createInvitationForCircle, "Grandma's circle"))
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CREATE_CARD).assertIsEnabled()
    composeTestRule.onAllNodesWithTag(CreateInvitationTestTags.LOADING).assertCountEquals(1)
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.EMPTY_LIST).assertDoesNotExist()

    state.value = state.value.copy(isLoadingInvitations = false)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.LOADING).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.EMPTY_LIST)
        .assertTextEquals(string(R.string.createInvitationListEmpty))
    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CREATE_CARD).assertIsEnabled()
  }

  @Test
  fun circleNameShowsAndChangesAfterASwitch() {
    val state = MutableStateFlow(CreateInvitationUIState(circleName = "Grandma's circle"))
    setScreen(viewModel = mockk(relaxed = true) { every { uiState } returns state })

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.CIRCLE_NAME)
        .assertTextEquals(string(R.string.createInvitationForCircle, "Grandma's circle"))

    state.value = state.value.copy(circleName = "Arthur's family")
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.CIRCLE_NAME)
        .assertTextEquals(string(R.string.createInvitationForCircle, "Arthur's family"))
  }

  @Test
  fun usedStatusKeepsItsLabelThoughTheListLeavesItOut() {
    assertEquals(R.string.createInvitationStatusUsed, InvitationStatus.USED.labelRes())
  }

  /**
   * Runs [CreateInvitationDefaultsPreview] only.
   *
   * Exists solely for Sonar new-code coverage: the private composables keep convention defaults,
   * but the screen always passes arguments, so those defaults are otherwise uncovered branches.
   * This test does not assert screen behavior.
   */
  @Test
  fun defaultsPreviewCoversUnusedParameterBranches() {
    composeTestRule.setContent { CreateInvitationDefaultsPreview() }
  }

  @Test
  fun previewUsesDefaultViewModelFactoryAndShowsEmptyState() {
    val previewOwner =
        object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
          override val viewModelStore = ViewModelStore()
          override val defaultViewModelProviderFactory =
              object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                  require(modelClass.isAssignableFrom(CreateInvitationViewModel::class.java))
                  return CreateInvitationViewModel(
                      initialState = CreateInvitationUIState(),
                      profileRepository = mockk<ProfileRepository>(relaxed = true),
                      creationRepository = mockk<InvitationCreationRepository>(relaxed = true),
                      lookupRepository = mockk<InvitationLookupRepository>(relaxed = true),
                      activeCircleRepository = mockk<ActiveCircleRepository>(relaxed = true),
                      circleRepository = mockk<CareCircleRepository>(relaxed = true),
                      connectivityMonitor = FakeConnectivityMonitor(),
                  )
                      as T
                }
              }
        }

    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides previewOwner) {
        CreateInvitationScreenPreview()
      }
    }

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.HINT_BOX)
        .assertTextContains(string(R.string.createInvitationPlaceholder))
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.EMPTY_LIST)
        .assertTextEquals(string(R.string.createInvitationListEmpty))
  }

  @Test
  fun createClickNotifiesTheViewModel() {
    val viewModel = viewModel(CreateInvitationUIState())
    setScreen(viewModel)

    composeTestRule.onNodeWithTag(CreateInvitationTestTags.CREATE_CARD).performClick()

    verify(exactly = 1) { viewModel.createInvitation() }
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenErrorAndInvitationRowAreShownInFrench() {
    setScreen(
        viewModel(
            CreateInvitationUIState(
                circleName = "Cercle de Mamie",
                invitations = listOf(invitation("ACTIV123")),
                errorMsgRes = R.string.errorOffline,
            ),
        )
    )

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.TITLE)
        .assertTextEquals(string(R.string.createInvitationTitle))
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.CIRCLE_NAME)
        .assertTextEquals(string(R.string.createInvitationForCircle, "Cercle de Mamie"))
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.HINT_BOX)
        .assertTextContains(string(R.string.createInvitationPlaceholder))
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.USAGE_TEXT)
        .assertTextEquals(*string(R.string.createInvitationUsage).lines().toTypedArray())
    composeTestRule.onNodeWithText(string(R.string.createInvitationListHeader)).assertExists()
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.ERROR_MESSAGE)
        .assertTextEquals(string(R.string.errorOffline))
    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.codeRow("ACTIV123"))
        .assertTextEquals(
            "ACTIV123",
            string(R.string.createInvitationCreatedAt, createdAtText(Locale.FRENCH)),
            string(R.string.createInvitationStatusActive),
        )
  }

  @Test
  @Config(qualifiers = "+en-rUS")
  fun expiredInvitationShowsTheExpiredStatus() {
    setScreen(
        viewModel(
            CreateInvitationUIState(
                invitations =
                    listOf(
                        invitation(
                            "EXP12345",
                            InvitationStatus.EXPIRED,
                            expiresAt = CREATED_AT_MS,
                        ),
                    ),
            ),
        ),
    )

    composeTestRule
        .onNodeWithTag(CreateInvitationTestTags.codeRow("EXP12345"))
        .assertTextEquals(
            "EXP12345",
            string(R.string.createInvitationCreatedAt, createdAtText(Locale.US)),
            string(R.string.createInvitationStatusExpired),
        )
  }

  @Test
  fun copyButtonCopiesThatRowAndShowsTheMessage() {
    val state =
        MutableStateFlow(
            CreateInvitationUIState(
                invitations =
                    listOf(
                        invitation("FIRST123"),
                        invitation("SECOND12", InvitationStatus.EXPIRED),
                    ),
            ),
        )
    val viewModel =
        mockk<CreateInvitationViewModel>(relaxed = true) {
          every { uiState } returns state
          every { copyCode(any()) } answers
              {
                val code = args[0] as String
                state.value =
                    state.value.copy(
                        codeToCopy = code,
                        copiedMessageRes = R.string.createInvitationCodeCopied,
                    )
              }
          // Without a real clear, a second tap of the same code would leave the state unchanged
          // and the screen would not copy or toast again.
          every { clearCopiedCode() } answers
              {
                state.value = state.value.copy(codeToCopy = null, copiedMessageRes = null)
              }
        }
    setScreen(viewModel)
    ShadowToast.reset()
    val clipboard =
        checkNotNull(
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(ClipboardManager::class.java)
        ) {
          "No clipboard service"
        }
    val copySecond = composeTestRule.onNodeWithTag(CreateInvitationTestTags.copyCode("SECOND12"))

    composeTestRule.onNodeWithTag(CreateInvitationTestTags.copyCode("FIRST123")).assertIsDisplayed()
    copySecond
        .assertContentDescriptionEquals(string(R.string.createInvitationCopyCode, "SECOND12"))
        .performClick()
    composeTestRule.waitForIdle()

    assertEquals("SECOND12", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    assertEquals(
        string(R.string.createInvitationClipboardLabel),
        clipboard.primaryClip?.description?.label?.toString(),
    )
    assertEquals(string(R.string.createInvitationCodeCopied), ShadowToast.getTextOfLatestToast())
    assertEquals(1, ShadowToast.shownToastCount())

    clipboard.setPrimaryClip(ClipData.newPlainText("other", "OTHERCODE"))
    copySecond.performClick()
    composeTestRule.waitForIdle()

    assertEquals(2, ShadowToast.shownToastCount())
    assertEquals("SECOND12", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    assertEquals(
        string(R.string.createInvitationClipboardLabel),
        clipboard.primaryClip?.description?.label?.toString(),
    )
    assertEquals(string(R.string.createInvitationCodeCopied), ShadowToast.getTextOfLatestToast())
  }

  @Test
  fun aCopyRequestWithoutAMessageIsIgnored() {
    val state = MutableStateFlow(CreateInvitationUIState(codeToCopy = "SECOND12"))
    val viewModel = viewModel(state.value)
    every { viewModel.uiState } returns state
    setScreen(viewModel)
    ShadowToast.reset()
    val clipboard =
        checkNotNull(
            ApplicationProvider.getApplicationContext<Context>()
                .getSystemService(ClipboardManager::class.java)
        ) {
          "No clipboard service"
        }
    clipboard.setPrimaryClip(ClipData.newPlainText("other", "OTHERCODE"))

    composeTestRule.waitForIdle()

    assertEquals(0, ShadowToast.shownToastCount())
    assertEquals("OTHERCODE", clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    verify(exactly = 0) { viewModel.clearCopiedCode() }
  }

  @Test
  fun cancelCallsCheckout() {
    var checkedOut = false
    setScreen(viewModel = viewModel(CreateInvitationUIState()), checkout = { checkedOut = true })

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertTrue(checkedOut)
  }

  @Test
  fun selectingAnotherTabReportsThatTab() {
    var selected: Tab? = null
    setScreen(viewModel = viewModel(CreateInvitationUIState()), onTabSelected = { selected = it })

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Home))
        .performClick()

    assertEquals(CaregiverTab.Home, selected)
  }

  private fun viewModel(state: CreateInvitationUIState): CreateInvitationViewModel =
      mockk(relaxed = true) { every { uiState } returns MutableStateFlow(state) }

  private fun invitation(
      code: String,
      status: InvitationStatus = InvitationStatus.ACTIVE,
      expiresAt: Long = CREATED_AT_MS + ONE_DAY_MS,
  ): InvitationSummary =
      InvitationSummary(
          code = code,
          createdAt = CREATED_AT_MS,
          expiresAt = expiresAt,
          status = status,
      )

  private fun createdAtText(locale: Locale): String =
      DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
          .format(Date(CREATED_AT_MS))

  private fun setScreen(
      viewModel: CreateInvitationViewModel,
      onTabSelected: (Tab) -> Unit = {},
      checkout: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        CreateInvitationScreen(
            viewModel = viewModel,
            onTabSelected = onTabSelected,
            checkout = checkout,
        )
      }
    }
  }

  private companion object {
    const val CREATED_AT_MS = 1_700_000_000_000L
    const val ONE_DAY_MS = 86_400_000L
  }
}
