// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import android.app.Application
import android.content.Context
import android.provider.Settings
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
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags
import com.github.se.amber.ui.calendar.reminder.AppointmentRemindersTestTags
import com.github.se.amber.ui.calendar.reminder.ReminderStep
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableListTestTags
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags
import com.github.se.amber.ui.common.location.LocationFieldTestTags
import com.github.se.amber.ui.common.location.LocationUIState
import com.github.se.amber.ui.common.people.AddPersonDialogTestTags
import com.github.se.amber.ui.common.people.DisplayWhoIsInvolvedTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.asString
import com.github.se.amber.ui.utils.picker.DateField
import com.github.se.amber.ui.utils.picker.DatePickerTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
    showScreen(
        viewModel(AddAppointmentUIState(startTime = LocalTime.of(9, 45), durationMinutes = 90))
    )
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE_FIELD).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.addAppointmentTimeLabel)).assertIsDisplayed()
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.HOUR).assertTextEquals("09")
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.MINUTE).assertTextEquals("45")
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentDurationLabel))
        .performScrollTo()
        .assertIsDisplayed()
    boxValue(AddAppointmentTestTags.DURATION_FIELD, DatePickerTestTags.HOUR).assertTextEquals("01")
    boxValue(AddAppointmentTestTags.DURATION_FIELD, DatePickerTestTags.MINUTE)
        .assertTextEquals("30")
    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.NOTE_FIELD)
        .performScrollTo()
        .assertIsDisplayed()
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
  fun withoutTheNotificationPermissionTheScreenSaysSoAndOpensTheSettings() {
    showScreen()
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.NOTIFICATIONS_OFF)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.OPEN_SETTINGS_BUTTON)
        .performScrollTo()
        .performClick()
    val app = ApplicationProvider.getApplicationContext<Application>()
    val intent = shadowOf(app).nextStartedActivity
    assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
    assertEquals(app.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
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
  fun thePopupOpensAndClosesWithARealViewModelAndAddsTheReminder() {
    // No user is signed in, so the ViewModel loads no saved places and needs no data.
    val authRepo = mockk<AuthRepository> { every { currentUser } returns null }
    val viewModel =
        AddAppointmentViewModel(
            appointmentRepo = mockk(relaxed = true),
            authRepo = authRepo,
            profileRepo = mockk(relaxed = true),
            activeCircleRepo = mockk(relaxed = true),
            careCircleRepo = mockk(relaxed = true),
            placeRepo = { _, _ -> Result.success(emptyList()) },
        )
    showScreen(viewModel)
    val dialog = composeTestRule.onNodeWithTag(AppointmentReminderTestTags.DIALOG)
    val addButton = composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON)
    dialog.assertDoesNotExist()

    addButton.performScrollTo().performClick()
    dialog.assertIsDisplayed()
    composeTestRule.onNodeWithTag(AppointmentReminderTestTags.CANCEL_BUTTON).performClick()
    dialog.assertDoesNotExist()

    addButton.performScrollTo().performClick()
    // One hour more than the default, which is already in the list.
    composeTestRule
        .onNodeWithTag(AppointmentReminderTestTags.increase(ReminderStep.HOURS))
        .performClick()
    composeTestRule
        .onNodeWithTag(AppointmentReminderTestTags.CONFIRM_BUTTON)
        .assertIsEnabled()
        .performClick()
    dialog.assertDoesNotExist()

    assertEquals(
        listOf(MINUTES_PER_DAY + MINUTES_PER_HOUR, MINUTES_PER_DAY),
        viewModel.uiState.value.reminders.minutesBefore,
    )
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

  // ---------- Repeat ----------

  @Test
  fun theSwitchTurnsTheRepeatOn() {
    val viewModel = viewModel()
    showScreen(viewModel)
    composeTestRule
        .onNodeWithTag(AppointmentRepeatTestTags.RECURRENT_SWITCH)
        .performScrollTo()
        .performClick()
    verify(exactly = 1) { viewModel.setRecurrent(true, day) }
  }

  @Test
  fun theRepeatChoicesAreSentToTheViewModel() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(repeat = AppointmentRepeatUIState(isRecurrent = true, every = 2))
        )
    showScreen(viewModel)
    composeTestRule
        .onNodeWithTag(AppointmentRepeatTestTags.unitChip(RecurrenceUnit.MONTH))
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(AppointmentRepeatTestTags.INCREASE_EVERY)
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(AppointmentRepeatTestTags.DECREASE_EVERY)
        .performScrollTo()
        .performClick()
    verify(exactly = 1) { viewModel.setRecurrenceUnit(RecurrenceUnit.MONTH) }
    verify(exactly = 1) { viewModel.increaseRecurrenceEvery() }
    verify(exactly = 1) { viewModel.decreaseRecurrenceEvery() }
    // The "No end date" switch is sent with the calendar day, for the default end
    composeTestRule
        .onNodeWithTag(AppointmentRepeatTestTags.NO_END_SWITCH)
        .performScrollTo()
        .performClick()
    verify(exactly = 1) { viewModel.setNoEndDate(false, day) }
  }

  @Test
  fun aDayPickedForTheEndDateIsSentToTheViewModel() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                repeat = AppointmentRepeatUIState(isRecurrent = true, untilDate = day)
            )
        )
    showScreen(viewModel)
    // The picker starts on the calendar day, the 21st, so the fifth day offered is the 25th
    selectIndex(AppointmentRepeatTestTags.UNTIL_PICKER, DateField.DAY.name, index = 4)
    verify(exactly = 1) { viewModel.setUntilDate(day.withDayOfMonth(25)) }
  }

  @Test
  fun theSummaryStartsOnTheCalendarDayWhenAdding() {
    showScreen(
        viewModel(AddAppointmentUIState(repeat = AppointmentRepeatUIState(isRecurrent = true)))
    )
    assertSummaryStartsOn(day)
  }

  /** Checks the repeat summary of a weekly series with no end starts on [firstDay]. */
  private fun assertSummaryStartsOn(firstDay: LocalDate) {
    val resources = ApplicationProvider.getApplicationContext<Context>().resources
    val locale = resources.configuration.locales[0]
    composeTestRule
        .onNodeWithTag(AppointmentRepeatTestTags.SUMMARY)
        .assertTextEquals(
            resources.getString(
                R.string.addAppointmentRepeatSummaryNoEnd,
                recurrenceRhythm(RecurrenceUnit.WEEK, 1).asString(resources),
                dayMonthYearText(firstDay, locale),
            )
        )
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
  fun aSuccessfulAddShowsTheSuccessToast() {
    ShadowToast.reset()
    val events = MutableSharedFlow<AddAppointmentEvent>(extraBufferCapacity = 1)
    val viewModel = viewModel()
    every { viewModel.events } returns events
    showScreen(viewModel)

    composeTestRule.waitForIdle()
    events.tryEmit(AddAppointmentEvent.Added)
    composeTestRule.waitForIdle()
    assertEquals(string(R.string.addAppointmentSuccess), ShadowToast.getTextOfLatestToast())
  }

  @Test
  @Config(qualifiers = "fr")
  fun aSuccessfulAddShowsTheFrenchSuccessToast() {
    ShadowToast.reset()
    val events = MutableSharedFlow<AddAppointmentEvent>(extraBufferCapacity = 1)
    val viewModel = viewModel()
    every { viewModel.events } returns events
    showScreen(viewModel)

    composeTestRule.waitForIdle()
    events.tryEmit(AddAppointmentEvent.Added)
    composeTestRule.waitForIdle()
    assertEquals(string(R.string.addAppointmentSuccess), ShadowToast.getTextOfLatestToast())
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
        viewModel(AddAppointmentUIState(errorMsgRes = R.string.appointmentErrorPermissionDenied))
    showScreen(viewModel, goBack = { wentBack = true }, onAddEvent = { addEventCalled = true })

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.appointmentErrorPermissionDenied))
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
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentNoteLabel))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON)
        .assertTextEquals(string(R.string.addAppointmentAddButton))
  }

  @Test
  fun locationSectionIsShownAndTheTypedAddressIsSentToTheViewModel() {
    val viewModel = viewModel()
    showScreen(viewModel)
    composeTestRule
        .onNodeWithTag(LocationFieldTestTags.SECTION)
        .performScrollTo()
        .assertIsDisplayed()
    field(LocationFieldTestTags.SEARCH_FIELD).performScrollTo().performTextInput("Lausanne")
    verify { viewModel.setPlaceQuery("Lausanne") }
  }

  @Test
  fun tappingASavedPlacePicksItById() {
    val viewModel = viewModel(AddAppointmentUIState(savedPlaceNamesById = mapOf("home" to "Home")))
    showScreen(viewModel)
    composeTestRule
        .onNodeWithTag(LocationFieldTestTags.SAVED_PLACE)
        .performScrollTo()
        .assertTextEquals("Home")
        .performClick()
    verify(exactly = 1) { viewModel.selectPlace("home") }
  }

  @Test
  fun addButtonIsDisabledWhileATypedPlaceIsNotPicked() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                title = "Dr. Martin",
                location = LocationUIState(query = "Lausanne", pickedPlace = null),
            )
        )
    showScreen(viewModel)
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsNotEnabled()
  }

  @Test
  fun searchProblemsSayTheAppointmentCanBeAddedWithoutAPlace() {
    val state =
        MutableStateFlow(
            AddAppointmentUIState(
                location = LocationUIState(query = "Grandma's house", searchFailed = true)
            )
        )
    val viewModel = viewModel()
    every { viewModel.uiState } returns state
    showScreen(viewModel)

    composeTestRule
        .onNodeWithTag(LocationFieldTestTags.SEARCH_FAILED)
        .assertTextEquals(string(R.string.addAppointmentLocationSearchFailed))
    state.value = state.value.copy(location = state.value.location.copy(searchFailed = false))
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(LocationFieldTestTags.NO_RESULT)
        .assertTextEquals(string(R.string.addAppointmentLocationNoPlaceFound))
    Espresso.pressBack()
    composeTestRule
        .onNodeWithTag(DisplayTextFieldTestTags.ERROR_MESSAGE)
        .assertTextEquals(string(R.string.addAppointmentLocationNoPlaceFound))
  }

  @Test
  fun previewShowsTheAddAppointmentScreen() {
    composeTestRule.setContent { AddAppointmentScreenPreview(viewModel()) }
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.TITLE_FIELD).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.NOTE_FIELD)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddAppointmentTestTags.ADD_BUTTON).assertIsDisplayed()
  }

  // ---------- Attendees ----------

  @Test
  fun attendeesPickerShowsMemberChipsWithoutAddPersonChipOrDialog() {
    showScreen(
        viewModel(
            AddAppointmentUIState(
                attendeeOptions =
                    mapOf(
                        "user1" to UiText.Dynamic("Marie"),
                        "user2" to UiText.Dynamic("Ada"),
                    ),
                selectedAttendeeIds = setOf("user1"),
            )
        )
    )
    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.ATTENDEES)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.addAppointmentAttendeesTitle))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("user1"))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("user2"))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertDoesNotExist()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun tappingAnAttendeeSendsToggleToTheViewModel() {
    val viewModel =
        viewModel(
            AddAppointmentUIState(
                attendeeOptions = mapOf("user1" to UiText.Dynamic("Marie")),
                selectedAttendeeIds = setOf("user1"),
            )
        )
    showScreen(viewModel)
    composeTestRule
        .onNodeWithTag(AddAppointmentTestTags.ATTENDEES)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("user1"))
        .performClick()
    verify { viewModel.toggleAttendee("user1") }
  }

  @Test
  fun choosingATimeSendsEachChangeToTheViewModel() {
    val state = MutableStateFlow(AddAppointmentUIState(startTime = LocalTime.of(0, 0)))
    val viewModel = viewModel(state)
    every { viewModel.setStartTime(any(), any()) } answers
        {
          state.update { it.copy(startTime = LocalTime.of(firstArg(), secondArg())) }
        }
    showScreen(viewModel)

    selectIndex(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.HOUR, index = 14)
    verify { viewModel.setStartTime(14, 0) }
    selectIndex(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.MINUTE, index = 30)
    verify { viewModel.setStartTime(14, 30) }
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.HOUR).assertTextEquals("14")
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.MINUTE).assertTextEquals("30")
  }

  @Test
  fun theTimeShownIsAlwaysTheViewModelTime() {
    val state = MutableStateFlow(AddAppointmentUIState(startTime = LocalTime.of(0, 0)))
    val viewModel = viewModel(state)
    showScreen(viewModel)

    selectIndex(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.HOUR, index = 14)
    verify { viewModel.setStartTime(14, 0) }
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.HOUR).assertTextEquals("00")

    state.update { it.copy(startTime = LocalTime.of(8, 15)) }
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.HOUR).assertTextEquals("08")
    boxValue(AddAppointmentTestTags.TIME_FIELD, DatePickerTestTags.MINUTE).assertTextEquals("15")
  }

  @Test
  fun choosingADurationSendsEachChangeToTheViewModel() {
    val state = MutableStateFlow(AddAppointmentUIState(durationMinutes = 60))
    val viewModel = viewModel(state)
    every { viewModel.setDuration(any(), any()) } answers
        {
          state.update { it.copy(durationMinutes = firstArg<Int>() * 60 + secondArg<Int>()) }
        }
    showScreen(viewModel)

    selectIndex(AddAppointmentTestTags.DURATION_FIELD, DatePickerTestTags.HOUR, index = 2)
    verify { viewModel.setDuration(2, 0) }
    selectIndex(AddAppointmentTestTags.DURATION_FIELD, DatePickerTestTags.MINUTE, index = 15)
    verify { viewModel.setDuration(2, 15) }
    boxValue(AddAppointmentTestTags.DURATION_FIELD, DatePickerTestTags.HOUR).assertTextEquals("02")
    boxValue(AddAppointmentTestTags.DURATION_FIELD, DatePickerTestTags.MINUTE)
        .assertTextEquals("15")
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

  /** Opens the [tagSuffix] box of the picker in [sectionTag] and picks the row at [index]. */
  private fun selectIndex(sectionTag: String, tagSuffix: String, index: Int) {
    composeTestRule
        .onNode(
            hasTestTag(DatePickerTestTags.box(tagSuffix)) and hasAnyAncestor(hasTestTag(sectionTag))
        )
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(index)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(index)).performClick()
    composeTestRule.waitForIdle()
  }

  private fun boxValue(sectionTag: String, tagSuffix: String) =
      composeTestRule.onNode(
          hasTestTag(DatePickerTestTags.boxValue(tagSuffix)) and
              hasAnyAncestor(hasTestTag(sectionTag)),
          useUnmergedTree = true,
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
