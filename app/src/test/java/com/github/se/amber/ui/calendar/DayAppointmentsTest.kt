// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.amber.R
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.ADD_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.ADD_HINT
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.CLOSE_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DATE
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.DIALOG
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.EMPTY_MESSAGE
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.ERROR_MESSAGE
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.LOADING
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.RETRY_BUTTON
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags.TITLE
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A mock [DayAppointmentsViewModel] for the UI tests: it holds [state] and only records what the
 * popup asks it. The tests then don't depend on how the ViewModel loads the appointments, and never
 * use the Firebase repositories.
 *
 * It can also be stored in an activity, for the tests of `viewModel()`: when it is stored,
 * `ViewModelProvider` asks it for its saved state controller with `getCloseable`. A relaxed mock
 * would answer with a mock of the wrong type, so it answers that it has none.
 *
 * @param state the state the ViewModel holds.
 * @return the mock.
 */
internal fun mockDayAppointmentsViewModel(
    state: DayAppointmentsUIState = DayAppointmentsUIState()
): DayAppointmentsViewModel =
    mockk(relaxed = true) {
      every { uiState } returns MutableStateFlow(state)
      every { getCloseable<AutoCloseable>(any()) } returns null
    }

/**
 * Tests [DayAppointmentsPopup]: what it shows to a caregiver (with the add button) and to a patient
 * (without it), the list of the appointments of the day and the lines between them, the day without
 * appointments and the hint to add one, the loading and its failure, what its buttons and its
 * appointments call, and when it asks its ViewModel to load the appointments and to stop.
 *
 * The ViewModel is a mock holding the state of each situation, so the tests don't depend on how the
 * ViewModel loads the appointments, and never use the Firebase repositories.
 */
