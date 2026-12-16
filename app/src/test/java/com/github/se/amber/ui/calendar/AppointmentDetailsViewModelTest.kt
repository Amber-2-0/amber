// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.viewModelScope
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.toEpochMillis
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.calendar.repeat.recurrenceRhythm
import com.github.se.amber.ui.utils.UiText
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Tests [AppointmentDetailsViewModel]: the state it holds and how an appointment becomes that
 * state, with [appointmentDetailsState].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppointmentDetailsViewModelTest {

  // Showing an appointment reads its care circle in the background.
  private val signedIn = SignedInCircle()
  private val viewModels = mutableListOf<AppointmentDetailsViewModel>()

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    viewModels.forEach { it.viewModelScope.cancel() }
    Dispatchers.resetMain()
  }

  private fun signedInViewModel(
      initialState: AppointmentDetailsUIState = AppointmentDetailsUIState(),
      clock: Clock = Clock.systemDefaultZone(),
  ) =
      AppointmentDetailsViewModel(
              initialState = initialState,
              authRepo = { signedIn.authRepo },
              profileRepo = { signedIn.profileRepo },
              activeCircleRepo = { signedIn.activeCircleRepo },
              clock = clock,
          )
          .also { viewModels += it }

  private val start = LocalDateTime.of(2026, 11, 30, 10, 0)

  private val filledState =
      AppointmentDetailsUIState(
          title = "Dentist",
          start = start,
          end = start.plusMinutes(45),
          location = UiText.Dynamic("Rue du Lac 3"),
      )

  @Test
  fun startsFromAnEmptyStateByDefault() {
    assertEquals(AppointmentDetailsUIState(), AppointmentDetailsViewModel().uiState.value)
  }

  @Test
  fun startsFromTheGivenInitialState() {
    assertEquals(
        filledState,
        AppointmentDetailsViewModel(initialState = filledState).uiState.value,
    )
  }

  private val zone = ZoneId.of("Europe/Zurich")

  private val appointment =
      Appointment(
          title = "Dentist",
          notes = "Bring the X-rays",
          startAt = start.toEpochMillis(zone),
          durationMinutes = 45,
          location = GeoLocation(placeName = "Rue du Lac 3"),
          reminderMinutesBefore = listOf(60, 1440),
      )

  private fun stateOf(appointment: Appointment) = appointmentDetailsState(appointment, zone)

  @Test
  fun showAppointmentReplacesTheState() {
    val viewModel = signedInViewModel(initialState = filledState, clock = Clock.system(zone))
    viewModel.showAppointment(appointment)
    assertEquals(stateOf(appointment), viewModel.uiState.value)
  }

  // The appointment starts at 10:00 in Zurich (UTC+1), which is 18:00 in Tokyo (UTC+9).
  @Test
  fun showAppointmentShowsItInTheZoneOfTheClock() {
    val viewModel = signedInViewModel(clock = Clock.system(ZoneId.of("Asia/Tokyo")))
    viewModel.showAppointment(appointment)
    assertEquals(start.plusHours(8), viewModel.uiState.value.start)
  }

  @Test
  fun theTitleIsKeptAsTyped() {
    assertEquals("Dentist", stateOf(appointment).title)
  }

  @Test
  fun theStartIsShownInTheGivenZone() {
    assertEquals(start, stateOf(appointment).start)
  }

  @Test
  fun theEndIsTheStartPlusTheDuration() {
    assertEquals(start.plusMinutes(45), stateOf(appointment).end)
  }

  @Test
  fun anUnknownDurationLastsAnHour() {
    assertEquals(
        start.plusMinutes(60),
        stateOf(appointment.copy(durationMinutes = null)).end,
    )
  }

  @Test
  fun aStartThatIsNotSetGivesNoStart() {
    assertEquals(null, stateOf(appointment.copy(startAt = 0L)).start)
  }

  @Test
  fun aStartThatIsNotSetGivesNoEnd() {
    assertEquals(null, stateOf(appointment.copy(startAt = 0L)).end)
  }

  @Test
  fun theLocationIsItsPlaceName() {
    assertEquals(UiText.Dynamic("Rue du Lac 3"), stateOf(appointment).location)
  }

  @Test
  fun noLocationGivesNoText() {
    assertEquals(null, stateOf(appointment.copy(location = null)).location)
  }

  @Test
  fun aLocationWithoutNameGivesNoText() {
    assertEquals(
        null,
        stateOf(appointment.copy(location = GeoLocation(lat = 46.5, lng = 6.6))).location,
    )
  }

  @Test
  fun aBlankLocationNameGivesNoText() {
    assertEquals(
        null,
        stateOf(appointment.copy(location = GeoLocation(placeName = "  "))).location,
    )
  }

  @Test
  fun theNoteIsShownAsTyped() {
    assertEquals(UiText.Dynamic("Bring the X-rays"), stateOf(appointment).notes)
  }

  @Test
  fun aBlankNoteGivesNoText() {
    assertEquals(null, stateOf(appointment.copy(notes = "  ")).notes)
  }

  @Test
  fun theRemindersComeEarliestFirst() {
    assertEquals(listOf(24 * 60, 60), stateOf(appointment).reminderMinutesBefore)
  }

  @Test
  fun aRepeatedReminderIsShownOnce() {
    assertEquals(
        listOf(60),
        stateOf(appointment.copy(reminderMinutesBefore = listOf(60, 60))).reminderMinutesBefore,
    )
  }

  @Test
  fun noReminderGivesAnEmptyList() {
    assertEquals(
        emptyList<Int>(),
        stateOf(appointment.copy(reminderMinutesBefore = emptyList())).reminderMinutesBefore,
    )
  }

  @Test
  fun theStateIsShownInThePhonesZoneByDefault() {
    val phoneZone = ZoneId.systemDefault()
    val inPhoneZone = appointment.copy(startAt = start.toEpochMillis(phoneZone))
    assertEquals(start, appointmentDetailsState(inPhoneZone).start)
  }

  // ---------- Repeat ----------

  @Test
  fun aOneOffHasNoRepeat() {
    val state = stateOf(appointment)
    assertNull(state.repeatRhythm)
    assertNull(state.repeatUntil)
  }

  @Test
  fun aSeriesShowsItsRhythm() {
    val series = appointment.copy(recurrence = Recurrence(unit = RecurrenceUnit.MONTH, every = 3))
    assertEquals(recurrenceRhythm(RecurrenceUnit.MONTH, 3), stateOf(series).repeatRhythm)
    assertNull(stateOf(series).repeatUntil)
  }

  @Test
  fun theLastDayIsTheOneOfTheZoneOfTheSeries() {
    // 05:00 on 2 March in Tokyo is still 21:00 on 1 March in Zurich, the zone of the popup.
    val tokyo = ZoneId.of("Asia/Tokyo")
    val untilAt = LocalDateTime.of(2027, 3, 2, 5, 0).toEpochMillis(tokyo)
    val series = appointment.copy(recurrence = Recurrence(untilAt = untilAt, zoneId = tokyo.id))
    assertEquals(LocalDate.of(2027, 3, 2), stateOf(series).repeatUntil)
    // The same end without a zone is read in the zone of the popup, so it falls on 1 March.
    val noZone = appointment.copy(recurrence = Recurrence(untilAt = untilAt))
    assertEquals(LocalDate.of(2027, 3, 1), stateOf(noZone).repeatUntil)
  }

  @Test
  fun aSeriesWithoutAZoneItCanReadCountsItsLastDayInThePopupZoneNotInUtc() {
    // 00:30 on 2 March in Zurich is still 1 March in UTC, where the engine counts such a series.
    val untilAt = LocalDateTime.of(2027, 3, 2, 0, 30).toEpochMillis(zone)
    val series = appointment.copy(recurrence = Recurrence(untilAt = untilAt, zoneId = "Not/AZone"))
    assertEquals(LocalDate.of(2027, 3, 2), stateOf(series).repeatUntil)
  }

  @Test
  fun aSeriesThatCannotRepeatIsShownAsAOneOff() {
    val broken = appointment.copy(recurrence = Recurrence(every = 0, untilAt = 1L))
    assertNull(stateOf(broken).repeatRhythm)
    assertNull(stateOf(broken).repeatUntil)
  }
}
