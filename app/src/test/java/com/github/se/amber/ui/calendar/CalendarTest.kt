// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.amber.R
import com.github.se.amber.data.appointment.FakeAppointmentRepository
import com.github.se.amber.data.appointment.FakeUserAppointmentsObserver
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.ui.calendar.CalendarTestTags.CALENDAR
import com.github.se.amber.ui.calendar.CalendarTestTags.MONTH_TITLE
import com.github.se.amber.ui.calendar.CalendarTestTags.NEXT_MONTH_BUTTON
import com.github.se.amber.ui.calendar.CalendarTestTags.NEXT_MONTH_ICON
import com.github.se.amber.ui.calendar.CalendarTestTags.PREVIOUS_MONTH_BUTTON
import com.github.se.amber.ui.calendar.CalendarTestTags.PREVIOUS_MONTH_ICON
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS_PATIENT
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [Calendar]: the box, the month navigation, the weekdays, the days and the circles of the
 * days that have an appointment, the popup a click on a day opens, and the details a click on an
 * appointment of that popup opens.
 */
@RunWith(RobolectricTestRunner::class)
class CalendarTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  // November has 30 days, October and December have 31.
  private val november = YearMonth.of(2026, 11)

  // A fake observer: the default one would use the Firebase repositories.
  private fun viewModelWithoutAppointments(month: YearMonth = november) =
      CalendarViewModel(
          initialMonth = month,
          appointmentsObserver =
              FakeUserAppointmentsObserver { flowOf(Result.success(emptyList())) },
      )

  /**
   * Puts a ViewModel with a fake observer in the activity, so that `viewModel()`, the default of
   * [Calendar], gives it back instead of creating one that uses the Firebase repositories.
   */
  private fun storeFakeViewModelInTheActivity() {
    val factory = viewModelFactory { initializer { viewModelWithoutAppointments(YearMonth.now()) } }
    ViewModelProvider(composeTestRule.activity, factory)[CalendarViewModel::class.java]
    storeFakeDayAppointmentsViewModelInTheActivity()
  }

  /**
   * Puts a mock [DayAppointmentsViewModel] in the activity, so that the popup of a day, which gets
   * its ViewModel with `viewModel()`, doesn't use the Firebase repositories.
   *
   * The mock holds [dayAppointments] as loaded, so the popup lists them however the ViewModel loads
   * them.
   *
   * @param dayAppointments what the popup of any day lists.
   */
  private fun storeFakeDayAppointmentsViewModelInTheActivity(
      dayAppointments: List<Appointment> = emptyList()
  ) {
    val state =
        DayAppointmentsUIState(
            appointments = dayAppointments.map { dayAppointmentItem(it) },
            isLoading = false,
        )
    val factory = viewModelFactory { initializer { mockDayAppointmentsViewModel(state) } }
    ViewModelProvider(composeTestRule.activity, factory)[DayAppointmentsViewModel::class.java]
  }

  /**
   * A details ViewModel on mocked repositories, so that showing an appointment never reaches the
   * app's real ones.
   */
  private fun detailsViewModel(): AppointmentDetailsViewModel {
    val signedIn = SignedInCircle()
    return AppointmentDetailsViewModel(
        authRepo = { signedIn.authRepo },
        profileRepo = { signedIn.profileRepo },
        activeCircleRepo = { signedIn.activeCircleRepo },
    )
  }

  private fun launch(
      onAddAppointmentClick: (LocalDate) -> Unit = {},
      isPatient: Boolean = true,
      dayAppointments: List<Appointment> = emptyList(),
      appointmentDetailsViewModel: AppointmentDetailsViewModel = detailsViewModel(),
  ) {
    // Created here, not in setContent: a ViewModel must not be constructed in a composable.
    val viewModel = viewModelWithoutAppointments()
    storeFakeDayAppointmentsViewModelInTheActivity(dayAppointments)
    composeTestRule.setContent {
      AmberAppTheme {
        Calendar(
            onAddAppointmentClick = onAddAppointmentClick,
            isPatient = isPatient,
            viewModel = viewModel,
            appointmentDetailsViewModel = appointmentDetailsViewModel,
        )
      }
    }
  }

  // An appointment listed by the popup of any day, at 10:00 UTC on 12 November 2026.
  private val dentist =
      Appointment(
          id = "dentist",
          title = "Dentist",
          startAt = november.atDay(12).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
      )

  /** Opens the popup of the 12th, then the details of its first appointment. */
  private fun openTheDetailsOfTheFirstAppointment() {
    composeTestRule.onNodeWithTag(CalendarTestTags.day(12)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).performClick()
  }

  /** The text shown by the node tagged [tag], to compare it without writing its exact value. */
  private fun textOf(tag: String = MONTH_TITLE): String =
      composeTestRule
          .onNodeWithTag(tag)
          .fetchSemanticsNode()
          .config[SemanticsProperties.Text]
          .joinToString { it.text }

  /** The text of the month title, to see that it changes without depending on its exact value. */
  private fun monthTitle(): String = textOf(MONTH_TITLE)

  // The display checks of the calendar are grouped in one test, to launch the screen only once.
  @Test
  fun displaysTheCalendar() {
    launch()
    composeTestRule.onNodeWithTag(CALENDAR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(MONTH_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PREVIOUS_MONTH_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).assertIsDisplayed()
    for (index in 0 until 7) {
      composeTestRule.onNodeWithTag(CalendarTestTags.weekday(index)).assertIsDisplayed()
    }
    composeTestRule.onNodeWithTag(CalendarTestTags.DIVIDER).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(30)).assertIsDisplayed()
  }

  @Test
  fun nextArrowShowsTheNextMonth() {
    launch()
    // The 31st only exists in December and not in november.
    composeTestRule.onNodeWithTag(CalendarTestTags.day(31)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).performClick()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(31)).assertIsDisplayed()
  }

  @Test
  fun previousArrowShowsThePreviousMonth() {
    launch()
    // The 31st only exists in October and not in november.
    composeTestRule.onNodeWithTag(CalendarTestTags.day(31)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(PREVIOUS_MONTH_BUTTON).performClick()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(31)).assertIsDisplayed()
  }

  // The popup gives back the day it was opened on through its add button.
  @Test
  fun clickingAfterChangingMonthOpensThePopupOfThatMonth() {
    var added: LocalDate? = null
    launch(onAddAppointmentClick = { added = it }, isPatient = false)
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).performClick()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(5)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).performClick()
    assertEquals(LocalDate.of(2026, 12, 5), added)
  }

  // ---------- the popup of a day ----------

  // What a click shows is checked in one test, to launch the calendar only once.
  @Test
  fun clickingADayOpensItsPopupWithoutAddButtonForAPatient() {
    launch(isPatient = true)
    composeTestRule.onNodeWithTag(CalendarTestTags.day(12)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).assertDoesNotExist()
    // The details only open once an appointment is clicked.
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun closingThePopupHidesIt() {
    launch()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(12)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.CLOSE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.DIALOG).assertDoesNotExist()
  }

  // What the add button does is checked in one test, to launch the calendar only once.
  @Test
  fun addButtonOfACaregiverGivesTheDayOfThePopupAndClosesIt() {
    var added: LocalDate? = null
    launch(onAddAppointmentClick = { added = it }, isPatient = false)
    composeTestRule.onNodeWithTag(CalendarTestTags.day(12)).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).performClick()
    assertEquals(LocalDate.of(2026, 11, 12), added)
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.DIALOG).assertDoesNotExist()
  }

  // The title and the arrows of the header are grouped in one test, to launch the header only once.
  @Test
  fun headerShowsTheTitleOfTheGivenLocaleAndTranslatedButtonDescriptions() {
    composeTestRule.setContent {
      AmberAppTheme { CalendarHeader(month = november, locale = Locale.US) }
    }
    composeTestRule.onNodeWithTag(MONTH_TITLE).assertTextEquals("November 2026")
    composeTestRule
        .onNodeWithTag(PREVIOUS_MONTH_BUTTON)
        .assertContentDescriptionEquals(
            composeTestRule.activity.getString(R.string.calendarPreviousMonth)
        )
    composeTestRule
        .onNodeWithTag(NEXT_MONTH_BUTTON)
        .assertContentDescriptionEquals(
            composeTestRule.activity.getString(R.string.calendarNextMonth)
        )
  }

  // The language comes from the app configuration, not from a Locale given to the header.
  @Test
  @Config(qualifiers = "fr")
  fun calendarFollowsTheAppLanguage() {
    launch()
    composeTestRule.onNodeWithTag(MONTH_TITLE).assertTextEquals("Novembre 2026")
  }

  @Test
  fun frenchHeaderTitleStartsWithACapitalizedMonthName() {
    composeTestRule.setContent {
      AmberAppTheme { CalendarHeader(month = november, locale = Locale.FRANCE) }
    }
    composeTestRule.onNodeWithTag(MONTH_TITLE).assertTextEquals("Novembre 2026")
  }

  @Test
  fun weekdaysStartOnSundayForUsLocale() {
    composeTestRule.setContent { AmberAppTheme { CalendarWeekdays(locale = Locale.US) } }
    composeTestRule.onNodeWithTag(CalendarTestTags.weekday(0)).assertTextEquals("Sun")
  }

  @Test
  fun headerButtonsRunTheirCallbacks() {
    var previousClicks = 0
    var nextClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        CalendarHeader(
            month = november,
            locale = Locale.US,
            onPreviousMonth = { previousClicks++ },
            onNextMonth = { nextClicks++ },
        )
      }
    }
    composeTestRule.onNodeWithTag(PREVIOUS_MONTH_BUTTON).performClick()
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).performClick()
    assertEquals(1, previousClicks)
    assertEquals(1, nextClicks)
  }

  @Test
  fun leapFebruaryShowsDayTwentyNineAndCallsOnDayClick() {
    var clicked: LocalDate? = null
    composeTestRule.setContent {
      AmberAppTheme {
        CalendarDays(
            month = YearMonth.of(2028, 2),
            locale = Locale.US,
            onDayClick = { clicked = it },
        )
      }
    }
    composeTestRule.onNodeWithTag(CalendarTestTags.day(29)).assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(30)).assertDoesNotExist()
    assertEquals(LocalDate.of(2028, 2, 29), clicked)
  }

  @Test
  fun calendarDayRunsTheGivenOnClick() {
    var clicked = false
    composeTestRule.setContent {
      AmberAppTheme { CalendarDay(day = 17, onClick = { clicked = true }) }
    }
    composeTestRule.onNodeWithTag(CalendarTestTags.day(17)).performClick()
    assertTrue(clicked)
  }

  @Test
  fun currentDateIsRedBolderAndUnderlined_appointmentDayInItsCircleContentColor() {
    val today = LocalDate.of(2026, 11, 15)
    val otherDay = if (today.dayOfMonth == 1) 2 else 1
    val appointmentDay = 20
    var todayColor = Color.Unspecified
    var normalColor = Color.Unspecified
    var appointmentColor = Color.Unspecified
    var todayStyle: TextStyle? = null
    composeTestRule.setContent {
      AmberAppTheme {
        todayColor = MaterialTheme.colorScheme.error
        normalColor = MaterialTheme.colorScheme.onSurface
        appointmentColor = MaterialTheme.colorScheme.onTertiaryContainer
        todayStyle = calendarTodayTextStyle()
        CalendarDays(
            month = YearMonth.from(today),
            today = today,
            appointmentDays = setOf(appointmentDay),
        )
      }
    }

    // Appointment days have two children (circle + number); pick the text node.
    fun dayStyle(day: Int) =
        mutableListOf<TextLayoutResult>()
            .also { results ->
              composeTestRule
                  .onNodeWithTag(CalendarTestTags.day(day), useUnmergedTree = true)
                  .onChildren()
                  .filterToOne(hasText(day.toString()))
                  .fetchSemanticsNode()
                  .config[SemanticsActions.GetTextLayoutResult]
                  .action
                  ?.invoke(results)
            }
            .first()
            .layoutInput
            .style

    assertEquals(todayStyle!!.fontWeight, dayStyle(today.dayOfMonth).fontWeight)
    assertEquals(TextDecoration.Underline, dayStyle(today.dayOfMonth).textDecoration)
    assertEquals(todayColor, dayStyle(today.dayOfMonth).color)
    assertEquals(normalColor, dayStyle(otherDay).color)
    assertNotEquals(TextDecoration.Underline, dayStyle(otherDay).textDecoration)
    assertEquals(appointmentColor, dayStyle(appointmentDay).color)
  }

  // ---------- the hint under the calendar ----------

  // One render per role: the circle and its sentence, then the click sentence of that role only.
  @Test
  fun hintShowsTheCircleThenTheClickSentenceOfACaregiver() {
    composeTestRule.setContent { AmberAppTheme { CalendarHint(isPatient = false) } }
    composeTestRule
        .onNodeWithTag(CalendarTestTags.HINT_CIRCLE, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.calendarHintCircle))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.calendarHintClickCaregiver))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.calendarHintClickPatient))
        .assertDoesNotExist()
  }

  @Test
  fun hintShowsTheCircleThenTheClickSentenceOfAPatient() {
    composeTestRule.setContent { AmberAppTheme { CalendarHint() } }
    composeTestRule
        .onNodeWithTag(CalendarTestTags.HINT_CIRCLE, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.calendarHintClickPatient))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithText(composeTestRule.activity.getString(R.string.calendarHintClickCaregiver))
        .assertDoesNotExist()
  }

  @Test
  fun hintPreviewRendersTheCircle() {
    composeTestRule.setContent { CalendarHintPreview() }
    composeTestRule
        .onNodeWithTag(CalendarTestTags.HINT_CIRCLE, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  // ---------- the details of an appointment of the day ----------

  @Test
  fun clickingAnAppointmentOfTheDayOpensItsDetails() {
    launch(dayAppointments = listOf(dentist))
    openTheDetailsOfTheFirstAppointment()
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DIALOG).assertIsDisplayed()
  }

  @Test
  fun clickingAnAppointmentOfTheDayShowsThatAppointmentInTheDetails() {
    val details = detailsViewModel()
    launch(dayAppointments = listOf(dentist), appointmentDetailsViewModel = details)
    openTheDetailsOfTheFirstAppointment()
    assertEquals(appointmentDetailsState(dentist), details.uiState.value)
  }

  // The details follow the role of the viewer of the calendar: the patient gets a thicker divider.
  @Test
  fun detailsOpenedByAPatientUseThePatientStyle() {
    launch(dayAppointments = listOf(dentist), isPatient = true)
    openTheDetailsOfTheFirstAppointment()
    composeTestRule
        .onNodeWithTag(AppointmentDetailsTestTags.DIVIDER)
        .assertHeightIsEqualTo(DIVIDER_THICKNESS_PATIENT)
  }

  @Test
  fun detailsOpenedByACaregiverUseTheCaregiverStyle() {
    launch(dayAppointments = listOf(dentist), isPatient = false)
    openTheDetailsOfTheFirstAppointment()
    composeTestRule
        .onNodeWithTag(AppointmentDetailsTestTags.DIVIDER)
        .assertHeightIsEqualTo(DIVIDER_THICKNESS)
  }

  // The details are shown over the popup of the day: closing them shows its list again.
  @Test
  fun closingTheDetailsGoesBackToTheListOfTheDay() {
    launch(dayAppointments = listOf(dentist))
    openTheDetailsOfTheFirstAppointment()
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.CLOSE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertIsDisplayed()
  }

  // The details belong to the popup of a day: closing that popup, even behind them, closes them
  // too, so that the next day opens without them.
  @Test
  fun closingThePopupOfTheDayClosesItsDetailsForTheNextDay() {
    launch(dayAppointments = listOf(dentist))
    openTheDetailsOfTheFirstAppointment()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.CLOSE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(13)).performClick()
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun aPatientGetsNoDeleteButtonInTheDetails() {
    launch(dayAppointments = listOf(dentist))
    openTheDetailsOfTheFirstAppointment()
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DELETE_BUTTON).assertDoesNotExist()
  }

  // A caregiver deletes an appointment from the list of its day: the details close, and the list
  // of the day is shown again.
  @Test
  fun deletingFromTheDetailsClosesThemAndGoesBackToTheListOfTheDay() {
    val signedIn = SignedInCircle()
    val appointments = FakeAppointmentRepository()
    runBlocking { appointments.addAppointment(signedIn.circle, dentist) }
    val details =
        AppointmentDetailsViewModel(
            appointmentRepo = { appointments },
            authRepo = { signedIn.authRepo },
            profileRepo = { signedIn.profileRepo },
            activeCircleRepo = { signedIn.activeCircleRepo },
        )
    launch(
        dayAppointments = listOf(dentist),
        isPatient = false,
        appointmentDetailsViewModel = details,
    )
    openTheDetailsOfTheFirstAppointment()
    composeTestRule
        .onNodeWithTag(AppointmentDetailsTestTags.DELETE_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(AppointmentDeleteTestTags.CONFIRM_BUTTON).performClick()
    composeTestRule.waitForIdle()
    assertTrue(appointments.appointmentsOf(SignedInCircle.CIRCLE).isEmpty())
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DIALOG).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertIsDisplayed()
  }

  @Test
  fun addButtonOfThePopupOfTheDayClosesItsDetailsForTheNextDay() {
    launch(dayAppointments = listOf(dentist), isPatient = false)
    openTheDetailsOfTheFirstAppointment()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(CalendarTestTags.day(13)).performClick()
    composeTestRule.onNodeWithTag(AppointmentDetailsTestTags.DIALOG).assertDoesNotExist()
  }

  // ---------- default parameters ----------

  @Test
  fun displaysTheCalendarWithTheDefaultParametersAndChangesItsMonth() {
    // Case for no viewModel and no callbacks: the calendar gets its ViewModel from the activity.
    storeFakeViewModelInTheActivity()
    composeTestRule.setContent { AmberAppTheme { Calendar() } }
    composeTestRule.onNodeWithTag(CALENDAR).assertIsDisplayed()
    val before = monthTitle()
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).performClick()
    assertNotEquals(before, monthTitle())
  }

  @Test
  fun addButtonWithTheDefaultCallbackClosesThePopup() {
    storeFakeViewModelInTheActivity()
    composeTestRule.setContent { AmberAppTheme { Calendar(isPatient = false) } }
    composeTestRule.onNodeWithTag(CalendarTestTags.day(1)).performClick()
    // The default onAddAppointmentClick does nothing, but the popup is still closed.
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.DIALOG).assertDoesNotExist()
  }

  // ---------- the parts of the calendar, with their default parameters ----------

  @Test
  fun displaysThePartsWithTheDefaultParameters() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          CalendarHeader()
          CalendarWeekdays()
          CalendarDays()
        }
      }
    }
    composeTestRule.onNodeWithTag(MONTH_TITLE).assertIsDisplayed()
    for (index in 0 until 7) {
      composeTestRule.onNodeWithTag(CalendarTestTags.weekday(index)).assertIsDisplayed()
    }
    // Every month has a 1st.
    composeTestRule.onNodeWithTag(CalendarTestTags.day(1)).assertIsDisplayed()
  }

  @Test
  fun clickingTheArrowsOfTheDefaultHeaderDoesNotChangeTheMonth() {
    composeTestRule.setContent { AmberAppTheme { CalendarHeader() } }
    val before = monthTitle()
    // The default callbacks do nothing: the month stays the same after each click.
    composeTestRule.onNodeWithTag(PREVIOUS_MONTH_BUTTON).performClick()
    assertEquals(before, monthTitle())
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).performClick()
    assertEquals(before, monthTitle())
  }

  @Test
  fun previewDisplaysTheCalendar() {
    storeFakeViewModelInTheActivity()
    composeTestRule.setContent { CalendarPreview() }
    composeTestRule.onNodeWithTag(CALENDAR).assertIsDisplayed()
  }

  // ---------- sizes of the patient and of the caregiver ----------

  // The typography of the theme, read inside the composition to compare it with what is drawn.
  private var typography: Typography? = null

  private fun launchParts(isPatient: Boolean?) {
    composeTestRule.setContent {
      AmberAppTheme {
        typography = MaterialTheme.typography
        Column {
          // null: the parameter is not given, to test the default.
          if (isPatient == null) {
            CalendarHeader()
            CalendarWeekdays()
            CalendarDays()
          } else {
            CalendarHeader(isPatient = isPatient)
            CalendarWeekdays(isPatient = isPatient)
            CalendarDays(isPatient = isPatient)
          }
        }
      }
    }
  }

  private fun fontSizeOf(textNode: SemanticsNodeInteraction): TextUnit {
    val results = mutableListOf<TextLayoutResult>()
    textNode
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style.fontSize
  }

  private fun titleFontSize() = fontSizeOf(composeTestRule.onNodeWithTag(MONTH_TITLE))

  private fun weekdayFontSize() =
      fontSizeOf(composeTestRule.onNodeWithTag(CalendarTestTags.weekday(0)))

  private fun dayFontSize() =
      fontSizeOf(
          composeTestRule.onNodeWithTag(CalendarTestTags.day(1), useUnmergedTree = true).onChild()
      )

  @Test
  // Check that the Patient title uses the correct font Size and the correct Icon Style.
  fun patientSizesAreUsedByDefault() {
    launchParts(isPatient = null)
    assertEquals(typography!!.headlineMedium.fontSize, titleFontSize())
    assertEquals(typography!!.bodyLarge.fontSize, weekdayFontSize())
    assertEquals(typography!!.bodyLarge.fontSize, dayFontSize())
    composeTestRule
        .onNodeWithTag(PREVIOUS_MONTH_ICON, useUnmergedTree = true)
        .assertWidthIsEqualTo(PATIENT_ICON_SIZE)
    composeTestRule
        .onNodeWithTag(NEXT_MONTH_ICON, useUnmergedTree = true)
        .assertWidthIsEqualTo(PATIENT_ICON_SIZE)
  }

  @Test
  fun caregiverTitleUsesTheStandardTitle_body_andIconStyle() {
    launchParts(isPatient = false)
    assertEquals(typography!!.titleLarge.fontSize, titleFontSize())
    assertEquals(typography!!.bodyMedium.fontSize, weekdayFontSize())
    assertEquals(typography!!.bodyMedium.fontSize, dayFontSize())
    composeTestRule
        .onNodeWithTag(PREVIOUS_MONTH_ICON, useUnmergedTree = true)
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
    composeTestRule
        .onNodeWithTag(NEXT_MONTH_ICON, useUnmergedTree = true)
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
  }

  // ---------- appointments ----------

  private fun appointmentsOn(vararg days: LocalDate): Result<List<Appointment>> =
      Result.success(
          days.map { day ->
            val noon = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
            Appointment(startAt = noon, durationMinutes = 60)
          }
      )

  private fun launchWithAppointments(
      observer: FakeUserAppointmentsObserver,
      isPatient: Boolean = true,
  ) {
    val viewModel = CalendarViewModel(november, ZoneOffset.UTC, observer)
    composeTestRule.setContent {
      AmberAppTheme { Calendar(isPatient = isPatient, viewModel = viewModel) }
    }
    composeTestRule.waitForIdle()
  }

  // The day is clickable, so it merges its children: the circle is only in the unmerged tree.
  private fun circle(day: Int) =
      composeTestRule.onNodeWithTag(CalendarTestTags.appointmentCircle(day), useUnmergedTree = true)

  // The checks of one screen are grouped in one test, to launch it only once.
  @Test
  fun circlesOnlyTheDaysThatHaveAnAppointment() {
    val appointments = appointmentsOn(LocalDate.of(2026, 11, 12), LocalDate.of(2026, 11, 20))
    launchWithAppointments(FakeUserAppointmentsObserver { flowOf(appointments) })
    circle(12).assertIsDisplayed()
    circle(20).assertIsDisplayed()
    circle(13).assertDoesNotExist()
  }

  @Test
  fun circlesFollowTheDisplayedMonth() {
    val observer = FakeUserAppointmentsObserver { window ->
      // The day is the month number: the 11th in November, the 12th in December.
      flowOf(appointmentsOn(window.firstDay.withDayOfMonth(window.firstDay.monthValue)))
    }
    launchWithAppointments(observer)
    circle(11).assertIsDisplayed()
    composeTestRule.onNodeWithTag(NEXT_MONTH_BUTTON).performClick()
    circle(12).assertIsDisplayed()
    circle(11).assertDoesNotExist()
  }

  @Test
  fun anAppointmentAddedWhileTheCalendarIsShownGetsACircle() {
    val appointments = MutableStateFlow(appointmentsOn())
    launchWithAppointments(FakeUserAppointmentsObserver { appointments })
    circle(12).assertDoesNotExist()
    appointments.value = appointmentsOn(LocalDate.of(2026, 11, 12))
    composeTestRule.waitForIdle()
    circle(12).assertIsDisplayed()
  }

  @Test
  fun loadsTheAppointmentsOfTheRoleOfTheViewer() {
    val observer = FakeUserAppointmentsObserver { flowOf(appointmentsOn()) }
    launchWithAppointments(observer, isPatient = false)
    assertEquals(listOf(false), observer.roles)
  }

  // The message appears and disappears in one test, to launch the screen only once.
  @Test
  fun showsAMessageUntilTheAppointmentsAreLoaded() {
    val appointments = MutableStateFlow(appointmentsOn())
    launchWithAppointments(FakeUserAppointmentsObserver { appointments })
    val message = composeTestRule.onNodeWithTag(CalendarTestTags.ERROR_MESSAGE)
    message.assertDoesNotExist()
    appointments.value = Result.failure(IllegalStateException())
    composeTestRule.waitForIdle()
    message.assertIsDisplayed()
    appointments.value = appointmentsOn()
    composeTestRule.waitForIdle()
    message.assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "fr")
  fun showsTheLoadingErrorInFrench() {
    launchWithAppointments(
        FakeUserAppointmentsObserver { flowOf(Result.failure(IllegalStateException())) }
    )
    composeTestRule.onNodeWithTag(CalendarTestTags.ERROR_MESSAGE).assertExists()
    // The exact French wording is not asserted, so it can change without breaking the test.
    // A missing French string would fall back to the English one, which this comparison catches.
    assertNotEquals(
        englishString(R.string.calendarErrorLoadAppointments),
        textOf(CalendarTestTags.ERROR_MESSAGE),
    )
  }

  /** The English version of the string [id], even when the app is in another language. */
  private fun englishString(id: Int = R.string.calendarErrorLoadAppointments): String {
    val activity = composeTestRule.activity
    val english = Configuration(activity.resources.configuration)
    english.setLocale(Locale.ENGLISH)
    return activity.createConfigurationContext(english).getString(id)
  }

  // ---------- modifier ----------

  @Test
  fun appliesTheModifierGivenToTheCalendar() {
    val viewModel = viewModelWithoutAppointments()
    composeTestRule.setContent {
      AmberAppTheme {
        Calendar(
            modifier = Modifier.testTag(MODIFIER),
            viewModel = viewModel,
        )
      }
    }
    composeTestRule.onNodeWithTag(MODIFIER).assertIsDisplayed()
  }

  private companion object {
    const val MODIFIER = "calendar_test_modifier"
  }
}
