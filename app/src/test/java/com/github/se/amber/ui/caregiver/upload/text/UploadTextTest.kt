// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.text

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags
import com.github.se.amber.ui.caregiver.upload.UploadScreen
import com.github.se.amber.ui.caregiver.upload.UploadScreenDarkPreview
import com.github.se.amber.ui.caregiver.upload.UploadTestTags
import com.github.se.amber.ui.caregiver.upload.media.CommonMediaUIState
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolvedTestTags
import com.github.se.amber.ui.caregiver.upload.media.MediaEvent
import com.github.se.amber.ui.caregiver.upload.media.MediaLocationUIState
import com.github.se.amber.ui.caregiver.upload.media.STUB_DEFAULT_DATE
import com.github.se.amber.ui.caregiver.upload.media.stubAddPersonViewModel
import com.github.se.amber.ui.caregiver.upload.media.stubScreenState
import com.github.se.amber.ui.common.location.LocationFieldTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.picker.DateField
import com.github.se.amber.ui.utils.picker.DatePickerTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests the upload-text entry button and that the screen sends edits to [UploadTextViewModel]. */
@RunWith(RobolectricTestRunner::class)
class UploadTextScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val placeQuery = "Rue du Midi"
  private val placeAddress = "Rue du Midi 12, 1003 Lausanne"
  private val suggestedPlace =
      FoundPlace(GeoLocation(lat = 46.52, lng = 6.63, placeName = placeQuery), placeAddress)

  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  /** Text of a string resource in English, whatever the locale of the test. */
  private fun englishString(id: Int): String {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val english = Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
    return context.createConfigurationContext(english).getString(id)
  }

  @Test
  fun textButtonIsShownAndOnlyThatCallbackRuns() {
    var pictureClicked = false
    var audioClicked = false
    var textClicked = false
    composeTestRule.setContent {
      UploadScreen(
          onUploadPictureClick = { pictureClicked = true },
          onUploadAudioClick = { audioClicked = true },
          onUploadTextClick = { textClicked = true },
      )
    }

    composeTestRule
        .onNodeWithTag(UploadTestTags.UPLOAD_TEXT_BUTTON)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.uploadChooseText))
        .performClick()

    assertTrue(textClicked)
    assertFalse(pictureClicked)
    assertFalse(audioClicked)
  }

  @Test
  fun screenShowsTheTitleAndDescriptionAndGoesBack() {
    var wentBack = false
    composeTestRule.setContent {
      UploadTextScreen(viewModel = viewModel(), goBack = { wentBack = true })
    }

    composeTestRule
        .onNodeWithTag(UploadTextTestTags.TITLE)
        .assertTextEquals(string(R.string.uploadTextTitle))
    composeTestRule.onNodeWithText(string(R.string.uploadTextTitleLabel)).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.uploadTextDescriptionLabel))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadTextTestTags.UPLOAD_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertTrue(wentBack)
  }

  @Test
  fun titleAndBodyAreSentToTheViewModel() {
    val viewModel = viewModel()
    showScreen(viewModel)

    field(UploadTextTestTags.STORY_TITLE).performTextInput("Market day")
    field(UploadTextTestTags.DESCRIPTION).performTextInput("We bought bread.")

    verify { viewModel.setTitle(any()) }
    verify { viewModel.setText(any()) }
  }

  @Test
  fun readyStoryEnablesUploadAndCallsUploadMedia() {
    var leftTheScreen = false
    val viewModel =
        viewModel(
            UploadTextUIState(title = "Market day", text = "We bought bread."),
        )
    showScreen(viewModel, onUpload = { leftTheScreen = true })

    composeTestRule.onNodeWithTag(UploadTextTestTags.UPLOAD_BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(UploadTextTestTags.UPLOAD_BUTTON).performClick()

    verify { viewModel.uploadMedia() }
    assertFalse(leftTheScreen)
  }

  @Test
  fun relatedPeopleAreSelectableAndTappingAResultSelectsThePlace() {
    val state =
        MutableStateFlow(
            UploadTextUIState(
                common =
                    CommonMediaUIState(
                        location =
                            MediaLocationUIState(
                                query = placeQuery,
                                suggestions = listOf(suggestedPlace),
                            )
                    )
            )
        )
    val viewModel = viewModel(state.value)
    every { viewModel.uiState } returns state
    every { viewModel.involvedOptions } returns
        MutableStateFlow(
            mapOf(
                "patient" to UiText.Dynamic("Ada"),
                "caregiver" to UiText.Dynamic("Bea"),
                "grandma" to UiText.Dynamic("Grandma"),
            )
        )
    every { viewModel.placeOptions } returns MutableStateFlow(mapOf("home" to "Grandma's house"))
    every { viewModel.toggleShownId("patient") } answers
        {
          state.value =
              state.value.copy(common = state.value.common.copy(shownIds = setOf("patient")))
        }
    every { viewModel.selectPlace(suggestedPlace) } answers
        {
          state.value =
              state.value.copy(
                  common =
                      state.value.common.copy(
                          location =
                              MediaLocationUIState(
                                  query = placeAddress,
                                  pickedPlace = suggestedPlace.withAddressAsName(),
                              )
                      )
              )
        }

    showScreen(viewModel)

    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("patient"))
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("caregiver"))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("grandma"))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("patient"))
        .assertIsSelected()
    verify { viewModel.toggleShownId("patient") }

    composeTestRule.onNodeWithText("Grandma's house").performScrollTo().performClick()
    verify { viewModel.selectPlace("home") }

    composeTestRule.onNodeWithText(placeAddress).performScrollTo().performClick()
    verify { viewModel.selectPlace(suggestedPlace) }
    field(LocationFieldTestTags.SEARCH_FIELD).assertTextEquals(placeAddress)
  }

  @Test
  fun aFailedPlaceSearchCanBeRetried() {
    val viewModel =
        viewModel(
            UploadTextUIState(
                common =
                    CommonMediaUIState(
                        location = MediaLocationUIState(query = placeQuery, searchFailed = true)
                    )
            )
        )
    showScreen(viewModel)

    composeTestRule
        .onNodeWithTag(LocationFieldTestTags.RETRY_SEARCH)
        .performScrollTo()
        .performClick()
    verify { viewModel.retryPlaceSearch() }
  }

  @Test
  fun dateSectionIsShown() {
    showScreen()

    composeTestRule
        .onNodeWithTag(UploadTextTestTags.SELECTED_DATE)
        .performScrollTo()
        .assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenTextIsInFrench() {
    composeTestRule.setContent { UploadTextScreen(viewModel = viewModel()) }

    composeTestRule
        .onNodeWithTag(UploadTextTestTags.TITLE)
        .assertTextEquals(string(R.string.uploadTextTitle))
    composeTestRule.onNodeWithText(string(R.string.uploadTextTitleLabel)).assertIsDisplayed()
    field(UploadTextTestTags.STORY_TITLE).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText(string(R.string.uploadTextTitlePlaceholder)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadTextTestTags.DESCRIPTION).performScrollTo()
    field(UploadTextTestTags.DESCRIPTION).performClick()
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithText(string(R.string.uploadTextDescriptionPlaceholder))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(UploadTextTestTags.UPLOAD_BUTTON)
        .assertTextEquals(string(R.string.uploadTextUpload))
  }

  @Test
  @Config(qualifiers = "fr")
  fun anErrorPopupUsesTheFrenchMessage() {
    val viewModel =
        viewModel(
            UploadTextUIState(
                common = CommonMediaUIState(errorMsgRes = R.string.uploadTextTitleEmpty)
            )
        )

    showScreen(viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.uploadTextTitleEmpty))
    // A missing French translation would fall back to English on both sides of the assertion above
    assertNotEquals(
        englishString(R.string.uploadTextTitleEmpty),
        string(R.string.uploadTextTitleEmpty),
    )
  }

  @Test
  fun closingTheErrorPopupClearsTheError() {
    val viewModel =
        viewModel(
            UploadTextUIState(
                common = CommonMediaUIState(errorMsgRes = R.string.uploadTextTitleEmpty)
            )
        )
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  fun uploadedEventLeavesTheScreen() {
    var leftTheScreen = false
    val viewModel = viewModel()
    every { viewModel.events } returns flowOf(MediaEvent.Uploaded)

    showScreen(viewModel, onUpload = { leftTheScreen = true })

    composeTestRule.waitForIdle()
    assertTrue(leftTheScreen)
  }

  @Test
  fun previewShowsTheUploadTextScreen() {
    composeTestRule.setContent { UploadTextScreenPreview(viewModel()) }

    composeTestRule
        .onNodeWithTag(UploadTextTestTags.TITLE)
        .assertTextEquals(string(R.string.uploadTextTitle))
    composeTestRule.onNodeWithTag(UploadTextTestTags.UPLOAD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun darkPreviewShowsTheUploadMenu() {
    composeTestRule.setContent { UploadScreenDarkPreview() }

    composeTestRule
        .onNodeWithTag(UploadTestTags.UPLOAD_TEXT_BUTTON)
        .assertTextEquals(string(R.string.uploadChooseText))
  }

  @Test
  fun whileThePeopleLoad_onlyTheTitleAndTheIndicatorShowForWhoIsInvolved() {
    val isLoadingPeople = MutableStateFlow(true)
    val viewModel = viewModel()
    every { viewModel.isLoadingPeople } returns isLoadingPeople
    showScreen(viewModel)

    composeTestRule.onNodeWithText(string(R.string.personInvolvedTitle)).performScrollTo()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.LOADING)
        .performScrollTo()
        .assertIsDisplayed()
    // "No one" could be wrong, and a person can only be added to a loaded circle
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .assertDoesNotExist()
    composeTestRule.onNodeWithText(string(R.string.personInvolvedEmpty)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertDoesNotExist()

    isLoadingPeople.value = false
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.LOADING).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertIsDisplayed()
  }

  @Test
  fun darkPreviewShowsTheUploadTextScreen() {
    composeTestRule.setContent { UploadTextScreenDarkPreview(viewModel()) }

    composeTestRule
        .onNodeWithTag(UploadTextTestTags.TITLE)
        .assertTextEquals(string(R.string.uploadTextTitle))
    composeTestRule.onNodeWithTag(UploadTextTestTags.UPLOAD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun cancelStaysOnTheScreenUntilNavigationRuns() {
    composeTestRule.setContent { UploadTextScreen(viewModel = viewModel()) }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(UploadTextTestTags.TITLE)
        .assertTextEquals(string(R.string.uploadTextTitle))
  }

  // The state has no date yet, so the picker shows the default date of the ViewModel.
  @Test
  fun theDatePickerShowsTheDefaultDateWhenNoneIsPicked() {
    showScreen()
    composeTestRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.YEAR), useUnmergedTree = true)
        .assertTextEquals("${STUB_DEFAULT_DATE.year}")
  }

  private fun viewModel(state: UploadTextUIState = UploadTextUIState()): UploadTextViewModel =
      mockk<UploadTextViewModel>(relaxed = true).stubScreenState(MutableStateFlow(state))

  private fun addPersonViewModel() = stubAddPersonViewModel()

  private fun showScreen(
      viewModel: UploadTextViewModel = viewModel(),
      addPersonViewModel: com.github.se.amber.ui.common.people.AddPersonViewModel =
          addPersonViewModel(),
      onUpload: () -> Unit = {},
      goBack: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      UploadTextScreen(
          viewModel = viewModel,
          addPersonViewModel = addPersonViewModel,
          onUpload = onUpload,
          goBack = goBack,
      )
    }
  }

  private fun field(sectionTag: String) =
      composeTestRule.onNode(
          hasTestTag(DisplayTextFieldTestTags.TEXT) and hasAnyAncestor(hasTestTag(sectionTag)),
          useUnmergedTree = true,
      )
}
