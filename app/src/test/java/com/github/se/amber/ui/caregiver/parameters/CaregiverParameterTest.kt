// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Lou-Anne Maier, with assistance from Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.parameters

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.FrenchTranslationAssertions
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests the caregiver parameters screen: displayed elements, click callbacks and error toast. */
@RunWith(RobolectricTestRunner::class)
class CaregiverParameterScreenTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val translations = FrenchTranslationAssertions(context)

  /** Text of [id] in the current test language, with [args] for its placeholders. */
  private fun string(id: Int, vararg args: Any): String = context.getString(id, *args)

  private fun setScreen(
      viewModel: CaregiverParameterViewModel = CaregiverParameterViewModel(),
      onTabSelected: (Tab) -> Unit = {},
      onSwitchCareCircleClick: () -> Unit = {},
      onSavedPlacesClick: () -> Unit = {},
      onCreateInvitationClick: () -> Unit = {},
      onEnterInvitationClick: () -> Unit = {},
      onSignOutClick: () -> Unit = {},
      onDeleteAccountClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        CaregiverParameterScreen(
            viewModel = viewModel,
            onTabSelected = onTabSelected,
            onSwitchCareCircleClick = onSwitchCareCircleClick,
            onSavedPlacesClick = onSavedPlacesClick,
            onCreateInvitationClick = onCreateInvitationClick,
            onEnterInvitationClick = onEnterInvitationClick,
            onSignOutClick = onSignOutClick,
            onDeleteAccountClick = onDeleteAccountClick,
        )
      }
    }
  }

  @Test
  fun titleIsDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(CaregiverParametersTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun createCareCircleButtonIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertIsDisplayed()
  }

  @Test
  fun switchCareCircleButtonIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SWITCH_CARE_CIRCLE_BUTTON)
        .assertIsDisplayed()
  }

  @Test
  fun savedPlacesButtonIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SAVED_PLACES_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
  }

  @Test
  fun createInvitationButtonIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.CREATE_INVITATION_BUTTON)
        .assertIsDisplayed()
  }

  @Test
  fun enterInvitationButtonIsDisplayedWithItsLabel() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.ENTER_INVITATION_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.caregiverParameterEnterInvitation))
  }

  @Test
  fun signOutButtonIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SIGN_OUT_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
  }

  @Test
  fun bottomBarIsDisplayed() {
    setScreen()

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun createClickInvokesTheCreateCallback() {
    var createClicks = 0
    setScreen(onCreateInvitationClick = { createClicks++ })

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.CREATE_INVITATION_BUTTON)
        .performClick()

    assertEquals(1, createClicks)
  }

  @Test
  fun enterClickInvokesTheEnterCallback() {
    var enterClicks = 0
    setScreen(onEnterInvitationClick = { enterClicks++ })

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.ENTER_INVITATION_BUTTON)
        .performScrollTo()
        .performClick()

    assertEquals(1, enterClicks)
  }

  @Test
  fun boardOfPeopleButton_isDisplayedAndInvokesTheCallback() {
    var boardOfPeopleClicks = 0
    val viewModel = CaregiverParameterViewModel()
    composeTestRule.setContent {
      AmberAppTheme {
        CaregiverParameterScreen(
            viewModel = viewModel,
            onBoardOfPeopleClick = { boardOfPeopleClicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.BOARD_OF_PEOPLE_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterBoardOfPeople))
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag(CaregiverParametersTestTags.BOARD_OF_PEOPLE_BUTTON).performClick()

    assertEquals(1, boardOfPeopleClicks)
  }

  @Test
  fun signOutClickInvokesTheCallback() {
    var signOutClicks = 0
    setScreen(onSignOutClick = { signOutClicks++ })

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SIGN_OUT_BUTTON)
        .performScrollTo()
        .performClick()

    assertEquals(1, signOutClicks)
  }

  @Test
  fun deleteAccountClickInvokesTheCallback() {
    var deleteAccountClicks = 0
    setScreen(onDeleteAccountClick = { deleteAccountClicks++ })

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.DELETE_ACCOUNT_BUTTON)
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()

    assertEquals(1, deleteAccountClicks)
  }

  @Test
  fun savedPlacesButtonCallsCallbackOnClick() {
    var clicks = 0
    setScreen(onSavedPlacesClick = { clicks++ })

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SAVED_PLACES_BUTTON)
        .performScrollTo()
        .performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun switchCareCircleButtonCallsCallbackOnClick() {
    var clicks = 0
    setScreen(onSwitchCareCircleClick = { clicks++ })

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SWITCH_CARE_CIRCLE_BUTTON)
        .performScrollTo()
        .performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun errorPopupShowsTheTranslatedMessage() {
    val viewModel = CaregiverParameterViewModel().apply { setErrorMsg(R.string.signOutError) }
    setScreen(viewModel = viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.signOutError))
  }

  @Test
  fun closingTheErrorPopupClearsTheErrorFromTheState() {
    val viewModel = CaregiverParameterViewModel().apply { setErrorMsg(R.string.signOutError) }
    setScreen(viewModel = viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun noPopupIsShownWhenThereIsNoError() {
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun screenUsesDefaultCallbacksWhenOmitted() {
    val viewModel = CaregiverParameterViewModel()
    composeTestRule.setContent { AmberAppTheme { CaregiverParameterScreen(viewModel = viewModel) } }

    composeTestRule.onNodeWithTag(CaregiverParametersTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.SIGN_OUT_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(CaregiverParametersTestTags.BOARD_OF_PEOPLE_BUTTON).performClick()
    composeTestRule.waitForIdle()

    // Default onSignOutClick is a no-op; screen remains displayed.
    composeTestRule.onNodeWithTag(CaregiverParametersTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun screenPreviewRendersWithoutCrashing() {
    composeTestRule.setContent { CaregiverParameterScreenPreview() }

    composeTestRule.onNodeWithTag(CaregiverParametersTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun titleReadsParameters() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.TITLE)
        .assertTextEquals(string(R.string.caregiverParameterTitle))
  }

  @Test
  fun createCareCircleButtonShowsItsLabel() {
    setScreen()

    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterCreateCareCircle))
        .assertIsDisplayed()
  }

  @Test
  fun createInvitationButtonShowsItsLabel() {
    setScreen()

    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterCreateInvitation))
        .assertIsDisplayed()
  }

  @Test
  fun signOutButtonShowsItsLabel() {
    setScreen()

    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterSignOut))
        .performScrollTo()
        .assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench() {
    setScreen()

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.TITLE)
        .assertTextEquals(string(R.string.caregiverParameterTitle))
    translations.assertTranslated(R.string.caregiverParameterTitle)
    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterCreateCareCircle))
        .assertExists()
    translations.assertTranslated(R.string.caregiverParameterCreateCareCircle)
    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterEnterInvitation))
        .assertExists()
    translations.assertTranslated(R.string.caregiverParameterEnterInvitation)
    composeTestRule.onNodeWithText(string(R.string.caregiverParameterSignOut)).assertExists()
    translations.assertTranslated(R.string.caregiverParameterSignOut)
    translations.assertTranslated(R.string.caregiverParameterCreateInvitation)
  }

  @Test
  fun actionsAreOrderedBySection() {
    setScreen()

    val peopleTop = topOf(CaregiverParametersTestTags.PEOPLE_SECTION)
    val boardTop = topOf(CaregiverParametersTestTags.BOARD_OF_PEOPLE_BUTTON)
    val placesTop = topOf(CaregiverParametersTestTags.PLACES_SECTION)
    val savedPlacesTop = topOf(CaregiverParametersTestTags.SAVED_PLACES_BUTTON)
    val circlesTop = topOf(CaregiverParametersTestTags.CIRCLES_SECTION)
    val switchCircleTop = topOf(CaregiverParametersTestTags.SWITCH_CARE_CIRCLE_BUTTON)
    val createCircleTop = topOf(CaregiverParametersTestTags.CREATE_CARE_CIRCLE_BUTTON)
    val invitationsTop = topOf(CaregiverParametersTestTags.INVITATIONS_SECTION)
    val createInvitationTop = topOf(CaregiverParametersTestTags.CREATE_INVITATION_BUTTON)
    val enterInvitationTop = topOf(CaregiverParametersTestTags.ENTER_INVITATION_BUTTON)
    val accountTop = topOf(CaregiverParametersTestTags.ACCOUNT_SECTION)
    val signOutTop = topOf(CaregiverParametersTestTags.SIGN_OUT_BUTTON)
    val deleteTop = topOf(CaregiverParametersTestTags.DELETE_ACCOUNT_BUTTON)

    assertTrue(peopleTop < boardTop)
    assertTrue(boardTop < placesTop)
    assertTrue(placesTop < savedPlacesTop)
    assertTrue(savedPlacesTop < circlesTop)
    assertTrue(circlesTop < switchCircleTop)
    assertTrue(switchCircleTop < createCircleTop)
    assertTrue(createCircleTop < invitationsTop)
    assertTrue(invitationsTop < createInvitationTop)
    assertTrue(createInvitationTop < enterInvitationTop)
    assertTrue(enterInvitationTop < accountTop)
    assertTrue(accountTop < signOutTop)
    assertTrue(signOutTop < deleteTop)
  }

  @Test
  fun createCareCircleClickDoesNotTriggerTheOtherActions() {
    var createInvitationClicks = 0
    var enterInvitationClicks = 0
    var signOutClicks = 0
    setScreen(
        onCreateInvitationClick = { createInvitationClicks++ },
        onEnterInvitationClick = { enterInvitationClicks++ },
        onSignOutClick = { signOutClicks++ },
    )

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .performClick()

    assertEquals(0, createInvitationClicks)
    assertEquals(0, enterInvitationClicks)
    assertEquals(0, signOutClicks)
  }

  @Test
  fun screenPreviewShowsTheCreateCareCircleButton() {
    composeTestRule.setContent { CaregiverParameterScreenPreview() }

    composeTestRule
        .onNodeWithTag(CaregiverParametersTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.caregiverParameterCreateCareCircle))
        .assertIsDisplayed()
  }

  private fun topOf(tag: String) = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top

  @Test
  fun parameterRowWithoutArgumentsIsAnEmptyRowThatIgnoresTaps() {
    composeTestRule.setContent { AmberAppTheme { ParameterRow() } }

    // The default action does nothing, so tapping the row must not fail
    composeTestRule.onNode(hasClickAction()).assertIsDisplayed().performClick()
  }
}
