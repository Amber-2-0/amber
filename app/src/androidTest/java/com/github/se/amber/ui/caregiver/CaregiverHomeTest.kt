// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.calendar.CalendarTestTags
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CaregiverHomeScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private lateinit var viewModel: CaregiverHomeViewModel
  private lateinit var uiStateFlow: MutableStateFlow<CaregiverHomeUIState>

  private val caregiver =
      UserProfile(uid = "cg1", role = Role.CAREGIVER, circleIds = listOf("circle1"))
  private val patient =
      UserProfile(uid = "p1", role = Role.PATIENT, person = Person(firstName = "Arthur"))
  private val circle = CareCircle(id = "circle1", patientId = "p1")

  @Before
  fun setUp() {
    uiStateFlow =
        MutableStateFlow(
            CaregiverHomeUIState(
                caregiver = caregiver,
                careCircle = circle,
                patient = patient,
                isLoadingCircle = false,
            )
        )

    viewModel = mockk(relaxed = true)

    every { viewModel.uiState } returns uiStateFlow
    // The calendar of the screen reads the signed-in user: without this, it would use Firebase.
    // A signed-out user makes it stop there, before it uses any other repository.
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns
        mockk<AuthRepository> { every { currentUser } returns null }
  }

  @After
  fun tearDown() {
    unmockkObject(AuthRepositoryProvider)
  }

  private fun setScreen() {
    composeTestRule.setContent { CaregiverHomeScreen(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  @Test
  fun addButtonOfADayPopup_callsOnAddAppointmentClickWithThatDay() {
    var added: LocalDate? = null
    composeTestRule.setContent {
      CaregiverHomeScreen(viewModel = viewModel, onAddAppointmentClick = { added = it })
    }
    // The calendar starts on the current month, and every month has a 1st.
    composeTestRule.onNodeWithTag(CalendarTestTags.day(1)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).performClick()
    assertEquals(LocalDate.now().withDayOfMonth(1), added)
  }

  @Test
  fun addButtonOfADayPopup_withTheDefaultCallback_closesThePopup() {
    setScreen()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(1)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun title_isDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun welcomeText_isDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT).assertIsDisplayed()
  }

  @Test
  fun welcomeText_showsNoPatientMessage_whenPatientUidIsBlank() {
    uiStateFlow.value =
        uiStateFlow.value.copy(
            careCircle = circle.copy(patientId = ""),
            patient = UserProfile(),
        )
    setScreen()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomeNoPatient))
  }

  @Test
  fun welcomeText_showsPatientFirstName() {
    setScreen()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomePatient, "Arthur"))
  }

  @Test
  fun noCareCircle_showsTheMessageAndTheButtons_whichCallTheirCallbacks() {
    uiStateFlow.value =
        CaregiverHomeUIState(caregiver = caregiver, hasNoCircle = true, isLoadingCircle = false)
    var created = 0
    var entered = 0
    composeTestRule.setContent {
      CaregiverHomeScreen(
          viewModel = viewModel,
          onCreateCareCircleClick = { created++ },
          onEnterInvitationClick = { entered++ },
      )
    }

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomeNoCareCircle))
    composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).assertDoesNotExist()

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, created)
    assertEquals(0, entered)

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, created)
    assertEquals(1, entered)
  }

  @Test
  fun circleNotLoaded_showsOnlyTheIndicator_thenTheCalendar() {
    uiStateFlow.value = CaregiverHomeUIState(caregiver = caregiver)
    setScreen()

    // Before the care circle loads, nothing that depends on it shows: no welcome, no calendar.
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON)
        .assertDoesNotExist()

    // The care circle has loaded with a patient, but the patient's profile has not: the welcome
    // text must stay empty, without flashing the no-patient message.
    uiStateFlow.value =
        uiStateFlow.value.copy(
            careCircle = circle,
            patient = UserProfile(),
            isLoadingCircle = false,
        )
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT).assertTextEquals("")
    composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).assertIsDisplayed()
  }

  @Test
  fun bottomNavigationMenu_isDisplayed() {
    setScreen()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun errorPopup_isDisplayed_whenErrorMsgIsSet() {
    uiStateFlow.value = uiStateFlow.value.copy(errorMsgRes = R.string.caregiverHomeErrorNoProfile)
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(context.getString(R.string.caregiverHomeErrorNoProfile))
  }

  @Test
  fun errorPopup_whenDismissed_clearErrorMsgIsCalled() {
    uiStateFlow.value = uiStateFlow.value.copy(errorMsgRes = R.string.caregiverHomeErrorNoProfile)
    setScreen()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify { viewModel.clearErrorMsg() }
  }

  @Test
  fun errorPopup_isNotDisplayed_whenNoErrorMsg() {
    setScreen()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  /** Font size of the month title of the calendar, as it is drawn. */
  private fun monthTitleFontSize(): TextUnit = fontSizeOf(CalendarTestTags.MONTH_TITLE)

  /** Font size of the text tagged [tag], as it is drawn. */
  private fun fontSizeOf(tag: String): TextUnit {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(tag)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style.fontSize
  }

  // The test renders the screen once, then checks that the calendar is displayed with the sizes of
  // the caregiver.
  @Test
  fun displaysTheCalendar() {
    setScreen()
    composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON)
        .assertDoesNotExist()
    assertEquals(Typography().titleLarge.fontSize, monthTitleFontSize())
  }

  // The test renders the screen once, then checks the title above the calendar: it says what the
  // calendar is for and is smaller than the title of the screen.
  @Test
  fun displaysTheCalendarTitleAboveTheCalendar() {
    setScreen()
    val title = composeTestRule.onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
    title.assertIsDisplayed().assertTextEquals(context.getString(R.string.calendarTitle))
    assertEquals(
        Typography().titleLarge.fontSize,
        fontSizeOf(CaregiverHomeTestTags.CALENDAR_TITLE),
    )
    val calendar = composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).getBoundsInRoot()
    assertTrue(title.getBoundsInRoot().bottom <= calendar.top)
  }

  @Test
  fun calendarTitleShowsTheCircleName() {
    uiStateFlow.value = uiStateFlow.value.copy(careCircle = circle.copy(name = "Family"))
    setScreen()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals(context.getString(R.string.caregiverHomeCalendarTitle, "Family"))
  }

  // The test renders the screen once, then checks the hint under the calendar: it explains the
  // circles and says that a day can be used to add an appointment.
  @Test
  fun displaysTheCalendarHintUnderTheCalendar() {
    setScreen()
    val hint = composeTestRule.onNodeWithTag(CaregiverHomeTestTags.CALENDAR_HINT)
    hint.assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.calendarHintCircle))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.calendarHintClickCaregiver))
        .assertIsDisplayed()
    val calendar = composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).getBoundsInRoot()
    assertTrue(hint.getBoundsInRoot().top >= calendar.bottom)
  }
}
