// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentError
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.FakeAppointmentRepository
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleError
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.DEFAULT_REMINDER_MINUTES
import com.github.se.amber.model.appointment.MAX_REMINDERS
import com.github.se.amber.model.appointment.MAX_REMINDER_DAYS
import com.github.se.amber.model.appointment.MAX_REMINDER_MINUTES
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.DEFAULT_DURATION_MINUTES
import com.github.se.amber.model.calendar.MAX_DURATION_MINUTES
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.model.calendar.toEpochMillis
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.calendar.reminder.DEFAULT_REMINDER_DRAFT_MINUTES
import com.github.se.amber.ui.calendar.reminder.REMINDER_MINUTE_STEP
import com.github.se.amber.ui.calendar.reminder.ReminderStep
import com.github.se.amber.ui.calendar.repeat.DEFAULT_RECURRENCE_END_YEARS
import com.github.se.amber.ui.calendar.repeat.MAX_RECURRENCE_EVERY
import com.github.se.amber.ui.common.location.LocationUIState
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Checks what [AddAppointmentViewModel] stores while the caregiver types, when the appointment can
 * be added, what is saved in the active care circle, and the message shown for each failure.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddAppointmentViewModelTest {
  private val dispatcher = UnconfinedTestDispatcher()
  private val viewModels = mutableListOf<AddAppointmentViewModel>()
  private val appointments = FakeAppointmentRepository()
  private val pendingRepo = mockk<AppointmentRepository>()
  private val authRepo = mockk<AuthRepository>()
  private val profileRepo = mockk<ProfileRepository>()
  private val activeCircleRepo = mockk<ActiveCircleRepository>()
  private val careCircleRepo = mockk<CareCircleRepository>()
  private val circle = CareCircle(id = CIRCLE, patientId = PATIENT)
  private val day = LocalDate.of(2026, 11, 21)

  // 20 November 2026 at 12:30:45 UTC: 21 November at 01:30:45 in Auckland, far from UTC.
  private val aucklandClock =
      Clock.fixed(Instant.parse("2026-11-20T12:30:45Z"), ZoneId.of("Pacific/Auckland"))
  private val lausanne = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Lausanne")
  private val lausanneAddress = "Place de la Gare, 1003 Lausanne"
  private val doctor =
      Place(id = "doctor", name = "Dr. Martin", location = GeoLocation(lat = 46.5, lng = 6.6))
  private val unmapped = Place(id = "unmapped", name = "Grandma's house")
  private val circleWithPlaces =
      circle.copy(places = mapOf(doctor.id to doctor, unmapped.id to unmapped))
  private var placeSearch = PlaceSearchRepository { _, _ -> Result.success(emptyList()) }

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    every { authRepo.currentUser } returns AuthUser(UID)
    coEvery { profileRepo.getProfile(UID) } returns
        Result.success(UserProfile(uid = UID, circleIds = listOf(CIRCLE)))
    every { activeCircleRepo.activeCircleId(UID, listOf(CIRCLE)) } returns flowOf(CIRCLE)
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(circle)
  }

  @After
  fun tearDown() {
    viewModels.forEach { it.viewModelScope.cancel() }
    Dispatchers.resetMain()
  }

  // ---- State ----

  @Test
  fun setTitleStoresTheTitle() {
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    assertEquals(TITLE, viewModel.uiState.value.title)
  }

  @Test
  fun setNoteStoresTheNote() {
    val viewModel = viewModel()
    viewModel.setNote("Bring the blood test results")
    assertEquals("Bring the blood test results", viewModel.uiState.value.note)
  }

  @Test
  fun clearErrorMsgRemovesTheError() {
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    every { authRepo.currentUser } returns null
    viewModel.addAppointment(day)
    viewModel.clearErrorMsg()
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun cannotAddWithABlankTitle() {
    assertFalse(AddAppointmentUIState(title = "   ").canAdd)
  }

  @Test
  fun cannotAddWhileAdding() {
    assertFalse(AddAppointmentUIState(title = TITLE, isAdding = true).canAdd)
  }

  // ---- While the repository has not answered yet ----

  @Test
  fun addingStartsAsSoonAsTheAddIsAsked() {
    val (viewModel, _) = startPendingAdd()
    assertTrue(viewModel.uiState.value.isAdding)
  }

  @Test
  fun aSecondAddWhileAddingDoesNotCreateAnotherAppointment() {
    val (viewModel, _) = startPendingAdd()
    viewModel.addAppointment(day)
    coVerify(exactly = 1) { pendingRepo.addAppointment(circle, any()) }
  }

  @Test
  fun addingStopsOnceTheRepositoryAnswers() {
    val (viewModel, answer) = startPendingAdd()
    answer.complete(Unit)
    assertFalse(viewModel.uiState.value.isAdding)
  }

  // ---- What is saved ----

  @Test
  fun nothingIsSavedWithAnEmptyTitle() {
    val viewModel = viewModel()
    viewModel.addAppointment(day)
    assertTrue(appointments.appointmentsOf(CIRCLE).isEmpty())
  }

  @Test
  fun oneAppointmentIsSavedInTheActiveCircle() {
    addWithTitle(TITLE)
    assertEquals(1, appointments.appointmentsOf(CIRCLE).size)
  }

  @Test
  fun savedAppointmentHasTheIdOfTheRepository() {
    addWithTitle(TITLE)
    assertEquals("appointment-1", saved().id)
  }

  @Test
  fun savedAppointmentHasTheTypedTitle() {
    addWithTitle(TITLE)
    assertEquals(TITLE, saved().title)
  }

  @Test
  fun savedAppointmentHasTheTypedNote() {
    addWithTitle(TITLE, note = "Bring the blood test results")
    assertEquals("Bring the blood test results", saved().notes)
  }

  @Test
  fun savedAppointmentStartsOnTheGivenDay() {
    addWithTitle(TITLE)
    assertEquals(day, dayOf(saved().startAt))
  }

  // At 12:30 UTC on 20 November it is already 21 November in Auckland (UTC+13): the appointment is
  // saved on the clock's day, at 09:00 in the clock's zone.
  @Test
  fun savedAppointmentStartsOnTheDayAndInTheZoneOfTheClock() {
    val viewModel = viewModel(clock = aucklandClock)
    viewModel.setTitle(TITLE)
    viewModel.setStartTime(9, 0)
    viewModel.addAppointment()
    assertEquals(Instant.parse("2026-11-20T20:00:00Z").toEpochMilli(), saved().startAt)
  }

  // Auckland moves from UTC+12 to UTC+13 on 27 September 2026: 09:00 stays 09:00 on both days, so
  // the two starts are 23 hours apart.
  @Test
  fun savedAppointmentKeepsItsTimeAcrossADaylightSavingChange() {
    val cases =
        listOf(
            LocalDate.of(2026, 9, 26) to "2026-09-25T21:00:00Z",
            LocalDate.of(2026, 9, 27) to "2026-09-26T20:00:00Z",
        )
    for ((date, expected) in cases) {
      val viewModel = viewModel(clock = aucklandClock)
      viewModel.setTitle(TITLE)
      viewModel.setStartTime(9, 0)
      viewModel.addAppointment(date)
      assertEquals(
          "On $date",
          Instant.parse(expected).toEpochMilli(),
          appointments.appointmentsOf(CIRCLE).last().startAt,
      )
    }
  }

  @Test
  fun savedAppointmentHasTheDefaultDuration() {
    addWithTitle(TITLE)
    assertEquals(DEFAULT_DURATION_MINUTES, saved().durationMinutes)
  }

  @Test
  fun savedAppointmentStartsAtTheChosenTimeOnTheGivenDay() {
    val start = LocalTime.of(14, 30)
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    viewModel.setStartTime(14, 30)
    viewModel.addAppointment(day)
    val zoned = Instant.ofEpochMilli(saved().startAt).atZone(ZoneId.systemDefault())
    assertEquals(day, zoned.toLocalDate())
    assertEquals(start, zoned.toLocalTime())
  }

  // The clock says 01:30:45 in Auckland: the seconds are dropped, so it matches the shown time.
  @Test
  fun defaultStartTimeIsTheTimeOfTheClockWithoutSeconds() {
    assertEquals(LocalTime.of(1, 30), viewModel(clock = aucklandClock).uiState.value.startTime)
  }

  @Test
  fun savedAppointmentHasTheChosenDuration() {
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    viewModel.setDuration(1, 30)
    viewModel.addAppointment(day)
    assertEquals(90, saved().durationMinutes)
  }

  @Test
  fun durationIsSplitIntoHoursAndMinutes() {
    val viewModel = viewModel()
    viewModel.setDuration(2, 15)
    val state = viewModel.uiState.value
    assertEquals(135, state.durationMinutes)
    assertEquals(2, state.durationHourPart)
    assertEquals(15, state.durationMinutePart)
  }

  @Test
  fun durationOutsideTheAllowedRangeIsIgnored() {
    val viewModel = viewModel()
    viewModel.setDuration(1, 30)
    viewModel.setDuration(0, 0)
    assertEquals(90, viewModel.uiState.value.durationMinutes)
    viewModel.setDuration(0, MAX_DURATION_MINUTES + 1)
    assertEquals(90, viewModel.uiState.value.durationMinutes)
    viewModel.setDuration(0, -1)
    assertEquals(90, viewModel.uiState.value.durationMinutes)
  }

  @Test
  fun savedAppointmentHasAnEmptyLocation() {
    addWithTitle(TITLE)
    assertEquals(GeoLocation(), saved().location)
  }

  @Test
  fun savedAppointmentHasNoAttendeeWhenTheCircleHasNoMembers() {
    addWithTitle(TITLE)
    assertTrue(saved().attendeeIds.isEmpty())
  }

  @Test
  fun attendeeOptionsOmitThePatientAndListOnlyMembers() = runTest {
    val other = "caregiver2"
    stubCircleWithMembers(UID, PATIENT, other)
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    assertEquals(setOf(UID, other), viewModel.uiState.value.attendeeOptions.keys)
  }

  @Test
  fun currentUserStartsCheckedAsAnAttendee() = runTest {
    stubCircleWithMembers(UID, PATIENT, "caregiver2")
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    assertEquals(setOf(UID), viewModel.uiState.value.attendeeIds)
  }

  @Test
  fun noAttendeeIsCheckedWhenTheSignedInUserIsNotAnOption() = runTest {
    stubCircleWithMembers(PATIENT, "caregiver2")
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    assertEquals(emptySet<String>(), viewModel.uiState.value.attendeeIds)
    assertFalse(viewModel.uiState.value.isLoadingAttendees)
  }

  @Test
  fun attendeeChipsStayLoadingUntilMembersAreReady() = runTest {
    val membersReady = CompletableDeferred<Result<UserProfile>>()
    stubCircleWithMembers(UID, PATIENT, "caregiver2")
    coEvery { profileRepo.getProfile(UID) } coAnswers { membersReady.await() }
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isLoadingAttendees)
    membersReady.complete(
        Result.success(
            UserProfile(
                uid = UID,
                circleIds = listOf(CIRCLE),
                person = Person(id = UID, firstName = UID),
            )
        )
    )
    dispatcher.scheduler.advanceUntilIdle()
    assertFalse(viewModel.uiState.value.isLoadingAttendees)
  }

  @Test
  fun toggleAttendeeAddsAndRemovesAMember() = runTest {
    val other = "caregiver2"
    stubCircleWithMembers(UID, PATIENT, other)
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    viewModel.toggleAttendee(other)
    assertEquals(setOf(UID, other), viewModel.uiState.value.attendeeIds)
    viewModel.toggleAttendee(UID)
    assertEquals(setOf(other), viewModel.uiState.value.attendeeIds)
  }

  @Test
  fun toggleAttendeeIgnoresAnIdThatIsNotAnOption() = runTest {
    stubCircleWithMembers(UID, PATIENT, "caregiver2")
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    val before = viewModel.uiState.value.attendeeIds
    viewModel.toggleAttendee("stranger")
    assertEquals(before, viewModel.uiState.value.attendeeIds)
  }

  @Test
  fun attendeeOptionsLabelMembersWhoseProfileCannotBeRead() = runTest {
    val other = "caregiver2"
    stubCircleWithMembers(UID, PATIENT, other)
    coEvery { profileRepo.getProfile(other) } returns Result.failure(RuntimeException("gone"))
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    assertEquals(
        UiText.Resource(R.string.unknownMember, listOf(1)),
        viewModel.uiState.value.attendeeOptions[other],
    )
  }

  @Test
  fun savedPlacesStillShowWhenAMemberProfileReadFails() = runTest {
    val other = "caregiver2"
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns
        Result.success(circleWithPlaces.copy(memberIds = listOf(UID, PATIENT, other)))
    coEvery { profileRepo.getProfile(UID) } returns
        Result.success(
            UserProfile(
                uid = UID,
                circleIds = listOf(CIRCLE),
                person = Person(id = UID, firstName = UID),
            )
        )
    coEvery { profileRepo.getProfile(other) } throws IllegalStateException("boom")
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()

    assertEquals(mapOf(doctor.id to doctor.name), viewModel.uiState.value.savedPlaceNamesById)
    assertFalse(viewModel.uiState.value.isLoadingAttendees)
  }

  @Test
  fun savedAppointmentKeepsTheSelectedAttendees() = runTest {
    val other = "caregiver2"
    stubCircleWithMembers(UID, PATIENT, other)
    val viewModel = viewModel()
    dispatcher.scheduler.advanceUntilIdle()
    viewModel.toggleAttendee(other)
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)

    assertEquals(setOf(UID, other), saved().attendeeIds.toSet())
  }

  @Test
  fun failedAddSavesNothing() {
    appointments.failWith = AppointmentError.PermissionDenied()
    addWithTitle(TITLE)
    assertTrue(appointments.appointmentsOf(CIRCLE).isEmpty())
  }

  // ---- Place ----

  @Test
  fun cannotAddWithATypedPlaceThatWasNotPicked() {
    val state = AddAppointmentUIState(title = TITLE, location = LocationUIState(query = "Lausanne"))
    assertFalse(state.canAdd)
  }

  @Test
  fun searchedPlaceThatIsSelectedIsSaved() {
    placeSearch = PlaceSearchRepository { _, _ ->
      Result.success(listOf(FoundPlace(lausanne, lausanneAddress)))
    }
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    viewModel.setPlaceQuery("Lausanne")
    dispatcher.scheduler.advanceUntilIdle()
    val suggestion = viewModel.uiState.value.location.suggestions.single()

    viewModel.selectPlace(suggestion)
    viewModel.addAppointment(day)

    assertEquals(lausanne.copy(placeName = lausanneAddress), saved().location)
  }

  @Test
  fun savedPlaceChipIsSavedWithItsCoordinatesAndName() {
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(circleWithPlaces)
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)

    viewModel.selectPlace(doctor.id)
    viewModel.addAppointment(day)

    assertEquals(doctor.location.copy(placeName = doctor.name), saved().location)
  }

  @Test
  fun typedPlaceThatWasNotPickedSavesNothing() {
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    viewModel.setPlaceQuery("Lausanne")

    viewModel.addAppointment(day)

    assertTrue(appointments.appointmentsOf(CIRCLE).isEmpty())
    assertFalse(viewModel.uiState.value.isAdding)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun clearedPlaceFieldSavesAnEmptyLocation() {
    val viewModel = viewModel()
    viewModel.setTitle(TITLE)
    viewModel.setPlaceQuery("Lausanne")
    viewModel.setPlaceQuery("")

    viewModel.addAppointment(day)

    assertEquals(GeoLocation(), saved().location)
  }

  @Test
  fun savedPlaceChipsAreTheCirclePlacesWithCoordinates() {
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(circleWithPlaces)
    val viewModel = viewModel()
    assertEquals(mapOf(doctor.id to doctor.name), viewModel.uiState.value.savedPlaceNamesById)
  }

  @Test
  fun failedSavedPlacesLoadLeavesNoChipsAndNoError() {
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.failure(CareCircleError.Network)
    val viewModel = viewModel()
    assertTrue(viewModel.uiState.value.savedPlaceNamesById.isEmpty())
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun savedPlacesLoadThatThrowsLeavesNoChipsAndNoError() {
    coEvery { profileRepo.getProfile(UID) } throws IllegalStateException("boom")
    val viewModel = viewModel()
    assertTrue(viewModel.uiState.value.savedPlaceNamesById.isEmpty())
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun unknownSavedPlaceIdIsIgnored() {
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(circleWithPlaces)
    val viewModel = viewModel()
    viewModel.selectPlace(unmapped.id)
    assertNull(viewModel.uiState.value.location.pickedPlace)
  }

  @Test
  fun selectingThePickedChipAgainDropsIt() {
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(circleWithPlaces)
    val viewModel = viewModel()
    viewModel.selectPlace(doctor.id)
    viewModel.selectPlace(doctor.id)
    assertNull(viewModel.uiState.value.location.pickedPlace)
    assertNull(viewModel.uiState.value.location.selectedPlaceId)
  }

  @Test
  fun retryPlaceSearchShowsThePlacesFoundOnceTheSearchWorks() {
    var fails = true
    placeSearch = PlaceSearchRepository { _, _ ->
      if (fails) Result.failure(IllegalStateException("offline"))
      else Result.success(listOf(FoundPlace(lausanne, lausanneAddress)))
    }
    val viewModel = viewModel()
    viewModel.setPlaceQuery("Lausanne")
    dispatcher.scheduler.advanceUntilIdle()
    assertTrue(viewModel.uiState.value.location.searchFailed)

    fails = false
    viewModel.retryPlaceSearch()
    dispatcher.scheduler.advanceUntilIdle()

    assertEquals(
        listOf(FoundPlace(lausanne, lausanneAddress)),
        viewModel.uiState.value.location.suggestions,
    )
  }

  // ---- Result of the add ----

  @Test
  fun successSendsTheAddedEvent() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.setTitle(TITLE)
        viewModel.addAppointment(day)
        assertEquals(AddAppointmentEvent.Added, viewModel.events.first())
      }

  @Test
  fun successStopsAdding() {
    val viewModel = addWithTitle(TITLE)
    assertFalse(viewModel.uiState.value.isAdding)
  }

  @Test
  fun successShowsNoError() {
    val viewModel = addWithTitle(TITLE)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun failureStopsAdding() {
    appointments.failWith = AppointmentError.PermissionDenied()
    val viewModel = addWithTitle(TITLE)
    assertFalse(viewModel.uiState.value.isAdding)
  }

  // ---- Missing circle ----

  @Test
  fun noSignedInUserShowsTheNoCircleMessage() {
    every { authRepo.currentUser } returns null
    val viewModel = addWithTitle(TITLE)
    assertEquals(R.string.appointmentErrorNoCircle, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun noProfileShowsTheNoCircleMessage() {
    coEvery { profileRepo.getProfile(UID) } returns Result.success(null)
    val viewModel = addWithTitle(TITLE)
    assertEquals(R.string.appointmentErrorNoCircle, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun unreadableProfileSetsTheGenericMessageAndNotTheNoCircleOne() {
    coEvery { profileRepo.getProfile(UID) } returns Result.failure(RuntimeException("offline"))
    val viewModel = addWithTitle(TITLE)
    assertEquals(R.string.addAppointmentErrorAdd, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun noActiveCircleSetsTheNoCircleMessage() {
    every { activeCircleRepo.activeCircleId(UID, listOf(CIRCLE)) } returns flowOf(null)
    val viewModel = addWithTitle(TITLE)
    assertEquals(R.string.appointmentErrorNoCircle, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun unreadableCareCircleSetsTheGenericMessage() {
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.failure(CareCircleError.Network)
    val viewModel = addWithTitle(TITLE)
    assertEquals(R.string.addAppointmentErrorAdd, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun unexpectedExceptionSetsTheGenericMessage() {
    coEvery { profileRepo.getProfile(UID) } throws IllegalStateException("boom")
    val viewModel = addWithTitle(TITLE)
    assertEquals(R.string.addAppointmentErrorAdd, viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun cancelledAddShowsNoError() {
    coEvery { profileRepo.getProfile(UID) } throws CancellationException("cancelled")
    val viewModel = addWithTitle(TITLE)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun failureThatIsNotAnAppointmentErrorShowsTheGenericMessage() {
    val repo = mockk<AppointmentRepository>()
    every { repo.newId() } returns "appointment-1"
    coEvery { repo.addAppointment(circle, any()) } returns
        Result.failure(IllegalStateException("boom"))
    val viewModel = viewModel(repo)
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    assertEquals(R.string.addAppointmentErrorAdd, viewModel.uiState.value.errorMsgRes)
  }

  // ---- One message for each repository error ----

  @Test
  fun invalidCircleIdSetsItsMessage() {
    assertEquals(
        R.string.addAppointmentErrorInvalidCircle,
        messageFor(AppointmentError.InvalidCircleId()),
    )
  }

  @Test
  fun invalidAppointmentIdSetsItsMessage() {
    assertEquals(
        R.string.addAppointmentErrorInvalidId,
        messageFor(AppointmentError.InvalidAppointmentId()),
    )
  }

  @Test
  fun blankTitleErrorSetsTheEmptyTitleMessage() {
    assertEquals(
        R.string.addAppointmentErrorTitleEmpty,
        messageFor(AppointmentError.InvalidAppointment(AppointmentValidationError.BLANK_TITLE)),
    )
  }

  @Test
  fun missingStartErrorSetsItsMessage() {
    assertEquals(
        R.string.addAppointmentErrorMissingStart,
        messageFor(AppointmentError.InvalidAppointment(AppointmentValidationError.MISSING_START)),
    )
  }

  @Test
  fun invalidDurationErrorSetsItsMessage() {
    assertEquals(
        R.string.addAppointmentErrorInvalidDuration,
        messageFor(
            AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_DURATION)
        ),
    )
  }

  @Test
  fun invalidRemindersErrorSetsItsMessage() {
    assertEquals(
        R.string.addAppointmentErrorInvalidReminders,
        messageFor(
            AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_REMINDERS)
        ),
    )
  }

  @Test
  fun invalidRecurrenceErrorSetsItsMessage() {
    assertEquals(
        R.string.addAppointmentErrorInvalidRecurrence,
        messageFor(
            AppointmentError.InvalidAppointment(AppointmentValidationError.INVALID_RECURRENCE)
        ),
    )
  }

  @Test
  fun noPatientSetsItsMessage() {
    assertEquals(R.string.addAppointmentErrorNoPatient, messageFor(AppointmentError.NoPatient()))
  }

  @Test
  fun notFoundSetsItsMessage() {
    assertEquals(R.string.addAppointmentErrorNotFound, messageFor(AppointmentError.NotFound()))
  }

  @Test
  fun notAuthenticatedSetsItsMessage() {
    assertEquals(
        R.string.appointmentErrorNotSignedIn,
        messageFor(AppointmentError.NotAuthenticated()),
    )
  }

  @Test
  fun permissionDeniedShowsItsMessage() {
    assertEquals(
        R.string.appointmentErrorPermissionDenied,
        messageFor(AppointmentError.PermissionDenied()),
    )
  }

  @Test
  fun unknownErrorShowsTheGenericMessage() {
    assertEquals(
        R.string.addAppointmentErrorAdd,
        messageFor(AppointmentError.Unknown(RuntimeException("boom"))),
    )
  }

  // ---- Reminders ----

  @Test
  fun aNewAppointmentStartsWithTheDefaultReminder() {
    assertEquals(DEFAULT_REMINDER_MINUTES, viewModel().uiState.value.reminders.minutesBefore)
  }

  @Test
  fun openingThePopupStartsOnTheDefaultDraft() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    assertEquals(DEFAULT_REMINDER_DRAFT_MINUTES, viewModel.uiState.value.reminders.draftMinutes)
  }

  @Test
  fun thePopupDoesNotOpenWhenTheListIsFull() {
    val viewModel = viewModelWithReminders(List(MAX_REMINDERS) { (it + 1) * REMINDER_MINUTE_STEP })
    viewModel.openReminderDraft()
    assertNull(viewModel.uiState.value.reminders.draftMinutes)
  }

  @Test
  fun dismissingThePopupAddsNothing() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    viewModel.dismissReminderDraft()
    assertNull(viewModel.uiState.value.reminders.draftMinutes)
    assertEquals(DEFAULT_REMINDER_MINUTES, viewModel.uiState.value.reminders.minutesBefore)
  }

  @Test
  fun theStepsChangeTheDraft() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    viewModel.increaseReminderDraft(ReminderStep.HOURS)
    viewModel.increaseReminderDraft(ReminderStep.MINUTES)
    viewModel.decreaseReminderDraft(ReminderStep.DAYS)
    assertEquals(
        MINUTES_PER_HOUR + REMINDER_MINUTE_STEP,
        viewModel.uiState.value.reminders.draftMinutes,
    )
  }

  @Test
  fun aStepThatCannotMoveLeavesTheDraftAsItIs() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    // 1 day: the minutes are at 0, so they can't go down.
    viewModel.decreaseReminderDraft(ReminderStep.MINUTES)
    assertEquals(MINUTES_PER_DAY, viewModel.uiState.value.reminders.draftMinutes)
    // Up to 7 days, then the days can't go up any more.
    repeat(MAX_REMINDER_DAYS + 1) { viewModel.increaseReminderDraft(ReminderStep.DAYS) }
    assertEquals(MAX_REMINDER_MINUTES, viewModel.uiState.value.reminders.draftMinutes)
  }

  @Test
  fun aStepPastItsColumnLimitLeavesTheDraftAsItIs() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    // One click per hour of a day: the last one would carry into the days, so it does nothing.
    repeat(MINUTES_PER_DAY / MINUTES_PER_HOUR) {
      viewModel.increaseReminderDraft(ReminderStep.HOURS)
    }
    assertEquals(
        DEFAULT_REMINDER_DRAFT_MINUTES + MINUTES_PER_DAY - MINUTES_PER_HOUR,
        viewModel.uiState.value.reminders.draftMinutes,
    )
  }

  @Test
  fun theStepsDoNothingWhileThePopupIsClosed() {
    val viewModel = viewModel()
    viewModel.increaseReminderDraft(ReminderStep.HOURS)
    viewModel.decreaseReminderDraft(ReminderStep.DAYS)
    assertNull(viewModel.uiState.value.reminders.draftMinutes)
  }

  @Test
  fun confirmingAddsTheDraftEarliestFirstAndClosesThePopup() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    repeat(2) { viewModel.increaseReminderDraft(ReminderStep.DAYS) }
    viewModel.confirmReminderDraft()
    assertEquals(
        AppointmentRemindersUIState(minutesBefore = listOf(3 * MINUTES_PER_DAY, MINUTES_PER_DAY)),
        viewModel.uiState.value.reminders,
    )
  }

  @Test
  fun aDraftAlreadyInTheListIsNotAddedTwice() {
    val viewModel = viewModel()
    viewModel.openReminderDraft()
    viewModel.confirmReminderDraft()
    // The popup stays open, so the caregiver can change the draft.
    assertEquals(DEFAULT_REMINDER_MINUTES, viewModel.uiState.value.reminders.minutesBefore)
    assertEquals(DEFAULT_REMINDER_DRAFT_MINUTES, viewModel.uiState.value.reminders.draftMinutes)
  }

  @Test
  fun confirmingWithThePopupClosedDoesNothing() {
    val viewModel = viewModel()
    viewModel.confirmReminderDraft()
    assertEquals(AppointmentRemindersUIState(), viewModel.uiState.value.reminders)
  }

  @Test
  fun removeReminderRemovesOnlyThatOne() {
    val viewModel = viewModelWithReminders(listOf(MINUTES_PER_DAY, MINUTES_PER_HOUR))
    viewModel.removeReminder(MINUTES_PER_DAY)
    assertEquals(listOf(MINUTES_PER_HOUR), viewModel.uiState.value.reminders.minutesBefore)
  }

  @Test
  fun theRemindersAreSavedWithTheAppointment() {
    val viewModel = viewModelWithReminders(listOf(MINUTES_PER_DAY, MINUTES_PER_HOUR))
    viewModel.removeReminder(MINUTES_PER_DAY)
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    assertEquals(listOf(MINUTES_PER_HOUR), saved().reminderMinutesBefore)
  }

  // ---- Repeat ----

  @Test
  fun theRepeatChoicesAreStored() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setRecurrenceUnit(RecurrenceUnit.MONTH)
    viewModel.increaseRecurrenceEvery()
    viewModel.setUntilDate(day.plusMonths(6))
    assertEquals(
        AppointmentRepeatUIState(
            isRecurrent = true,
            unit = RecurrenceUnit.MONTH,
            every = 2,
            untilDate = day.plusMonths(6),
        ),
        viewModel.uiState.value.repeat,
    )
  }

  @Test
  fun turningTheRepeatOnEndsANewSeriesTheDefaultYearsAfterItsDay() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    assertEquals(
        day.plusYears(DEFAULT_RECURRENCE_END_YEARS),
        viewModel.uiState.value.repeat.untilDate,
    )
  }

  @Test
  fun turningTheRepeatOnKeepsAnEndDateAlreadyChosen() {
    val viewModel = viewModel()
    viewModel.setUntilDate(day.plusMonths(3))
    viewModel.setRecurrent(true, day)
    assertEquals(day.plusMonths(3), viewModel.uiState.value.repeat.untilDate)
  }

  @Test
  fun aSeriesWhoseEndIsRemovedIsSavedWithNoEnd() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setNoEndDate(true, day)
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    val recurrence = saved().recurrence
    assertEquals(RecurrenceUnit.WEEK, recurrence?.unit)
    assertNull(recurrence?.untilAt)
  }

  @Test
  fun everyStaysBetween1AndTheMax() {
    val viewModel = viewModel()
    viewModel.decreaseRecurrenceEvery()
    assertEquals(1, viewModel.uiState.value.repeat.every)
    repeat(MAX_RECURRENCE_EVERY + 5) { viewModel.increaseRecurrenceEvery() }
    assertEquals(MAX_RECURRENCE_EVERY, viewModel.uiState.value.repeat.every)
    viewModel.decreaseRecurrenceEvery()
    assertEquals(MAX_RECURRENCE_EVERY - 1, viewModel.uiState.value.repeat.every)
  }

  @Test
  fun turningTheRepeatOffKeepsTheLastChoice() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setRecurrenceUnit(RecurrenceUnit.DAY)
    viewModel.setRecurrent(false, day)
    assertFalse(viewModel.uiState.value.repeat.isRecurrent)
    assertEquals(RecurrenceUnit.DAY, viewModel.uiState.value.repeat.unit)
  }

  @Test
  fun noEndDateRemovesTheEndAndTurningItOffGivesTheDefaultEndBack() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setUntilDate(day.plusMonths(3))
    viewModel.setNoEndDate(true, day)
    assertNull(viewModel.uiState.value.repeat.untilDate)
    viewModel.setNoEndDate(false, day)
    assertEquals(
        day.plusYears(DEFAULT_RECURRENCE_END_YEARS),
        viewModel.uiState.value.repeat.untilDate,
    )
  }

  @Test
  fun aSeriesTurnedOffWithNoEndGetsTheDefaultEndBackWhenTurnedOn() {
    // A null end means both "not chosen yet" and "No end date", as the UI state's KDoc says
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setNoEndDate(true, day)
    viewModel.setRecurrent(false, day)
    viewModel.setRecurrent(true, day)
    assertEquals(
        day.plusYears(DEFAULT_RECURRENCE_END_YEARS),
        viewModel.uiState.value.repeat.untilDate,
    )
  }

  @Test
  fun aOneOffIsSavedWithoutRecurrence() {
    val viewModel = viewModel()
    // A choice made then turned off is not saved.
    viewModel.setRecurrent(true, day)
    viewModel.setRecurrent(false, day)
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    assertNull(saved().recurrence)
  }

  @Test
  fun aSeriesIsSavedWithItsRhythmAndItsLastDay() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setRecurrenceUnit(RecurrenceUnit.DAY)
    viewModel.increaseRecurrenceEvery()
    viewModel.setUntilDate(day.plusDays(10))
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    val zone = ZoneId.systemDefault()
    assertEquals(
        Recurrence(
            unit = RecurrenceUnit.DAY,
            every = 2,
            untilAt = day.plusDays(11).atStartOfDay().toEpochMillis(zone) - 1,
        ),
        saved().recurrence,
    )
  }

  @Test
  fun aSeriesEndingBeforeItsDayIsRefused() {
    val viewModel = viewModel()
    viewModel.setRecurrent(true, day)
    viewModel.setUntilDate(day.minusDays(1))
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    assertEquals(R.string.addAppointmentErrorUntilBeforeStart, viewModel.uiState.value.errorMsgRes)
    assertFalse(viewModel.uiState.value.isAdding)
    assertTrue(appointments.appointmentsOf(CIRCLE).isEmpty())
  }

  /** A view model whose reminders are [minutesBefore], added through the popup. */
  private fun viewModelWithReminders(minutesBefore: List<Int>): AddAppointmentViewModel {
    val viewModel = viewModel()
    viewModel.removeReminder(DEFAULT_REMINDER_MINUTES.single())
    minutesBefore.forEach { target ->
      viewModel.openReminderDraft()
      // From 1 day, down to 0, then up to the target, column by column.
      viewModel.decreaseReminderDraft(ReminderStep.DAYS)
      repeat(target / MINUTES_PER_DAY) { viewModel.increaseReminderDraft(ReminderStep.DAYS) }
      repeat(target % MINUTES_PER_DAY / MINUTES_PER_HOUR) {
        viewModel.increaseReminderDraft(ReminderStep.HOURS)
      }
      repeat(target % MINUTES_PER_HOUR / REMINDER_MINUTE_STEP) {
        viewModel.increaseReminderDraft(ReminderStep.MINUTES)
      }
      viewModel.confirmReminderDraft()
    }
    assertEquals(
        minutesBefore.sortedDescending(),
        viewModel.uiState.value.reminders.minutesBefore,
    )
    return viewModel
  }

  /** Makes the repository fail with [error] and returns the message the screen would show. */
  private fun messageFor(error: AppointmentError): Int? {
    appointments.failWith = error
    return addWithTitle(TITLE).uiState.value.errorMsgRes
  }

  /**
   * Starts an add whose repository answer stays pending until the returned [CompletableDeferred] is
   * completed.
   */
  private fun startPendingAdd(): Pair<AddAppointmentViewModel, CompletableDeferred<Unit>> {
    val answer = CompletableDeferred<Unit>()
    every { pendingRepo.newId() } returns "appointment-1"
    coEvery { pendingRepo.addAppointment(circle, any()) } coAnswers
        {
          answer.await()
          Result.success(secondArg<Appointment>())
        }
    val viewModel = viewModel(pendingRepo)
    viewModel.setTitle(TITLE)
    viewModel.addAppointment(day)
    return viewModel to answer
  }

  /** Types [title] and [note], then adds the appointment on [day]. */
  private fun addWithTitle(title: String, note: String = ""): AddAppointmentViewModel {
    val viewModel = viewModel()
    viewModel.setTitle(title)
    viewModel.setNote(note)
    viewModel.addAppointment(day)
    return viewModel
  }

  private fun saved() = appointments.appointmentsOf(CIRCLE).single()

  private fun dayOf(epochMillis: Long): LocalDate =
      Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

  private fun viewModel(
      appointmentRepo: AppointmentRepository = appointments,
      clock: Clock = Clock.systemDefaultZone(),
  ): AddAppointmentViewModel =
      AddAppointmentViewModel(
              appointmentRepo = appointmentRepo,
              authRepo = authRepo,
              profileRepo = profileRepo,
              activeCircleRepo = activeCircleRepo,
              careCircleRepo = careCircleRepo,
              placeRepo =
                  PlaceSearchRepository { query, near -> placeSearch.searchNear(query, near) },
              clock = clock,
          )
          .also { viewModels += it }

  /** Circle with [memberIds] and a profile name for each non-patient member. */
  private fun stubCircleWithMembers(vararg memberIds: String) {
    val withMembers = circle.copy(memberIds = memberIds.toList())
    coEvery { careCircleRepo.getCircle(CIRCLE) } returns Result.success(withMembers)
    memberIds
        .filter { it != PATIENT }
        .forEach { uid ->
          coEvery { profileRepo.getProfile(uid) } returns
              Result.success(
                  UserProfile(
                      uid = uid,
                      circleIds = listOf(CIRCLE),
                      person = Person(id = uid, firstName = uid),
                  )
              )
        }
  }

  private companion object {
    const val UID = "user1"
    const val CIRCLE = "circle1"
    const val PATIENT = "patient1"
    const val TITLE = "Dr. Martin"
  }
}
