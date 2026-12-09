// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.caregiver.upload

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.caregiver.upload.media.AddPersonDialogTestTags
import com.github.se.amber.ui.caregiver.upload.media.CommonMediaUIState
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolved
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolvedTestTags
import com.github.se.amber.ui.caregiver.upload.media.MediaViewModelErrorMessage
import com.github.se.amber.ui.caregiver.upload.media.unknownMemberLabel
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreen
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureUIState
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModelErrorMessage
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.picker.DateField
import com.github.se.amber.ui.utils.picker.DatePickerTestTags
import com.github.se.amber.ui.utils.picker.DisplayScrollableDatePicker
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Checks that the caregiver upload screens show their text and error dialogs in French. The
 * ViewModels are mocked, so no repository is called.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr")
class UploadTranslationTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  /** English resources reveal when a French assertion silently uses the default value. */
  private val englishContext: Context
    get() =
        context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        )

  /**
   * Confirms that a French resource differs from its English fallback, so a missing translation
   * cannot make a UI assertion pass unnoticed.
   *
   * @param id the string resource checked in the French test.
   * @param args formatting values shared by the French and English strings.
   */
  private fun assertTranslated(@StringRes id: Int, vararg args: Any) {
    assertNotEquals(englishContext.getString(id, *args), context.getString(id, *args))
  }

  /** Shows the picture upload screen with [state] and the people [options]. */
  private fun setPictureScreen(
      state: UploadPictureUIState = UploadPictureUIState(),
      options: Map<String, UiText> = emptyMap(),
  ) {
    val viewModel = mockk<UploadPictureViewModel>(relaxed = true)
    every { viewModel.uiState } returns MutableStateFlow(state)
    every { viewModel.careCircle } returns MutableStateFlow(null)
    every { viewModel.involvedOptions } returns MutableStateFlow(options)
    every { viewModel.placeOptions } returns MutableStateFlow(emptyMap())
    composeTestRule.setContent { UploadPictureScreen(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  @Test
  fun uploadMenuAndItsErrorPopupAreInFrench() {
    val viewModel = UploadViewModel()
    composeTestRule.setContent { UploadScreen(viewModel = viewModel) }

    composeTestRule
        .onNodeWithTag(UploadTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.uploadTitle))
    assertTranslated(R.string.uploadTitle)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadChoosePicture))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadChooseAudio))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.uploadChooseText)).assertIsDisplayed()

    composeTestRule.runOnIdle { viewModel.setErrorMsg(R.string.uploadMediaErrorUploadFailed) }
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(context.getString(R.string.uploadMediaErrorUploadFailed))
    assertTranslated(R.string.uploadMediaErrorUploadFailed)
  }

  @Test
  fun pictureScreenIsInFrench() {
    setPictureScreen()

    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.uploadPictureTitle))
    assertTranslated(R.string.uploadPictureTitle)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureTake))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureChoose))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.personInvolvedTitle)).assertExists()
    composeTestRule.onNodeWithText(context.getString(R.string.locationTitle)).assertExists()
    composeTestRule.onNodeWithText(context.getString(R.string.uploadPictureUpload)).assertExists()
  }

  @Test
  fun pictureScreenWithAPictureIsInFrench() {
    setPictureScreen(
        UploadPictureUIState(
            pictureFile = File("picture.jpg"),
            pictureWidth = 640,
            pictureHeight = 480,
        )
    )

    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureTakeAnother))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureChooseAnother))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.PICTURE_SELECTED)
        .assertContentDescriptionEquals(context.getString(R.string.uploadPictureSelected))
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureReplaceInfo))
        .assertExists()
    assertTranslated(R.string.uploadPictureSelected)
  }

  @Test
  fun pictureScreenErrorPopupIsInFrench() {
    setPictureScreen(
        UploadPictureUIState(
            common =
                CommonMediaUIState(
                    errorMsgRes = UploadPictureViewModelErrorMessage.SELECT_PICTURE.messageRes
                )
        )
    )

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(context.getString(R.string.uploadPictureErrorSelect))
    assertTranslated(R.string.uploadPictureErrorSelect)
  }

  @Test
  fun peopleChipsShowNamesAsTypedAndUnknownMembersInFrench() {
    setPictureScreen(
        options = mapOf("p1" to UiText.Dynamic("Mamie Jo"), "m2" to unknownMemberLabel(2))
    )

    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("p1"), useUnmergedTree = true)
        .assertExists()
    composeTestRule.onNodeWithText("Mamie Jo").assertExists()
    composeTestRule.onNodeWithText(context.getString(R.string.unknownMember, 2)).assertExists()
    assertTranslated(R.string.unknownMember, 2)
  }

  @Test
  fun addPersonDialogAndItsNameErrorAreInFrench() {
    setPictureScreen(
        UploadPictureUIState(
            common =
                CommonMediaUIState(
                    isAddPersonOpen = true,
                    personFirstName = "Anne",
                    personNickname = "Nana2",
                )
        )
    )

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.addPersonTitle)).assertIsDisplayed()
    assertTranslated(R.string.addPersonTitle)
    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.CLOSE)
        .assertContentDescriptionEquals(context.getString(R.string.popupDialogClose))
    composeTestRule
        .onNodeWithText(context.getString(R.string.addPersonFirstName))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.addPersonNickname))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.inputErrorNameFormat))
        .performScrollTo()
        .assertIsDisplayed()
    assertTranslated(R.string.inputErrorNameFormat)
  }

  @Test
  fun nobodyInTheCircleIsSaidInFrench() {
    composeTestRule.setContent { DisplayWhoIsInvolved() }

    composeTestRule
        .onNodeWithText(context.getString(R.string.personInvolvedEmpty))
        .assertIsDisplayed()
    assertTranslated(R.string.personInvolvedEmpty)
  }

  @Test
  fun datePickerLabelsAndMonthErrorAreInFrench() {
    composeTestRule.setContent { DisplayScrollableDatePicker(initialDate = MemoryDate(2020)) }

    composeTestRule.onNodeWithText(context.getString(R.string.datePickerYear)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.datePickerMonth)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.datePickerDay)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).performClick()
    composeTestRule
        .onNodeWithTag(DatePickerTestTags.MONTH_REQUIRED_ERROR)
        .assertTextEquals(context.getString(R.string.datePickerMonthRequired))
    assertTranslated(R.string.datePickerMonthRequired)
  }

  @Test
  fun datePickerDialogTitleIsAWholeFrenchSentence() {
    composeTestRule.setContent { DisplayScrollableDatePicker(initialDate = MemoryDate(2020)) }

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.MONTH)).performClick()

    composeTestRule
        .onNodeWithTag(DatePickerTestTags.dialogTitle(DateField.MONTH))
        .assertTextEquals(context.getString(R.string.datePickerSelectMonth))
    assertTranslated(R.string.datePickerSelectMonth)
  }

  @Test
  fun cameraErrorsAreInFrench() {
    assertEquals(
        context.getString(R.string.uploadPictureErrorCamera),
        context.getString(UploadPictureViewModelErrorMessage.COULD_NOT_OPEN_CAMERA.messageRes),
    )
    assertEquals(
        context.getString(R.string.uploadPictureErrorNotAPhoto),
        context.getString(UploadPictureViewModelErrorMessage.NOT_A_PHOTO.messageRes),
    )
    assertTranslated(R.string.uploadPictureErrorCamera)
    assertTranslated(R.string.uploadPictureErrorNotAPhoto)
  }

  @Test
  fun unknownMemberAndSharedErrorsResolveInFrench() {
    assertEquals(
        context.getString(R.string.unknownMember, 3),
        unknownMemberLabel(3).asString(context.resources),
    )
    assertEquals(
        context.getString(R.string.uploadMediaErrorStillLoading),
        context.getString(MediaViewModelErrorMessage.STILL_LOADING.messageRes),
    )
    assertTranslated(R.string.unknownMember, 3)
    assertTranslated(R.string.uploadMediaErrorStillLoading)
  }

  @Test
  fun countedHintsUseTheFrenchPluralForms() {
    val resources = context.resources
    // Keep the displayed number fixed so only the selected plural form can differ.
    assertNotEquals(
        resources.getQuantityString(R.plurals.textFieldMaxCharReached, 1, 1),
        resources.getQuantityString(R.plurals.textFieldMaxCharReached, 50, 1),
    )
    assertNotEquals(
        resources.getQuantityString(R.plurals.textFieldMaxLinesReached, 1, 1),
        resources.getQuantityString(R.plurals.textFieldMaxLinesReached, 50, 1),
    )
    assertNotEquals(
        resources.getQuantityString(R.plurals.locationQueryTooShort, 1, 1),
        resources.getQuantityString(R.plurals.locationQueryTooShort, 50, 1),
    )
    listOf(
            R.plurals.textFieldMaxCharReached,
            R.plurals.textFieldMaxLinesReached,
            R.plurals.locationQueryTooShort,
        )
        .forEach { id ->
          assertNotEquals(
              englishContext.resources.getQuantityString(id, 1, 1),
              resources.getQuantityString(id, 1, 1),
          )
        }
  }
}
