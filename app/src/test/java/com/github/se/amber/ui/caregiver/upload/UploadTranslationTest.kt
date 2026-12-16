// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload

import android.content.Context
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.caregiver.upload.media.AddPersonDialog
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
import com.github.se.amber.ui.utils.FrenchTranslationAssertions
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.picker.DateField
import com.github.se.amber.ui.utils.picker.DatePickerTestTags
import com.github.se.amber.ui.utils.picker.DisplayScrollableDatePicker
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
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
  private val translations = FrenchTranslationAssertions(context)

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
    every { viewModel.personCaptureRequests } returns emptyFlow()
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
    translations.assertTranslated(R.string.uploadTitle)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadChoosePicture))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.uploadChoosePicture)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadChooseAudio))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.uploadChooseAudio)
    composeTestRule.onNodeWithText(context.getString(R.string.uploadChooseText)).assertIsDisplayed()
    translations.assertTranslated(R.string.uploadChooseText)

    composeTestRule.runOnIdle { viewModel.setErrorMsg(R.string.uploadMediaErrorUploadFailed) }
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(context.getString(R.string.uploadMediaErrorUploadFailed))
    translations.assertTranslated(R.string.uploadMediaErrorUploadFailed)
  }

  @Test
  fun pictureScreenIsInFrench() {
    setPictureScreen()

    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.uploadPictureTitle))
    translations.assertTranslated(R.string.uploadPictureTitle)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureTake))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.uploadPictureTake)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureChoose))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.uploadPictureChoose)
    composeTestRule.onNodeWithText(context.getString(R.string.personInvolvedTitle)).assertExists()
    translations.assertTranslated(R.string.personInvolvedTitle)
    composeTestRule.onNodeWithText(context.getString(R.string.locationTitle)).assertExists()
    translations.assertTranslated(R.string.locationTitle)
    composeTestRule.onNodeWithText(context.getString(R.string.uploadPictureUpload)).assertExists()
    translations.assertTranslated(R.string.uploadPictureUpload)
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
    translations.assertTranslated(R.string.uploadPictureTakeAnother)
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureChooseAnother))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.uploadPictureChooseAnother)
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.PICTURE_SELECTED)
        .assertContentDescriptionEquals(context.getString(R.string.uploadPictureSelected))
    composeTestRule
        .onNodeWithText(context.getString(R.string.uploadPictureReplaceInfo))
        .assertExists()
    translations.assertTranslated(R.string.uploadPictureReplaceInfo)
    translations.assertTranslated(R.string.uploadPictureSelected)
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
    translations.assertTranslated(R.string.uploadPictureErrorSelect)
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
    translations.assertTranslated(R.string.unknownMember, 2)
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
    translations.assertTranslated(R.string.addPersonTitle)
    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.CLOSE)
        .assertContentDescriptionEquals(context.getString(R.string.popupDialogClose))
    translations.assertTranslated(R.string.popupDialogClose)
    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(context.getString(R.string.createProfilePhotoEmpty))
    translations.assertTranslated(R.string.createProfilePhotoEmpty)
    composeTestRule
        .onNodeWithText(context.getString(R.string.createProfileAddPhotoOptional))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.createProfileAddPhotoOptional)
    composeTestRule
        .onNodeWithText(context.getString(R.string.addPersonFirstName))
        .performScrollTo()
        .assertIsDisplayed()
    translations.assertTranslated(R.string.addPersonFirstName)
    // The fields scroll above the action button, so the nickname field may need a scroll.
    composeTestRule
        .onNodeWithText(context.getString(R.string.addPersonNickname))
        .performScrollTo()
        .assertIsDisplayed()
    translations.assertTranslated(R.string.addPersonNickname)
    composeTestRule
        .onNodeWithText(context.getString(R.string.inputErrorNameFormat))
        .performScrollTo()
        .assertIsDisplayed()
    translations.assertTranslated(R.string.inputErrorNameFormat)
  }

  @Test
  fun nobodyInTheCircleIsSaidInFrench() {
    composeTestRule.setContent { DisplayWhoIsInvolved() }

    composeTestRule
        .onNodeWithText(context.getString(R.string.personInvolvedEmpty))
        .assertIsDisplayed()
    translations.assertTranslated(R.string.personInvolvedEmpty)
  }

  @Test
  fun uploadMenuGroupsItsRowsUnderFrenchHeadings() {
    val viewModel = UploadViewModel()
    composeTestRule.setContent { UploadScreen(viewModel = viewModel) }

    composeTestRule.onNodeWithText(context.getString(R.string.uploadSectionAdd)).assertIsDisplayed()
    translations.assertTranslated(R.string.uploadSectionAdd)
    composeTestRule.onNodeWithText(context.getString(R.string.uploadSectionSee)).assertExists()
    translations.assertTranslated(R.string.uploadSectionSee)
    composeTestRule.onNodeWithText(context.getString(R.string.uploadSeeAudios)).assertExists()
    translations.assertTranslated(R.string.uploadSeeAudios)
    composeTestRule.onNodeWithText(context.getString(R.string.uploadSeeTexts)).assertExists()
    translations.assertTranslated(R.string.uploadSeeTexts)

    // The upload rows are under the first heading, the rows that show media under the second
    val addTop = topOf(UploadTestTags.ADD_SECTION)
    val uploadPictureTop = topOf(UploadTestTags.UPLOAD_PICTURE_BUTTON)
    val uploadTextTop = topOf(UploadTestTags.UPLOAD_TEXT_BUTTON)
    val seeTop = topOf(UploadTestTags.SEE_SECTION)
    val seePictureTop = topOf(UploadTestTags.SEE_PICTURE_BUTTON)
    assertTrue(addTop < uploadPictureTop)
    assertTrue(uploadTextTop < seeTop)
    assertTrue(seeTop < seePictureTop)
  }

  @Test
  fun datePickerLabelsAndMonthErrorAreInFrench() {
    composeTestRule.setContent { DisplayScrollableDatePicker(initialDate = MemoryDate(2020)) }

    // "Date" is the same word in both languages
    composeTestRule
        .onNodeWithTag(DatePickerTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.datePickerTitle))

    composeTestRule.onNodeWithText(context.getString(R.string.datePickerYear)).assertIsDisplayed()
    translations.assertTranslated(R.string.datePickerYear)
    // Empty month/day show the label both on the outline and as a grey placeholder.
    composeTestRule
        .onAllNodesWithText(context.getString(R.string.datePickerMonth))
        .onFirst()
        .assertIsDisplayed()
    translations.assertTranslated(R.string.datePickerMonth)
    composeTestRule
        .onAllNodesWithText(context.getString(R.string.datePickerDay))
        .onFirst()
        .assertIsDisplayed()
    translations.assertTranslated(R.string.datePickerDay)
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).performClick()
    composeTestRule
        .onNodeWithTag(DatePickerTestTags.MONTH_REQUIRED_ERROR)
        .assertTextEquals(context.getString(R.string.datePickerMonthRequired))
    translations.assertTranslated(R.string.datePickerMonthRequired)
  }

  @Test
  fun datePickerDialogTitleIsAWholeFrenchSentence() {
    composeTestRule.setContent { DisplayScrollableDatePicker(initialDate = MemoryDate(2020)) }

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.MONTH)).performClick()

    composeTestRule
        .onNodeWithTag(DatePickerTestTags.dialogTitle(DateField.MONTH))
        .assertTextEquals(context.getString(R.string.datePickerSelectMonth))
    translations.assertTranslated(R.string.datePickerSelectMonth)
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
    translations.assertTranslated(R.string.uploadPictureErrorCamera)
    translations.assertTranslated(R.string.uploadPictureErrorNotAPhoto)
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
    translations.assertTranslated(R.string.unknownMember, 3)
    translations.assertTranslated(R.string.uploadMediaErrorStillLoading)
  }

  /**
   * Calls [AddPersonDialog] with every argument left at its default, mainly so SonarCloud counts
   * the default-argument path of the new photo parameters as covered. It also checks that the
   * dialog is closed by default.
   */
  @Test
  fun addPersonDialogUsesItsDefaultPhotoArguments() {
    composeTestRule.setContent { AddPersonDialog() }

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW).assertDoesNotExist()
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
              translations.englishContext.resources.getQuantityString(id, 1, 1),
              resources.getQuantityString(id, 1, 1),
          )
        }
  }

  private fun topOf(tag: String) = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top
}
