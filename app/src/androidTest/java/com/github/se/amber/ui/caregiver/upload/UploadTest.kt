// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.caregiver.upload

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UploadTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Fake callbacks: record which upload callbacks were invoked, in order. */
  private class FakeUploadActions {
    val calls = mutableListOf<String>()

    fun onUploadPictureClick() {
      calls.add("picture")
    }

    fun onUploadAudioClick() {
      calls.add("audio")
    }

    fun onUploadTextClick() {
      calls.add("text")
    }
  }

  // ---------- Setup helpers ----------
  private fun setUpload(
      viewModel: UploadViewModel = UploadViewModel(),
      actions: FakeUploadActions = FakeUploadActions(),
  ) {
    composeTestRule.setContent {
      UploadScreen(
          viewModel = viewModel,
          onUploadPictureClick = actions::onUploadPictureClick,
          onUploadAudioClick = actions::onUploadAudioClick,
          onUploadTextClick = actions::onUploadTextClick,
      )
    }
  }

  private fun setDisplayButton(onClick: () -> Unit = {}) {
    composeTestRule.setContent {
      DisplayButton(
          icon = Icons.Outlined.Description,
          text = SAMPLE_TEXT,
          description = SAMPLE_DESCRIPTION,
          onClick = onClick,
          modifier = Modifier.testTag(SAMPLE_BUTTON_TAG),
      )
    }
  }

  // ---------- Node / check helpers ----------
  private fun node(tag: String): SemanticsNodeInteraction = composeTestRule.onNodeWithTag(tag)

  private fun checkIsDisplayed(tag: String) {
    node(tag).assertIsDisplayed()
  }

  // ---------- Upload: display ----------
  @Test
  fun bottomNavigationMenuIsDisplayed() {
    setUpload()
    checkIsDisplayed(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
  }

  @Test
  fun titleIsDisplayed() {
    setUpload() // setContent must run first
    composeTestRule.onNodeWithTag(UploadTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun pictureButtonIsDisplayed() {
    setUpload()
    checkIsDisplayed(UploadTestTags.UPLOAD_PICTURE_BUTTON)
  }

  @Test
  fun audioButtonIsDisplayed() {
    setUpload()
    checkIsDisplayed(UploadTestTags.UPLOAD_AUDIO_BUTTON)
  }

  @Test
  fun textButtonIsDisplayed() {
    setUpload()
    checkIsDisplayed(UploadTestTags.UPLOAD_TEXT_BUTTON)
  }

  // ---------- Upload: accessibility ----------
  @Test
  fun buttonHaveClickAction() {
    setUpload()
    node(UploadTestTags.UPLOAD_PICTURE_BUTTON).assertHasClickAction()
    node(UploadTestTags.UPLOAD_AUDIO_BUTTON).assertHasClickAction()
    node(UploadTestTags.UPLOAD_TEXT_BUTTON).assertHasClickAction()
  }

  // ---------- Upload: callbacks ----------
  @Test
  fun clickingPictureButtonInvokesOnlyPictureCallback() {
    val actions = FakeUploadActions()
    setUpload(actions = actions)
    node(UploadTestTags.UPLOAD_PICTURE_BUTTON).performClick()
    assertEquals(listOf("picture"), actions.calls)
  }

  @Test
  fun clickingAudioButtonInvokesOnlyAudioCallback() {
    val actions = FakeUploadActions()
    setUpload(actions = actions)
    node(UploadTestTags.UPLOAD_AUDIO_BUTTON).performClick()
    assertEquals(listOf("audio"), actions.calls)
  }

  @Test
  fun clickingTextButtonInvokesOnlyTextCallback() {
    val actions = FakeUploadActions()
    setUpload(actions = actions)
    node(UploadTestTags.UPLOAD_TEXT_BUTTON).performClick()
    assertEquals(listOf("text"), actions.calls)
  }

  // ---------- Upload: error handling ----------
  @Test
  fun errorIsShownInAPopupAndClearedWhenItIsClosed() {
    val viewModel = UploadViewModel()
    setUpload(viewModel = viewModel)
    node(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()

    composeTestRule.runOnIdle { viewModel.setErrorMsg(R.string.uploadMediaErrorUploadFailed) }
    composeTestRule.waitForIdle()
    node(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()

    node(PopupDialogForErrorsTestTags.DISMISS).performClick()
    composeTestRule.waitForIdle()

    node(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  // ---------- DisplayButton Function----------
  @Test
  fun displayButtonFillCriteria() {
    setDisplayButton()
    checkIsDisplayed(SAMPLE_BUTTON_TAG)
    node(SAMPLE_BUTTON_TAG).assertTextContains(SAMPLE_TEXT)
    node(SAMPLE_BUTTON_TAG).assertContentDescriptionEquals(SAMPLE_DESCRIPTION)
    node(SAMPLE_BUTTON_TAG).assertHasClickAction()
  }

  private companion object {
    const val SAMPLE_BUTTON_TAG = "sample_display_button"
    const val SAMPLE_TEXT = "Sample label"
    const val SAMPLE_DESCRIPTION = "Sample description"
  }
}
