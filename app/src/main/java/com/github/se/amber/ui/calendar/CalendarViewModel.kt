// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentWindow
import com.github.se.amber.data.appointment.UserAppointmentsObserver
import com.github.se.amber.model.appointment.Appointment
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state of the calendar.
 *
 * @property month the month currently displayed.
 * @property appointmentDays the days of [month] (1 to 31) on which an appointment starts.
 * @property errorMsgRes the loading error to display, as a string resource, if any. It stays until
 *   the appointments load or another month is displayed.
 */
data class CalendarUIState(
    val month: YearMonth = YearMonth.now(),
    val appointmentDays: Set<Int> = emptySet(),
    @param:StringRes val errorMsgRes: Int? = null,
)

/**
 * ViewModel of [Calendar]: it owns the displayed month, the month navigation and the days that have
 * an appointment.
 *
 * @param initialMonth the month displayed first. Defaults to the current month.
 * @param zone the time zone the days are counted in. Defaults to the phone's.
 * @param appointmentsObserver watches the appointments of the signed-in user.
 */
class CalendarViewModel(
    initialMonth: YearMonth = YearMonth.now(),
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val appointmentsObserver: UserAppointmentsObserver = UserAppointmentsObserver(),
) : ViewModel() {

  private val _uiState = MutableStateFlow(CalendarUIState(month = initialMonth))
  val uiState: StateFlow<CalendarUIState> = _uiState.asStateFlow()

  private var loadJob: Job? = null
  private var loadedAsPatient = true

  // The appointments loaded for the displayed month, to find the one of a clicked day. They aren't
  // in the UI state: nothing is drawn from them, they are only read when a day is clicked.
  private var monthAppointments: List<Appointment> = emptyList()

  /** Displays the month before the current one. */
  fun showPreviousMonth() {
    showMonth(_uiState.value.month.minusMonths(1))
  }

  /** Displays the month after the current one. */
  fun showNextMonth() {
    showMonth(_uiState.value.month.plusMonths(1))
  }

  /**
   * The appointment that starts first on [date], among those loaded for the displayed month.
   *
   * @param date the day the user clicked on.
   * @return the appointment, or null when none starts on [date] or the month isn't loaded yet.
   */
  fun firstAppointmentOn(date: LocalDate): Appointment? =
      firstAppointmentOfDay(monthAppointments, date, zone)

  /**
   * Watches the appointments of the displayed month, and keeps [CalendarUIState.appointmentDays] up
   * to date when an appointment changes or when another month is displayed. Calling it again
   * restarts the watch.
   *
   * @param isPatient whether the user viewing the calendar is a patient.
   */
  fun loadAppointments(isPatient: Boolean = true) {
    loadedAsPatient = isPatient
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
      val windows =
          _uiState
              .map { it.month }
              .distinctUntilChanged()
              .map { AppointmentWindow(it.atDay(1), it.lengthOfMonth()) }
      appointmentsObserver.observeUserAppointments(isPatient, windows).collect { result ->
        result.onSuccess(::showAppointments).onFailure(::showLoadError)
      }
    }
  }

  /**
   * Displays [month]. The days of the previous month are forgotten. If the loading has stopped
   * after a failure, it is tried again.
   *
   * [month] intentionally has no default value: the caller must choose another month. Passing the
   * displayed one during loading would remove its days without reloading them.
   */
  private fun showMonth(month: YearMonth) {
    monthAppointments = emptyList()
    _uiState.update { it.copy(month = month, appointmentDays = emptySet(), errorMsgRes = null) }
    if (loadJob?.isCompleted == true) loadAppointments(loadedAsPatient)
  }

  /**
   * Marks the days of the displayed month on which one of the [appointments] starts. A previous
   * loading error is removed.
   *
   * [appointments] intentionally has no default value: an empty list would remove all the marked
   * days and the error, as if the loading had found no appointment.
   */
  private fun showAppointments(appointments: List<Appointment>) {
    monthAppointments = appointments
    _uiState.update {
      it.copy(
          appointmentDays = appointmentDays(appointments, it.month, zone),
          errorMsgRes = null,
      )
    }
  }

  /**
   * Shows the loading error. The days shown before may be outdated, so they are removed.
   *
   * [error] intentionally has no default value: a made-up one would hide the real cause of the
   * failure in the logs.
   */
  private fun showLoadError(error: Throwable) {
    Log.e(TAG, "Loading the appointments failed", error)
    monthAppointments = emptyList()
    _uiState.update {
      it.copy(appointmentDays = emptySet(), errorMsgRes = R.string.calendarErrorLoadAppointments)
    }
  }

  private companion object {
    const val TAG = "CalendarViewModel"
  }
}
