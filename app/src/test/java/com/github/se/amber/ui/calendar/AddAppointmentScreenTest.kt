// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.picker.DatePickerTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/** Tests what [AddAppointmentScreen] shows and what it sends to [AddAppointmentViewModel]. */
@RunWith(RobolectricTestRunner::class)
class AddAppointmentScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val day = LocalDate.of(2026, 11, 21)

  private fun string(id: Int, vararg formatArgs: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *formatArgs)

  @Test
  fun screenShowsTheTitleTheFieldsTheButtonAndCancel() {
    showScreen()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.NOTE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsDisplayed()
  }

  @Test
  fun addButtonIsEnabledOnlyWithATitleAndWhileNotAdding() {
    val state = MutableStateFlow(AddAppointmentUIState())
    val viewModel = viewModel()
    every { viewModel.uiState } returns state
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsNotEnabled()
    state.value = state.value.copy(title = "Dr. Martin")
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsEnabled()
    state.value = state.value.copy(isAdding = true)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun focusedFieldsShowTheirPlaceholderAndTheEmptyTitleMessage() {
    showScreen()

    field(AddAppointmentTestTags.TITLE_FIELD).performClick()
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentTitlePlaceholder))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentErrorTitleEmpty))
        .assertIsDisplayed()
    field(AddAppointmentTestTags.NOTE_FIELD).performClick()
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentNotePlaceholder))
        .assertIsDisplayed()
  }

  @Test
  fun typedTitleIsSentToTheViewModel() {
    val viewModel = viewModel()
    showScreen(viewModel)
    field(AddAppointmentTestTags.TITLE_FIELD).performTextInput("Dr. Martin")
    verify { viewModel.setTitle("Dr. Martin") }
  }

  @Test
  fun typedNoteIsSentToTheViewModel() {
    val viewModel = viewModel()
    showScreen(viewModel)
    field(AddAppointmentTestTags.NOTE_FIELD).performTextInput("Bring the results")
    verify { viewModel.setNote("Bring the results") }
  }

  @Test
  fun addButtonCallsViewModelWithGivenDate() {
    val viewModel = viewModel(AddAppointmentUIState(title = "Dr. Martin"))
    showScreen(viewModel)
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).performClick()
    verify(exactly = 1) { viewModel.addAppointment(day) }
  }

  @Test
  fun cancelGoesBackWithoutAddingTheAppointment() {
    var wentBack = false
    val viewModel = viewModel(AddAppointmentUIState(title = "Dr. Martin"))
    showScreen(viewModel, goBack = { wentBack = true })
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertTrue(wentBack)
    verify(exactly = 0) { viewModel.addAppointment(any()) }
  }

  @Test
  fun onAddEventIsCalledOnlyOnceTheAddedEventArrives() {
    var addEventCalls = 0
    val events = MutableSharedFlow<AddAppointmentEvent>(extraBufferCapacity = 1)
    val viewModel = viewModel()
    every { viewModel.events } returns events
    showScreen(viewModel, onAddEvent = { addEventCalls++ })

    composeTestRule.waitForIdle()
    assertEquals(0, addEventCalls)
    events.tryEmit(AddAppointmentEvent.Added)
    composeTestRule.waitForIdle()
    assertEquals(1, addEventCalls)
  }

  @Test
  fun theAddedEventDoesNotCallGoBack() {
    var wentBack = false
    val events = MutableSharedFlow<AddAppointmentEvent>(extraBufferCapacity = 1)
    val viewModel = viewModel()
    every { viewModel.events } returns events
    showScreen(viewModel, goBack = { wentBack = true })

    composeTestRule.waitForIdle()
    events.tryEmit(AddAppointmentEvent.Added)
    composeTestRule.waitForIdle()
    assertFalse(wentBack)
  }

  @Test
  fun aFailedAddShowsTheErrorAndDoesNotCallOnAddEventNorGoBack() {
    ShadowToast.reset()
    var addEventCalled = false
    var wentBack = false
    val viewModel =
        viewModel(AddAppointmentUIState(errorMsgRes = R.string.addAppointmentErrorPermissionDenied))
    showScreen(viewModel, goBack = { wentBack = true }, onAddEvent = { addEventCalled = true })
    composeTestRule.waitForIdle()
    assertEquals(
        string(R.string.addAppointmentErrorPermissionDenied),
        ShadowToast.getTextOfLatestToast(),
    )
    assertFalse(addEventCalled || wentBack)
  }

  @Test
  fun anErrorIsShownInAToastThenCleared() {
    ShadowToast.reset()
    val viewModel =
        viewModel(AddAppointmentUIState(errorMsgRes = R.string.addAppointmentErrorTitleEmpty))
    showScreen(viewModel)
    composeTestRule.waitForIdle()
    assertEquals(
        string(R.string.addAppointmentErrorTitleEmpty),
        ShadowToast.getTextOfLatestToast(),
    )
    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenTextIsInFrench() {
    showScreen()

    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.TITLE)
        .assertTextEquals(string(R.string.addAppointmentTitle))
    composeTestRule.onNodeWithText(string(R.string.addAppointmentTitleLabel)).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentNoteLabel))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON)
        .assertTextEquals(string(R.string.addAppointmentAddButton))
  }

  @Test
  fun previewShowsTheAddAppointmentScreen() {
    composeTestRule.setContent { AddAppointmentScreenPreview(viewModel()) }
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.NOTE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsDisplayed()
  }

  @Test
  fun timeAndDurationRowsShowTheViewModelValues() {
    showScreen(
        viewModel(
            AddAppointmentUIState(
                startTime = LocalTime.of(9, 45),
                durationMinutes = 90,
            )
        )
    )

    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentTimeValue, 9, 45))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentDurationValue, 1, 30))
        .assertIsDisplayed()
  }

  @Test
  fun confirmingSetTimeUpdatesTheRowAndTheViewModel() {
    val state =
        MutableStateFlow(
            AddAppointmentUIState(startTime = LocalTime.of(0, 0), durationMinutes = 60)
        )
    val viewModel = viewModel(state)
    every { viewModel.setStartTime(any()) } answers
        {
          state.value = state.value.copy(startTime = args[0] as LocalTime)
        }
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TIME_FIELD).performClick()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TIME_DIALOG).assertIsDisplayed()
    selectHourAndMinute(hour = 14, minute = 30)
    dialogDone(AddAppointmentTestTags.TIME_DIALOG).performClick()
    composeTestRule.waitForIdle()

    verify { viewModel.setStartTime(LocalTime.of(14, 30)) }
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentTimeValue, 14, 30))
        .assertIsDisplayed()
  }

  @Test
  fun closingSetTimeDoesNotUpdateTheViewModel() {
    val viewModel = viewModel(AddAppointmentUIState(startTime = LocalTime.of(10, 0)))
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TIME_FIELD).performClick()
    selectHourAndMinute(hour = 14, minute = 30)
    composeTestRule.onNode(hasContentDescription(string(R.string.popupDialogClose))).performClick()
    composeTestRule.waitForIdle()

    verify(exactly = 0) { viewModel.setStartTime(any()) }
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TIME_DIALOG).assertDoesNotExist()
  }

  @Test
  fun confirmingSetDurationUpdatesTheRowAndTheViewModel() {
    val state =
        MutableStateFlow(
            AddAppointmentUIState(startTime = LocalTime.of(10, 0), durationMinutes = 60)
        )
    val viewModel = viewModel(state)
    every { viewModel.setDurationMinutes(any()) } answers
        {
          state.value = state.value.copy(durationMinutes = args[0] as Int)
        }
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_FIELD).performClick()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_DIALOG).assertIsDisplayed()
    selectHourAndMinute(hour = 2, minute = 15)
    dialogDone(AddAppointmentTestTags.DURATION_DIALOG).performClick()
    composeTestRule.waitForIdle()

    verify { viewModel.setDurationMinutes(135) }
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentDurationValue, 2, 15))
        .assertIsDisplayed()
  }

  @Test
  fun closingSetDurationDoesNotUpdateTheViewModel() {
    val viewModel = viewModel(AddAppointmentUIState(durationMinutes = 60))
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_FIELD).performClick()
    selectHourAndMinute(hour = 2, minute = 15)
    composeTestRule.onNode(hasContentDescription(string(R.string.popupDialogClose))).performClick()
    composeTestRule.waitForIdle()

    verify(exactly = 0) { viewModel.setDurationMinutes(any()) }
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_DIALOG).assertDoesNotExist()
  }

  @Test
  fun durationPopupDoneIsDisabledAtZeroHoursAndZeroMinutes() {
    showScreen(viewModel(AddAppointmentUIState(durationMinutes = 0)))

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_FIELD).performClick()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_DIALOG).assertIsDisplayed()
    dialogDone(AddAppointmentTestTags.DURATION_DIALOG).assertIsNotEnabled()
  }

  @Test
  fun durationPopupDoneIsEnabledAtZeroHoursAndNonZeroMinutes() {
    showScreen(viewModel(AddAppointmentUIState(durationMinutes = 0)))

    composeTestRule.onNodeWithTag(AddAppointmentTestTags.DURATION_FIELD).performClick()
    selectHourAndMinute(hour = 0, minute = 15)
    dialogDone(AddAppointmentTestTags.DURATION_DIALOG).assertIsEnabled()
  }

  private fun viewModel(
      state: AddAppointmentUIState = AddAppointmentUIState()
  ): AddAppointmentViewModel = viewModel(MutableStateFlow(state))

  private fun viewModel(state: MutableStateFlow<AddAppointmentUIState>): AddAppointmentViewModel {
    val viewModel = mockk<AddAppointmentViewModel>(relaxed = true)
    every { viewModel.uiState } returns state
    every { viewModel.events } returns emptyFlow()
    return viewModel
  }

  private fun selectHourAndMinute(hour: Int, minute: Int) {
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.HOUR)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(hour)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(hour)).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.MINUTE)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(minute)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(minute)).performClick()
    composeTestRule.waitForIdle()
  }

  private fun dialogDone(dialogTag: String) =
      composeTestRule.onNode(
          hasText(string(R.string.datePickerDone)) and hasAnyAncestor(hasTestTag(dialogTag))
      )

  private fun showScreen(
      viewModel: AddAppointmentViewModel = viewModel(),
      goBack: () -> Unit = {},
      onAddEvent: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AddAppointmentScreen(
          viewModel = viewModel,
          date = day,
          goBack = goBack,
          onAddEvent = onAddEvent,
      )
    }
  }

  private fun field(sectionTag: String) =
      composeTestRule.onNode(
          hasTestTag(DisplayTextFieldTestTags.TEXT) and hasAnyAncestor(hasTestTag(sectionTag)),
          useUnmergedTree = true,
      )
}
