// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentWindow
import com.github.se.amber.data.appointment.FakeUserAppointmentsObserver
import com.github.se.amber.model.appointment.Appointment
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests [DayAppointmentsViewModel]: the appointments listed for a day, their times, the loading
 * state, stopping, and the failures. Also tests [dayAppointmentItem].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DayAppointmentsViewModelTest {

  private val day = LocalDate.of(2026, 11, 12)
  private val otherDay = LocalDate.of(2026, 11, 13)

  // A fixed zone that isn't UTC (UTC+1 in November), so that the times don't depend on the phone
  // of the test, and a ViewModel that drops its zone fails on a CI running in UTC.
  private val zone = ZoneId.of("Europe/Zurich")

  // 12 November 2026, 10:00 UTC (11:00 in Zurich), for 30 minutes.
  private val visit =
      Appointment(
          id = "visit",
          title = "Visite",
          startAt = LocalDateTime.of(2026, 11, 12, 10, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
          durationMinutes = 30,
      )
  private val appointments = listOf(visit)

  // What is observed, whatever the day.
  private val observed = MutableStateFlow<Result<List<Appointment>>>(Result.success(appointments))
  private val observer = FakeUserAppointmentsObserver { observed }

  // 12 November 2026 at 23:30 UTC, already 13 November in Zurich: today is the zone's day.
  private val clock = Clock.fixed(Instant.parse("2026-11-12T23:30:00Z"), zone)
  private val viewModel = DayAppointmentsViewModel(appointmentsObserver = observer, clock = clock)

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    viewModel.viewModelScope.cancel()
    Dispatchers.resetMain()
  }

  // ---------- before loading ----------

  @Test
  fun isLoadingWithNothingListedBeforeLoading() {
    assertEquals(DayAppointmentsUIState(), viewModel.uiState.value)
  }

  @Test
  fun startsWithTheGivenState() {
    val state = DayAppointmentsUIState(isLoading = false)
    assertEquals(state, DayAppointmentsViewModel(observer, clock, state).uiState.value)
  }

  // The default observer builds no repository until it is watched, so nothing is reached here.
  @Test
  fun canBeCreatedWithoutAnObserver() {
    assertEquals(DayAppointmentsUIState(), DayAppointmentsViewModel().uiState.value)
  }

  // ---------- loading ----------

  @Test
  fun loadingListsTheAppointments() {
    viewModel.loadAppointments(day)
    assertEquals(appointments, listedAppointments())
  }

  @Test
  fun loadingGivesTheStartAndEndInTheZone() {
    viewModel.loadAppointments(day)
    val start = LocalDateTime.of(2026, 11, 12, 11, 0)
    assertEquals(
        DayAppointmentItem(visit, start, start.plusMinutes(30)),
        viewModel.uiState.value.appointments.single(),
    )
  }

  @Test
  fun isLoadingUntilTheAppointmentsArrive() {
    observer.answer = { emptyFlow() }
    viewModel.loadAppointments(day)
    assertTrue(viewModel.uiState.value.isLoading)
  }

  @Test
  fun aDayWithoutAppointmentsIsLoadedAndEmpty() {
    observed.value = Result.success(emptyList())
    viewModel.loadAppointments(day)
    assertEquals(DayAppointmentsUIState(isLoading = false), viewModel.uiState.value)
  }

  @Test
  fun loadingWatchesOnlyTheGivenDay() {
    viewModel.loadAppointments(day)
    assertEquals(listOf(AppointmentWindow(day, 1)), observer.windows)
  }

  @Test
  fun loadingWatchesTheClocksDayByDefault() {
    viewModel.loadAppointments()
    assertEquals(listOf(AppointmentWindow(otherDay, 1)), observer.windows)
  }

  @Test
  fun loadingAsksForTheAppointmentsOfTheGivenRole() {
    viewModel.loadAppointments(day, isPatient = false)
    assertEquals(listOf(false), observer.roles)
  }

  @Test
  fun loadingIsForAPatientByDefault() {
    viewModel.loadAppointments(day)
    assertEquals(listOf(true), observer.roles)
  }

  @Test
  fun theListFollowsWhenTheAppointmentsChange() {
    viewModel.loadAppointments(day)
    val changed = listOf(Appointment(id = "added"))
    observed.value = Result.success(changed)
    assertEquals(changed, listedAppointments())
  }

  @Test
  fun loadingAnotherDayForgetsThePreviousList() {
    viewModel.loadAppointments(day)
    observer.answer = { emptyFlow() }
    viewModel.loadAppointments(otherDay)
    assertTrue(viewModel.uiState.value.appointments.isEmpty())
  }

  // A day still loading must not pass as a day without appointments.
  @Test
  fun loadingAnotherDayIsLoadingUntilItsAppointmentsArrive() {
    viewModel.loadAppointments(day)
    observer.answer = { emptyFlow() }
    viewModel.loadAppointments(otherDay)
    assertTrue(viewModel.uiState.value.isLoading)
  }

  @Test
  fun loadingAgainStopsThePreviousWatch() {
    viewModel.loadAppointments(day)
    viewModel.loadAppointments(otherDay)
    assertEquals(1, observed.subscriptionCount.value)
  }

  // ---------- stopping ----------

  @Test
  fun stopLoadingStopsTheWatch() {
    viewModel.loadAppointments(day)
    viewModel.stopLoading()
    assertEquals(0, observed.subscriptionCount.value)
  }

  @Test
  fun stopLoadingForgetsTheListAndLoadsAgainNextTime() {
    viewModel.loadAppointments(day)
    viewModel.stopLoading()
    assertEquals(DayAppointmentsUIState(), viewModel.uiState.value)
  }

  @Test
  fun stopLoadingForgetsTheError() {
    observed.value = failure()
    viewModel.loadAppointments(day)
    viewModel.stopLoading()
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun stopLoadingBeforeLoadingWatchesNothing() {
    viewModel.stopLoading()
    assertTrue(observer.windows.isEmpty())
  }

  // ---------- failures ----------

  @Test
  fun aLoadingFailureShowsAnError() {
    observed.value = failure()
    viewModel.loadAppointments(day)
    assertEquals(R.string.calendarErrorLoadAppointments, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun aLoadingFailureEndsTheLoading() {
    observed.value = failure()
    viewModel.loadAppointments(day)
    assertFalse(viewModel.uiState.value.isLoading)
  }

  // The list may be outdated after a failure, as on the calendar.
  @Test
  fun aLaterFailureRemovesTheListedAppointments() {
    viewModel.loadAppointments(day)
    observed.value = failure()
    assertTrue(viewModel.uiState.value.appointments.isEmpty())
  }

  @Test
  fun appointmentsArrivingAfterAFailureRemoveTheError() {
    observed.value = failure()
    viewModel.loadAppointments(day)
    observed.value = Result.success(appointments)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun loadingAgainForgetsThePreviousError() {
    observed.value = failure()
    viewModel.loadAppointments(day)
    observer.answer = { emptyFlow() }
    viewModel.loadAppointments(day)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  // ---------- dayAppointmentItem ----------

  @Test
  fun itemCountsAnUnknownDurationAsOneHour() {
    val item = dayAppointmentItem(visit.copy(durationMinutes = null), zone)
    assertEquals(item.start.plusHours(1), item.end)
  }

  @Test
  fun itemUsesThePhoneZoneByDefault() {
    assertEquals(dayAppointmentItem(visit, ZoneId.systemDefault()), dayAppointmentItem(visit))
  }

  @Test
  fun itemWithoutParametersHoldsAnEmptyAppointment() {
    assertEquals(Appointment(), dayAppointmentItem().appointment)
  }

  // ---------- helpers ----------

  private fun listedAppointments(): List<Appointment> =
      viewModel.uiState.value.appointments.map { it.appointment }

  private fun failure(): Result<List<Appointment>> = Result.failure(IllegalStateException())
}
