// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.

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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconTextTestTags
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

  /** Fake callbacks: record which callbacks of the screen were invoked, in order. */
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

    fun onSeePictureClick() {
      calls.add("seePicture")
    }

    fun onSeeAudioClick() {
      calls.add("seeAudio")
    }

    fun onSeeTextClick() {
      calls.add("seeText")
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
          onSeePictureClick = actions::onSeePictureClick,
          onSeeAudioClick = actions::onSeeAudioClick,
          onSeeTextClick = actions::onSeeTextClick,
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

  private fun string(id: Int): String =
      InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

  // ---------- Upload: display ----------
  @Test
  fun screenDisplaysTitleNavigationAndAllButtons() {
    setUpload()
    node(UploadTestTags.TITLE).assertIsDisplayed()
    node(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU).assertIsDisplayed()

    listOf(
            UploadTestTags.UPLOAD_PICTURE_BUTTON to R.string.uploadChoosePicture,
            UploadTestTags.UPLOAD_AUDIO_BUTTON to R.string.uploadChooseAudio,
            UploadTestTags.UPLOAD_TEXT_BUTTON to R.string.uploadChooseText,
            UploadTestTags.SEE_PICTURE_BUTTON to R.string.uploadSeePictures,
            UploadTestTags.SEE_AUDIO_BUTTON to R.string.uploadSeeAudios,
            UploadTestTags.SEE_TEXT_BUTTON to R.string.uploadSeeTexts,
        )
        .forEach { (tag, label) ->
          node(tag)
              .performScrollTo()
              .assertIsDisplayed()
              .assertTextContains(string(label))
              .assertHasClickAction()
        }
    // Each of the six navigation rows keeps a trailing chevron.
    assertEquals(
        6,
        composeTestRule
            .onAllNodesWithTag(DisplayBoxWithIconTextTestTags.CHEVRON, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .size,
    )
  }

  // ---------- Upload: callbacks ----------
  @Test
  fun eachButtonInvokesOnlyItsOwnCallback() {
    val actions = FakeUploadActions()
    setUpload(actions = actions)

    listOf(
            UploadTestTags.UPLOAD_PICTURE_BUTTON,
            UploadTestTags.UPLOAD_AUDIO_BUTTON,
            UploadTestTags.UPLOAD_TEXT_BUTTON,
            UploadTestTags.SEE_PICTURE_BUTTON,
            UploadTestTags.SEE_AUDIO_BUTTON,
            UploadTestTags.SEE_TEXT_BUTTON,
        )
        .forEach { node(it).performScrollTo().performClick() }

    composeTestRule.runOnIdle {
      assertEquals(
          listOf("picture", "audio", "text", "seePicture", "seeAudio", "seeText"),
          actions.calls,
      )
    }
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
    node(SAMPLE_BUTTON_TAG).assertIsDisplayed()
    node(SAMPLE_BUTTON_TAG).assertTextContains(SAMPLE_TEXT)
    node(SAMPLE_BUTTON_TAG).assertHasClickAction()
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.ICON, useUnmergedTree = true)
        .assertContentDescriptionEquals(SAMPLE_DESCRIPTION)
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.CHEVRON, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  private companion object {
    const val SAMPLE_BUTTON_TAG = "sample_display_button"
    const val SAMPLE_TEXT = "Sample label"
    const val SAMPLE_DESCRIPTION = "Sample description"
  }
}