@RunWith(RobolectricTestRunner::class)
class DayAppointmentsTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private companion object {
    // The tag of the parent of a helper shown without its own test tag.
    const val PARENT = "day_appointments_test_parent"
    // How far apart, in dp, the middle of the X and the middle of the header may be.
    const val ALIGNMENT_TOLERANCE_DP = 1f
  }

  private val day = LocalDate.of(2026, 12, 4)

  // Two appointments of the day, at 10:00 and 14:00 in the phone's time zone.
  private val appointments =
      listOf(
          Appointment(id = "dentist", title = "Dentist", startAt = startOfDayAt(10)),
          Appointment(id = "physio", title = "Physio", startAt = startOfDayAt(14)),
      )

  // The state once the loading has failed.
  private val failed =
      DayAppointmentsUIState(
          isLoading = false,
          errorMsgRes = R.string.calendarErrorLoadAppointments,
      )

  // The state once the two appointments are loaded.
  private val loaded =
      DayAppointmentsUIState(
          appointments = appointments.map { dayAppointmentItem(it) },
          isLoading = false,
      )

  // The font size the date should have, read inside the composition from calendarTitleTextStyle.
  private var expectedDateFontSize: TextUnit = TextUnit.Unspecified

  private fun startOfDayAt(hour: Long): Long =
      day.atStartOfDay(ZoneId.systemDefault()).plusHours(hour).toInstant().toEpochMilli()

  /**
   * Shows the popup of [day].
   *
   * @param state the state the ViewModel holds.
   */
  private fun launch(
      isPatient: Boolean = true,
      state: DayAppointmentsUIState = loaded,
      onDismiss: () -> Unit = {},
      onAddAppointmentClick: () -> Unit = {},
      onAppointmentClick: (Appointment) -> Unit = {},
  ) {
    // Created here, not in setContent: a ViewModel must not be constructed in a composable.
    val viewModel = recordingViewModel(state)
    composeTestRule.setContent {
      AmberAppTheme {
        expectedDateFontSize = calendarTitleTextStyle(isPatient).fontSize
        DayAppointmentsPopup(
            viewModel = viewModel,
            date = day,
            onDismiss = onDismiss,
            onAddAppointmentClick = onAddAppointmentClick,
            onAppointmentClick = onAppointmentClick,
            isPatient = isPatient,
        )
      }
    }
  }

  /**
   * Puts a mock ViewModel in the activity, so that `viewModel()`, the default of
   * [DayAppointmentsPopup], gives it back instead of creating one that uses the Firebase
   * repositories.
   */
  private fun storeFakeViewModelInTheActivity() {
    val factory = viewModelFactory { initializer { recordingViewModel() } }
    ViewModelProvider(composeTestRule.activity, factory)[DayAppointmentsViewModel::class.java]
  }

  /** A ViewModel that only records what the popup asks it, and holds [state]. */
  private fun recordingViewModel(state: DayAppointmentsUIState = loaded): DayAppointmentsViewModel =
      mockDayAppointmentsViewModel(state)

  /** The font size the date is drawn with. */
  private fun dateFontSize(): TextUnit {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(DATE)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style.fontSize
  }

  /**
   * The texts the line of [item] shows: its title, then its start and end written for the day of
   * the popup, built with the same string resource and helper as the popup.
   */
  private fun expectedLineTexts(item: DayAppointmentItem = loaded.appointments[0]): Array<String> {
    val locale = composeTestRule.activity.resources.configuration.locales[0]
    return arrayOf(
        item.appointment.title,
        composeTestRule.activity.getString(
            R.string.dayAppointmentsTime,
            appointmentTimeOnDayText(item.start, day, locale),
            appointmentTimeOnDayText(item.end, day, locale),
        ),
    )
  }

  /**
   * Checks what both roles see: the popup, the close button, the title "Event on", the date of the
   * popup and the two appointments of the day in order, each with its title and times, with one
   * line between them, without the messages that replace them. The day given to the popup (4
   * December 2026) is not today, so a popup stuck on today fails. The texts come from the string
   * resources and from the formatting helpers in the language of the configuration, so that nothing
   * depends on English.
   */
  private fun assertTheCommonPartsAreShown() {
    val locale = composeTestRule.activity.resources.configuration.locales[0]
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TITLE)
        .assertIsDisplayed()
        .assertTextEquals(composeTestRule.activity.getString(R.string.dayAppointmentsTitle))
    composeTestRule
        .onNodeWithTag(DATE)
        .assertIsDisplayed()
        .assertTextEquals(dayMonthYearText(day, locale))
    composeTestRule
        .onNodeWithTag(DayAppointmentsTestTags.appointment(0))
        .assertIsDisplayed()
        .assertTextEquals(*expectedLineTexts(loaded.appointments[0]))
    composeTestRule
        .onNodeWithTag(DayAppointmentsTestTags.appointment(1))
        .assertIsDisplayed()
        .assertTextEquals(*expectedLineTexts(loaded.appointments[1]))
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(2)).assertDoesNotExist()
    // A line between the two appointments only: none above the first one, none after the last one.
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.divider(1)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.divider(0)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.divider(2)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EMPTY_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ADD_HINT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RETRY_BUTTON).assertDoesNotExist()
  }

  // The display checks of one configuration are grouped in one test, to launch the popup once.
  // The size of the close icon shows whether isPatient reaches PopupDialog.
  @Test
  fun displaysThePopupOfACaregiver() {
    launch(isPatient = false)
    assertTheCommonPartsAreShown()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertIsDisplayed()
    assertEquals(expectedDateFontSize, dateFontSize())
    composeTestRule
        .onNodeWithTag(CLOSE_BUTTON, useUnmergedTree = true)
        .onChild()
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
  }

  @Test
  fun displaysThePopupOfAPatient() {
    launch(isPatient = true)
    assertTheCommonPartsAreShown()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertDoesNotExist()
    assertEquals(expectedDateFontSize, dateFontSize())
    composeTestRule
        .onNodeWithTag(CLOSE_BUTTON, useUnmergedTree = true)
        .onChild()
        .assertWidthIsEqualTo(PATIENT_ICON_SIZE)
  }

  /** Checks that the close X is centered on the header: the label and the date below it. */
  private fun assertCloseIsCenteredOnTheHeader() {
    val headerTop = composeTestRule.onNodeWithTag(TITLE).getUnclippedBoundsInRoot().top
    val headerBottom = composeTestRule.onNodeWithTag(DATE).getUnclippedBoundsInRoot().bottom
    val close = composeTestRule.onNodeWithTag(CLOSE_BUTTON).getUnclippedBoundsInRoot()
    assertEquals(
        ((headerTop + headerBottom) / 2).value,
        ((close.top + close.bottom) / 2).value,
        ALIGNMENT_TOLERANCE_DP,
    )
  }

  @Test
  fun closeIsCenteredOnTheHeaderOfACaregiver() {
    launch(isPatient = false)
    assertCloseIsCenteredOnTheHeader()
  }

  @Test
  fun closeIsCenteredOnTheHeaderOfAPatient() {
    launch(isPatient = true)
    assertCloseIsCenteredOnTheHeader()
  }

  // From 23:00 the day before to 01:00 on the day of the popup: the start is written with its date,
  // the end as a clock time. A popup writing the times for another day than its own would differ.
  @Test
  fun writesTheDateOfATimeThatIsNotOnTheDayOfThePopup() {
    val start = day.minusDays(1).atTime(23, 0)
    val overnight =
        DayAppointmentItem(Appointment(id = "night", title = "Night"), start, start.plusHours(2))
    launch(state = DayAppointmentsUIState(appointments = listOf(overnight), isLoading = false))
    composeTestRule
        .onNodeWithTag(DayAppointmentsTestTags.appointment(0))
        .assertTextEquals(*expectedLineTexts(overnight))
  }

  // ---------- what replaces the list ----------

  // The hint is about the add button, which only a caregiver has.
  @Test
  fun displaysTheEmptyMessageAndTheAddHintToACaregiverOnADayWithoutAppointments() {
    launch(isPatient = false, state = DayAppointmentsUIState(isLoading = false))
    composeTestRule
        .onNodeWithTag(EMPTY_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(composeTestRule.activity.getString(R.string.dayAppointmentsEmpty))
    composeTestRule.onNodeWithTag(ADD_HINT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RETRY_BUTTON).assertDoesNotExist()
  }

  @Test
  fun displaysTheEmptyMessageWithoutTheAddHintToAPatientOnADayWithoutAppointments() {
    launch(isPatient = true, state = DayAppointmentsUIState(isLoading = false))
    composeTestRule.onNodeWithTag(EMPTY_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_HINT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(LOADING).assertDoesNotExist()
  }

  // Launched for a caregiver, so that a hint shown on the error would be seen.
  @Test
  fun displaysTheErrorAndTheRetryButtonInsteadOfTheListWhenTheLoadingFails() {
    launch(isPatient = false, state = failed)
    composeTestRule
        .onNodeWithTag(ERROR_MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(
            composeTestRule.activity.getString(R.string.calendarErrorLoadAppointments)
        )
    composeTestRule.onNodeWithTag(RETRY_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EMPTY_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ADD_HINT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(LOADING).assertDoesNotExist()
  }

  @Test
  fun displaysTheRetryButtonOfAPatientWhenTheLoadingFails() {
    launch(isPatient = true, state = failed)
    composeTestRule.onNodeWithTag(RETRY_BUTTON).assertIsDisplayed()
  }

  // Once when the popup opens, once more for the retry.
  @Test
  fun retryButtonLoadsTheDayAgain() {
    val viewModel = recordingViewModel(failed)
    composeTestRule.setContent {
      AmberAppTheme { DayAppointmentsPopup(viewModel = viewModel, date = day, isPatient = false) }
    }
    composeTestRule.onNodeWithTag(RETRY_BUTTON).performClick()
    verify(exactly = 2) { viewModel.loadAppointments(day, false) }
  }

  // While loading, the day must not look empty: only a spinner is shown, no list nor message.
  @Test
  fun displaysTheSpinnerAndNeitherTheListNorAMessageWhileLoading() {
    launch(isPatient = false, state = DayAppointmentsUIState())
    composeTestRule.onNodeWithTag(LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(EMPTY_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(ADD_HINT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(RETRY_BUTTON).assertDoesNotExist()
  }

  // ---------- what the popup asks its ViewModel ----------

  @Test
  fun showingThePopupLoadsTheAppointmentsOfItsDayForTheRoleOfTheUser() {
    val viewModel = recordingViewModel()
    composeTestRule.setContent {
      AmberAppTheme { DayAppointmentsPopup(viewModel = viewModel, date = day, isPatient = false) }
    }
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.loadAppointments(day, false) }
  }

  @Test
  fun closingThePopupStopsTheLoading() {
    val viewModel = recordingViewModel()
    var isShown by mutableStateOf(true)
    composeTestRule.setContent {
      AmberAppTheme { if (isShown) DayAppointmentsPopup(viewModel = viewModel, date = day) }
    }
    composeTestRule.waitForIdle()
    isShown = false
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.stopLoading() }
  }

  // ---------- buttons and appointments: each click needs a popup of its own ----------

  @Test
  fun clickingAnAppointmentGivesIt() {
    var clicked: Appointment? = null
    launch(onAppointmentClick = { clicked = it })
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(1)).performClick()
    assertEquals(appointments[1], clicked)
  }

  @Test
  fun addButtonCallsOnAddAppointmentClick() {
    var clicked = false
    launch(isPatient = false, onAddAppointmentClick = { clicked = true })
    composeTestRule.onNodeWithTag(ADD_BUTTON).performClick()
    assertTrue(clicked)
  }

  @Test
  fun closeButtonCallsOnDismiss() {
    var dismissed = false
    launch(onDismiss = { dismissed = true })
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    assertTrue(dismissed)
  }

  // ---------- default parameters ----------

  @Test
  fun displaysThePopupWithTheDefaultParametersAndKeepsItOnClicks() {
    // No ViewModel given: the popup gets it from the activity. Patient by default: no add button.
    storeFakeViewModelInTheActivity()
    composeTestRule.setContent { AmberAppTheme { DayAppointmentsPopup() } }
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ADD_BUTTON).assertDoesNotExist()
    // The default onAppointmentClick and onDismiss do nothing, so the popup stays.
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).performClick()
    composeTestRule.onNodeWithTag(CLOSE_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
  }

  @Test
  fun addButtonWithTheDefaultCallbackKeepsThePopupShown() {
    storeFakeViewModelInTheActivity()
    composeTestRule.setContent { AmberAppTheme { DayAppointmentsPopup(isPatient = false) } }
    // The default onAddAppointmentClick does nothing, so the popup stays.
    composeTestRule.onNodeWithTag(ADD_BUTTON).performClick()
    composeTestRule.onNodeWithTag(DIALOG).assertIsDisplayed()
  }

  // Without any parameter the helpers have no test tag: they are found under a tagged parent.

  @Test
  fun appointmentLineWithTheDefaultParametersIsDisplayed() {
    composeTestRule.setContent {
      AmberAppTheme { Box(Modifier.testTag(PARENT)) { DayAppointmentLine() } }
    }
    composeTestRule.onNodeWithTag(PARENT).onChild().assertIsDisplayed()
  }

  @Test
  fun messageWithTheDefaultParametersIsDisplayed() {
    composeTestRule.setContent {
      AmberAppTheme { Box(Modifier.testTag(PARENT)) { DayAppointmentsMessage() } }
    }
    composeTestRule.onNodeWithTag(PARENT).onChild().assertIsDisplayed()
  }

  // The preview loads its appointments with a fake observer, so they are listed, not an empty day.
  @Test
  fun previewDisplaysThePopupWithItsAppointments() {
    composeTestRule.setContent { DayAppointmentsPopupPreview() }
    composeTestRule.onNodeWithTag(DayAppointmentsTestTags.appointment(0)).assertIsDisplayed()
  }
}
