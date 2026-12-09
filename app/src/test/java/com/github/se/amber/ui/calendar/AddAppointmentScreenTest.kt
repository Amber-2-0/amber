// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags
import com.github.se.amber.ui.calendar.reminder.AppointmentRemindersTestTags
import com.github.se.amber.ui.calendar.reminder.ReminderStep
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableListTestTags
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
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

/** Tests what [AddAppointmentScreen] shows and what it sends to [AddAppointmentViewModel]. */
@RunWith(RobolectricTestRunner::class)
class AddAppointmentScreenTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val day = LocalDate.of(2026, 11, 21)

  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  @Test
  fun screenShowsTheTitleTheFieldsTheButtonAndCancel() {
    showScreen()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.NOTE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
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

  // ---------- Reminders ----------

  @Test
  fun theRemindersAreShownAndTheirClicksSentToTheViewModel() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                reminders = AppointmentRemindersUIState(minutesBefore = listOf(1440, 60))
            )
        )
    showScreen(viewModel)
    composeTestRule
        .onNodeWithTag(DisplayCaregiverRemovableListTestTags.remove(1))
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON)
        .performScrollTo()
        .performClick()
    verify(exactly = 1) { viewModel.removeReminder(60) }
    verify(exactly = 1) { viewModel.openReminderDraft() }
  }

  @Test
  fun theAddReminderButtonIsDisabledWhenTheListIsFull() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                reminders = AppointmentRemindersUIState(minutesBefore = listOf(1, 2, 3, 4, 5))
            )
        )
    showScreen(viewModel)
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun thePopupIsShownOnlyWithADraft() {
    showScreen()
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun thePopupSendsItsClicksToTheViewModel() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                reminders =
                    AppointmentRemindersUIState(minutesBefore = listOf(1440), draftMinutes = 1440)
            )
        )
    showScreen(viewModel)
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.DIALOG).assertIsDisplayed()
    // The draft is already in the list, so it can't be added.
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.ALREADY_ADDED).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AppointmentReminderTestTags.increase(ReminderStep.HOURS))
        .performClick()
    composeTestRule
        .onNodeWithTag(AppointmentReminderTestTags.decrease(ReminderStep.DAYS))
        .performClick()
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.CANCEL_BUTTON).performClick()
    verify(exactly = 1) { viewModel.increaseReminderDraft(ReminderStep.HOURS) }
    verify(exactly = 1) { viewModel.decreaseReminderDraft(ReminderStep.DAYS) }
    verify(exactly = 1) { viewModel.dismissReminderDraft() }
  }

  @Test
  fun thePopupConfirmsANewDraft() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                reminders =
                    AppointmentRemindersUIState(minutesBefore = listOf(1440), draftMinutes = 60)
            )
        )
    showScreen(viewModel)
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.ALREADY_ADDED).assertDoesNotExist()
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.CONFIRM_BUTTON).performClick()
    verify(exactly = 1) { viewModel.confirmReminderDraft() }
  }

  @Test
  fun thePopupSendsItsClicksToTheCurrentViewModel() {
    val withDraft =
        AddAppointmentUIState(
            reminders = AppointmentRemindersUIState(minutesBefore = emptyList(), draftMinutes = 60)
        )
    val first = viewModel(withDraft)
    val second = viewModel(withDraft)
    var current by mutableStateOf(first)
    composeTestRule.setContent { AddAppointmentScreen(viewModel = current, date = day) }
    composeTestRule.runOnIdle { current = second }
    composeTestRule
        .onNodeWithTag(AppointmentReminderTestTags.increase(ReminderStep.HOURS))
        .performClick()
    composeTestRule
        .onNodeWithTag(AppointmentReminderTestTags.decrease(ReminderStep.HOURS))
        .performClick()
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.CONFIRM_BUTTON).performClick()
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.CANCEL_BUTTON).performClick()
    verify(exactly = 1) { second.increaseReminderDraft(ReminderStep.HOURS) }
    verify(exactly = 1) { second.decreaseReminderDraft(ReminderStep.HOURS) }
    verify(exactly = 1) { second.confirmReminderDraft() }
    verify(exactly = 1) { second.dismissReminderDraft() }
    verify(exactly = 0) { first.increaseReminderDraft(any()) }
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
    var addEventCalled = false
    var wentBack = false
    val viewModel =
        viewModel(AddAppointmentUIState(errorMsgRes = R.string.addAppointmentErrorPermissionDenied))
    showScreen(viewModel, goBack = { wentBack = true }, onAddEvent = { addEventCalled = true })

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.addAppointmentErrorPermissionDenied))
    assertFalse(addEventCalled || wentBack)
  }

  @Test
  fun anErrorIsShownInAPopup() {
    val viewModel =
        viewModel(AddAppointmentUIState(errorMsgRes = R.string.addAppointmentErrorTitleEmpty))
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.addAppointmentErrorTitleEmpty))
  }

  @Test
  fun closingTheErrorPopupClearsTheError() {
    val viewModel =
        viewModel(AddAppointmentUIState(errorMsgRes = R.string.addAppointmentErrorTitleEmpty))
    showScreen(viewModel)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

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
    composeTestRule.onNodeWithText(string(R.string.addAppointmentNoteLabel)).assertIsDisplayed()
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

  private fun viewModel(
      state: AddAppointmentUIState = AddAppointmentUIState()
  ): AddAppointmentViewModel {
    val viewModel = mockk<AddAppointmentViewModel>(relaxed = true)
    every { viewModel.uiState } returns MutableStateFlow(state)
    every { viewModel.events } returns emptyFlow()
    return viewModel
  }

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
