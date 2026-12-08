// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.parameters

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PatientParameterScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  /** Text of [id] in the current test language, with [args] for its placeholders. */
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private fun setScreen(
      viewModel: PatientParameterViewModel = PatientParameterViewModel(),
      onTabSelected: (Tab) -> Unit = {},
      onSignOutClick: () -> Unit = {},
      onDeleteClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        PatientParameterScreen(
            viewModel = viewModel,
            onTabSelected = onTabSelected,
            onSignOutClick = onSignOutClick,
            onDeleteAccountClick = onDeleteClick,
        )
      }
    }
  }

  @Test
  fun titleIsDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(PatientParameterTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun signOutButtonIsDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(PatientParameterTestTags.SIGN_OUT_BUTTON).assertIsDisplayed()
  }

  @Test
  fun deleteButtonIsDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(PatientParameterTestTags.DELETE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun deleteClickInvokesTheCallback_andDoesNotInvokeTheSignOutCallback() {
    var clicks = 0
    var signOutClicks = 0
    setScreen(onDeleteClick = { clicks++ }, onSignOutClick = { signOutClicks++ })

    composeTestRule.onNodeWithTag(PatientParameterTestTags.DELETE_BUTTON).performClick()

    assertEquals(1, clicks)
    assertEquals(0, signOutClicks)
  }

  @Test
  fun bottomBarIsDisplayed() {
    setScreen()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun signOutClickInvokesTheCallback() {
    var clicks = 0
    setScreen(onSignOutClick = { clicks++ })

    composeTestRule.onNodeWithTag(PatientParameterTestTags.SIGN_OUT_BUTTON).performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun errorPopupShowsTheTranslatedMessage() {
    val viewModel = PatientParameterViewModel().apply { setErrorMsg(R.string.signOutError) }
    setScreen(viewModel = viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.signOutError))
  }

  @Test
  fun closingTheErrorPopupClearsTheErrorFromTheState() {
    val viewModel = PatientParameterViewModel().apply { setErrorMsg(R.string.signOutError) }
    setScreen(viewModel = viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    composeTestRule.waitForIdle()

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
    val viewModel = PatientParameterViewModel()
    composeTestRule.setContent { AmberAppTheme { PatientParameterScreen(viewModel = viewModel) } }

    composeTestRule.onNodeWithTag(PatientParameterTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientParameterTestTags.SIGN_OUT_BUTTON).performClick()
    composeTestRule.waitForIdle()

    // Default onSignOutClick is a no-op; screen remains displayed.
    composeTestRule.onNodeWithTag(PatientParameterTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun previewRendersWithoutCrashing() {
    composeTestRule.setContent { PatientParameterScreenPreview() }

    composeTestRule.onNodeWithTag(PatientParameterTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench() {
    setScreen()

    composeTestRule.onNodeWithTag(PatientParameterTestTags.TITLE).assertTextEquals("Paramètres")
    composeTestRule
        .onNodeWithTag(PatientParameterTestTags.SIGN_OUT_BUTTON)
        .assertTextEquals("Se déconnecter")
  }

  @Test
  @Config(qualifiers = "fr")
  fun errorPopupIsShownInFrench() {
    val viewModel = PatientParameterViewModel().apply { setErrorMsg(R.string.signOutError) }
    setScreen(viewModel = viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.TITLE).assertTextEquals("Erreur")
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.signOutError))
  }
}
