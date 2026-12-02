// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import com.github.se.amber.R
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.calendar.toEpochMillis
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.utils.UiText
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Tests [AppointmentDetailsViewModel]: the state it holds and how an appointment becomes that
 * state, with [appointmentDetailsState] and [reminderText].
 */
class AppointmentDetailsViewModelTest {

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
    val viewModel = AppointmentDetailsViewModel(initialState = filledState)
    viewModel.showAppointment(appointment, zone)
    assertEquals(stateOf(appointment), viewModel.uiState.value)
  }

  @Test
  fun showAppointmentShowsItInThePhonesZoneByDefault() {
    val viewModel = AppointmentDetailsViewModel()
    val inPhoneZone = appointment.copy(startAt = start.toEpochMillis(ZoneId.systemDefault()))
    viewModel.showAppointment(inPhoneZone)
    assertEquals(start, viewModel.uiState.value.start)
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
    assertEquals(
        listOf(
            UiText.Plural(R.plurals.appointmentDetailsReminderDays, 1),
            UiText.Plural(R.plurals.appointmentDetailsReminderHours, 1),
        ),
        stateOf(appointment).reminders,
    )
  }

  @Test
  fun aRepeatedReminderIsShownOnce() {
    assertEquals(
        listOf(UiText.Plural(R.plurals.appointmentDetailsReminderHours, 1)),
        stateOf(appointment.copy(reminderMinutesBefore = listOf(60, 60))).reminders,
    )
  }

  @Test
  fun noReminderGivesAnEmptyList() {
    assertEquals(
        emptyList<UiText>(),
        stateOf(appointment.copy(reminderMinutesBefore = emptyList())).reminders,
    )
  }

  @Test
  fun wholeDaysAreWrittenInDays() {
    assertEquals(UiText.Plural(R.plurals.appointmentDetailsReminderDays, 2), reminderText(2880))
  }

  @Test
  fun wholeHoursAreWrittenInHours() {
    assertEquals(UiText.Plural(R.plurals.appointmentDetailsReminderHours, 3), reminderText(180))
  }

  @Test
  fun otherDelaysAreWrittenInMinutes() {
    assertEquals(UiText.Plural(R.plurals.appointmentDetailsReminderMinutes, 90), reminderText(90))
  }

  @Test
  fun aReminderAtTheStartIsWrittenInMinutes() {
    assertEquals(UiText.Plural(R.plurals.appointmentDetailsReminderMinutes, 0), reminderText(0))
  }

  @Test
  fun reminderTextWorksWithItsDefault() {
    assertEquals(reminderText(0), reminderText())
  }

  @Test
  fun theStateIsShownInThePhonesZoneByDefault() {
    val phoneZone = ZoneId.systemDefault()
    val inPhoneZone = appointment.copy(startAt = start.toEpochMillis(phoneZone))
    assertEquals(start, appointmentDetailsState(inPhoneZone).start)
  }
}
