// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.calendar

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.appointment.AppointmentError
import com.github.se.amber.data.appointment.AppointmentRepository
import com.github.se.amber.data.appointment.AppointmentRepositoryProvider
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.circle.findActiveCircleId
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.location.PlaceSearchRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.AppointmentValidationError
import com.github.se.amber.model.appointment.DEFAULT_REMINDER_MINUTES
import com.github.se.amber.model.appointment.MAX_REMINDERS
import com.github.se.amber.model.appointment.Recurrence
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.model.calendar.DEFAULT_DURATION_MINUTES
import com.github.se.amber.model.calendar.MAX_DURATION_MINUTES
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.model.calendar.dayWindow
import com.github.se.amber.model.calendar.toEpochMillis
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.Place
import com.github.se.amber.ui.calendar.reminder.DEFAULT_REMINDER_DRAFT_MINUTES
import com.github.se.amber.ui.calendar.reminder.ReminderStep
import com.github.se.amber.ui.calendar.repeat.DEFAULT_RECURRENCE_END_YEARS
import com.github.se.amber.ui.calendar.repeat.MAX_RECURRENCE_EVERY
import com.github.se.amber.ui.calendar.repeat.MIN_RECURRENCE_EVERY
import com.github.se.amber.ui.common.location.LocationField
import com.github.se.amber.ui.common.location.LocationUIState
import com.github.se.amber.ui.common.location.pickablePlaces
import com.github.se.amber.ui.common.people.attendeeCandidateIds
import com.github.se.amber.ui.common.people.peopleOf
import com.github.se.amber.ui.common.people.peopleOptions
import com.github.se.amber.ui.utils.UiText
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * UI state of the reminders of the appointment being added, with the "Add a reminder" popup.
 *
 * @property minutesBefore when the reminders come, in minutes before the start, the earliest first.
 *   A new appointment starts with the default reminder, 1 day before.
 * @property draftMinutes the reminder being chosen in the popup, in minutes before the start, or
 *   null when the popup is closed.
 */
data class AppointmentRemindersUIState(
    val minutesBefore: List<Int> = DEFAULT_REMINDER_MINUTES,
    val draftMinutes: Int? = null,
) {
  /** Whether one more reminder can be added: an appointment has at most [MAX_REMINDERS]. */
  val canAdd: Boolean
    get() = minutesBefore.size < MAX_REMINDERS

  /** Whether the reminder chosen in the popup is already in the list, so it can't be added. */
  val isDraftAlreadyAdded: Boolean
    get() = draftMinutes in minutesBefore
}

/**
 * UI state of how the appointment being added repeats.
 *
 * The fields keep their values while [isRecurrent] is off, so turning it back on shows the last
 * choice. They are saved only when [isRecurrent] is on.
 *
 * One exception: a null [untilDate] means both "no end date chosen yet" and "No end date". So a
 * series turned off with no end date gets the default end back when it is turned on again, like a
 * new series.
 *
 * @property isRecurrent whether the appointment repeats. Off means it happens once.
 * @property unit the calendar unit the series counts in: days, weeks or months.
 * @property every how many [unit]s lie between two occurrences, from 1 to [MAX_RECURRENCE_EVERY]. 2
 *   with weeks means every 2 weeks.
 * @property untilDate the last day an occurrence may start on, or null when the series has no end.
 */
data class AppointmentRepeatUIState(
    val isRecurrent: Boolean = false,
    val unit: RecurrenceUnit = RecurrenceUnit.WEEK,
    val every: Int = 1,
    val untilDate: LocalDate? = null,
) {
  /**
   * Whether the series ends before [startDate], the day of its first occurrence, which can't be
   * saved. An appointment that happens once never does.
   */
  fun endsBefore(startDate: LocalDate): Boolean =
      isRecurrent && untilDate?.isBefore(startDate) == true

  /**
   * The new series to save, or null when the appointment happens once. The repository fills in its
   * time zone, the one of the phone.
   *
   * An occurrence may start until the last millisecond of [untilDate], so an appointment on that
   * day still takes place. The day is read in [zone], the zone the appointment is added in.
   */
  fun toRecurrence(zone: ZoneId): Recurrence? =
      if (!isRecurrent) {
        null
      } else {
        Recurrence(
            unit = unit,
            every = every,
            untilAt = untilDate?.let { dayWindow(it, days = 1, zone).endMillis - 1 },
        )
      }
}

/**
 * UI state of the add appointment screen.
 *
 * @property title the title of the appointment typed by the caregiver.
 * @property note the note of the appointment typed by the caregiver.
 * @property startTime the start time of the appointment on the chosen day.
 * @property durationMinutes how long the appointment lasts, in minutes.
 * @property reminders the reminders of the appointment, with the "Add a reminder" popup.
 * @property repeat how the appointment repeats.
 * @property isAdding whether the appointment is being saved, so it is not added twice.
 * @property errorMsgRes the error to display as a message, as a string resource, if any.
 * @property location where the appointment takes place: the place typed, searched, and picked.
 * @property savedPlaceNamesById the active circle's saved places that can be picked, by id, shown
 *   by name. Empty until they are loaded, or if they can't be.
 * @property attendeeOptions circle members who can come along (not the patient), keyed by uid and
 *   labelled for the signed-in user. Empty until the circle and profiles are loaded.
 * @property attendeeIds the member uids currently selected as attendees.
 * @property isLoadingAttendees true until the member chips are loaded or the load failed.
 */
data class AddAppointmentUIState(
    val title: String = "",
    val note: String = "",
    val startTime: LocalTime = LocalTime.now().truncatedTo(ChronoUnit.MINUTES),
    val durationMinutes: Int = DEFAULT_DURATION_MINUTES,
    val reminders: AppointmentRemindersUIState = AppointmentRemindersUIState(),
    val repeat: AppointmentRepeatUIState = AppointmentRepeatUIState(),
    val isAdding: Boolean = false,
    @param:StringRes val errorMsgRes: Int? = null,
    val location: LocationUIState = LocationUIState(),
    val savedPlaceNamesById: Map<String, String> = emptyMap(),
    val attendeeOptions: Map<String, UiText> = emptyMap(),
    val attendeeIds: Set<String> = emptySet(),
    val isLoadingAttendees: Boolean = true,
) {
  /** The whole hours of [durationMinutes], shown in the duration picker. */
  val durationHourPart: Int
    get() = durationMinutes / MINUTES_PER_HOUR

  /**
   * The minutes of [durationMinutes] left after [durationHourPart], shown in the duration picker.
   */
  val durationMinutePart: Int
    get() = durationMinutes % MINUTES_PER_HOUR

  /**
   * Whether the event has a title, is not being added already, and has no typed place left
   * unpicked, so the button can be pressed.
   */
  val canAdd: Boolean
    get() = title.isNotBlank() && !isAdding && location.hasValidPlace
}

/** One-shot events sent by [AddAppointmentViewModel] to the add appointment screen. */
sealed interface AddAppointmentEvent {
  /** The appointment was saved, so the screen can tell its caller through `onAddEvent`. */
  data object Added : AddAppointmentEvent
}

/**
 * Holds the add appointment screen state.
 *
 * The screen asks for a title, a note, a start time, a duration, a place, who is coming, and how
 * the appointment repeats. This class also holds the reminders of the appointment and the state of
 * the "Add a reminder" popup. The signed-in member starts selected as an attendee when they are in
 * the circle (the patient is never listed). An empty [GeoLocation] is used when no place was
 * picked. The day comes from the calendar tap passed to [addAppointment]. Leaving the screen stays
 * in the composable: this class does not navigate.
 *
 * @param appointmentRepo The repository used to save the appointment.
 * @param authRepo The repository used to access the currently authenticated user.
 * @param profileRepo The repository used to load the authenticated user's profile and attendee
 *   member names.
 * @param activeCircleRepo The repository used to find the care circle the user is working in.
 * @param careCircleRepo The repository used to load that care circle for the appointment, its saved
 *   places, and its attendee members.
 * @param placeRepo The repository used to find real places from what the user types.
 * @param clock Gives the current time, the default start of the appointment, and the time zone it
 *   is saved in. Defaults to the phone's.
 */
open class AddAppointmentViewModel(
    private val appointmentRepo: AppointmentRepository =
        AppointmentRepositoryProvider.default.repository,
    private val authRepo: AuthRepository = AuthRepositoryProvider.default.repository,
    private val profileRepo: ProfileRepository = ProfileRepositoryProvider.default.repository,
    private val activeCircleRepo: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    private val careCircleRepo: CareCircleRepository =
        CareCircleRepositoryProvider.default.repository,
    private val placeRepo: PlaceSearchRepository = PlaceSearchRepositoryProvider.default.repository,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {
  private val _uiState =
      MutableStateFlow(
          AddAppointmentUIState(startTime = LocalTime.now(clock).truncatedTo(ChronoUnit.MINUTES))
      )

  /** The state shown by the add appointment screen. */
  val uiState: StateFlow<AddAppointmentUIState> = _uiState.asStateFlow()

  private val _events = Channel<AddAppointmentEvent>(Channel.BUFFERED)

  /** The one-shot events of the screen, such as [AddAppointmentEvent.Added]. */
  val events: Flow<AddAppointmentEvent> = _events.receiveAsFlow()

  /** The place field: what the user types, the places it matches, and the place picked. */
  private val locationField = LocationField(placeRepo, viewModelScope)

  /** The active circle's saved places that are real points on the map, keyed by id. */
  private var savedPlaces: Map<String, Place> = emptyMap()

  init {
    viewModelScope.launch {
      locationField.state.collect { location -> _uiState.update { it.copy(location = location) } }
    }
    loadCircleExtras()
  }

  /**
   * Adds [id] to the attendees, or removes them if already selected. Ids that aren't options are
   * ignored.
   */
  fun toggleAttendee(id: String) {
    _uiState.update { state ->
      if (id !in state.attendeeOptions) return@update state
      val updated = if (id in state.attendeeIds) state.attendeeIds - id else state.attendeeIds + id
      state.copy(attendeeIds = updated)
    }
  }

  /** Stores [title] as the title of the appointment. */
  fun setTitle(title: String) {
    _uiState.update { it.copy(title = title) }
  }

  /** Stores [note] as the note of the appointment. */
  fun setNote(note: String) {
    _uiState.update { it.copy(note = note) }
  }

  /** Stores [hour]:[minute] as the start time of the appointment. */
  fun setStartTime(hour: Int, minute: Int) {
    _uiState.update { it.copy(startTime = LocalTime.of(hour, minute)) }
  }

  /**
   * Stores [hours] h [minutes] as the duration of the appointment.
   *
   * Does nothing when the total is outside `1..[MAX_DURATION_MINUTES]` minutes.
   */
  fun setDuration(hours: Int, minutes: Int) {
    val durationMinutes = hours * MINUTES_PER_HOUR + minutes
    if (durationMinutes !in 1..MAX_DURATION_MINUTES) return
    _uiState.update { it.copy(durationMinutes = durationMinutes) }
  }

  /** Clears the current error message from the UI state. */
  fun clearErrorMsg() {
    _uiState.update { it.copy(errorMsgRes = null) }
  }

  // ---------- Reminders ----------

  /**
   * Opens the "Add a reminder" popup on [DEFAULT_REMINDER_DRAFT_MINUTES]. Does nothing when the
   * appointment already has [MAX_REMINDERS] reminders.
   */
  fun openReminderDraft() {
    updateReminders { reminders ->
      if (!reminders.canAdd) return@updateReminders reminders
      reminders.copy(draftMinutes = DEFAULT_REMINDER_DRAFT_MINUTES)
    }
  }

  /** Closes the "Add a reminder" popup without adding its reminder. */
  fun dismissReminderDraft() {
    updateReminders { it.copy(draftMinutes = null) }
  }

  /** Adds one [step] to the reminder of the popup. Does nothing when [step] can't go up. */
  fun increaseReminderDraft(step: ReminderStep) {
    changeReminderDraft(step::canIncrease, step::increase)
  }

  /** Removes one [step] from the reminder of the popup. Does nothing when [step] is at 0. */
  fun decreaseReminderDraft(step: ReminderStep) {
    changeReminderDraft(step::canDecrease, step::decrease)
  }

  /**
   * Adds the reminder of the popup to the list, the earliest first, and closes the popup. Does
   * nothing when that reminder is already in the list, or when the list is full.
   */
  fun confirmReminderDraft() {
    updateReminders { reminders ->
      val draft = reminders.draftMinutes
      if (draft == null || !reminders.canAdd || reminders.isDraftAlreadyAdded) {
        return@updateReminders reminders
      }
      AppointmentRemindersUIState(
          minutesBefore = (reminders.minutesBefore + draft).sortedDescending()
      )
    }
  }

  /** Removes the reminder that comes [minutesBefore] minutes before the start. */
  fun removeReminder(minutesBefore: Int) {
    updateReminders { it.copy(minutesBefore = it.minutesBefore - minutesBefore) }
  }

  // ---------- Repeat ----------

  /**
   * Turns the repeat of the appointment on or off, as [isRecurrent] says.
   *
   * Turning it on gives a series with no end date an end [DEFAULT_RECURRENCE_END_YEARS] year after
   * [startDate], so a new series ends by default. The caregiver can still remove the end
   * afterwards.
   *
   * @param isRecurrent whether the appointment repeats.
   * @param startDate the day of the first occurrence, the day clicked on the calendar.
   */
  fun setRecurrent(isRecurrent: Boolean, startDate: LocalDate) {
    updateRepeat {
      val untilDate =
          if (isRecurrent && it.untilDate == null) defaultUntilDate(startDate) else it.untilDate
      it.copy(isRecurrent = isRecurrent, untilDate = untilDate)
    }
  }

  /** Makes the series count in [unit]: days, weeks or months. */
  fun setRecurrenceUnit(unit: RecurrenceUnit) {
    updateRepeat { it.copy(unit = unit) }
  }

  /** Puts one more unit between two occurrences. Does nothing at [MAX_RECURRENCE_EVERY]. */
  fun increaseRecurrenceEvery() {
    updateRepeat { it.copy(every = (it.every + 1).coerceAtMost(MAX_RECURRENCE_EVERY)) }
  }

  /** Puts one unit less between two occurrences. Does nothing at [MIN_RECURRENCE_EVERY]. */
  fun decreaseRecurrenceEvery() {
    updateRepeat { it.copy(every = (it.every - 1).coerceAtLeast(MIN_RECURRENCE_EVERY)) }
  }

  /**
   * Removes the end date of the series when [noEnd] is true, so it repeats with no end. When it is
   * false, the series ends [DEFAULT_RECURRENCE_END_YEARS] year after [startDate] again.
   *
   * @param noEnd whether the series has no end date.
   * @param startDate the day of the first occurrence, the day clicked on the calendar.
   */
  fun setNoEndDate(noEnd: Boolean, startDate: LocalDate) {
    updateRepeat { it.copy(untilDate = if (noEnd) null else defaultUntilDate(startDate)) }
  }

  /**
   * Stores [untilDate] as the last day an occurrence may start on.
   *
   * A day before the appointment's day is refused when the appointment is saved, since the day of a
   * new appointment is only known then.
   */
  fun setUntilDate(untilDate: LocalDate) {
    updateRepeat { it.copy(untilDate = untilDate) }
  }

  // ---------- Saving ----------

  /**
   * Updates the place search typed by the user; it is looked up once they stop typing. Any place
   * picked before is dropped: the text no longer names it.
   *
   * @param query The text typed in the place field.
   */
  fun setPlaceQuery(query: String) {
    locationField.setQuery(query)
  }

  /**
   * Searches the typed place again after its search failed, e.g. once the network is back: the text
   * didn't change, so [setPlaceQuery] doesn't search it again.
   */
  fun retryPlaceSearch() {
    locationField.retry()
  }

  /**
   * Picks a real place as where the appointment takes place. The appointment stores the address as
   * the place name, so [FoundPlace.withAddressAsName] is applied here.
   *
   * @param place One of [LocationUIState.suggestions].
   */
  fun selectPlace(place: FoundPlace) {
    locationField.select(place.withAddressAsName())
  }

  /**
   * Picks one of the circle's saved places, or drops it if it was already picked. An unknown id is
   * ignored.
   *
   * @param placeId One of the keys of [AddAppointmentUIState.savedPlaceNamesById].
   */
  fun selectPlace(placeId: String) {
    val place = savedPlaces[placeId] ?: return
    locationField.toggleSaved(placeId, place.location.copy(placeName = place.name))
  }

  /**
   * Loads the active circle's saved places and the member chips for attendees. Saved places are
   * published as soon as the circle is read. A failure loading attendees only clears the loading
   * flag: the places stay, the place can still be searched, and the add reports its own errors.
   */
  private fun loadCircleExtras() {
    viewModelScope.launch {
      try {
        val circleId =
            findActiveCircleId(authRepo, profileRepo, activeCircleRepo).getOrNull()
                ?: run {
                  _uiState.update { it.copy(isLoadingAttendees = false) }
                  return@launch
                }
        val circle =
            careCircleRepo.getCircle(circleId).getOrNull()
                ?: run {
                  _uiState.update { it.copy(isLoadingAttendees = false) }
                  return@launch
                }
        savedPlaces = circle.pickablePlaces()
        _uiState.update {
          it.copy(savedPlaceNamesById = savedPlaces.mapValues { place -> place.value.name })
        }
        try {
          val candidateIds = circle.attendeeCandidateIds()
          val members = profileRepo.peopleOf(candidateIds)
          val viewerUid = authRepo.currentUser?.uid
          val options = circle.peopleOptions(candidateIds, members, viewerUid)
          val defaultAttendees =
              viewerUid?.takeIf { it in options.keys }?.let { setOf(it) }.orEmpty()
          _uiState.update {
            it.copy(
                attendeeOptions = options,
                attendeeIds = defaultAttendees,
                isLoadingAttendees = false,
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Loading the attendees failed", e)
          _uiState.update { it.copy(isLoadingAttendees = false) }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Loading the saved places or attendees failed", e)
        _uiState.update { it.copy(isLoadingAttendees = false) }
      }
    }
  }

  /**
   * Adds the typed event to the appointments of the active care circle, starting on [date] at
   * [AddAppointmentUIState.startTime] for [AddAppointmentUIState.durationMinutes].
   *
   * Does nothing while an earlier add is still running, while the title is empty, or while a typed
   * place was not picked: the screen already disables its button then
   * ([AddAppointmentUIState.canAdd]). When the appointment repeats, its end date can't be before
   * [date]. Any problem is shown through [AddAppointmentUIState.errorMsgRes]. On success,
   * [AddAppointmentEvent.Added] is sent.
   *
   * @param date the day of the appointment, the day clicked on the calendar. Today by default.
   */
  fun addAppointment(date: LocalDate = LocalDate.now(clock)) {
    val state = _uiState.value
    if (!state.canAdd) return
    if (state.repeat.endsBefore(date)) {
      fail(R.string.addAppointmentErrorUntilBeforeStart)
      return
    }

    val zone = clock.zone
    val appointment =
        Appointment(
            id = appointmentRepo.newId(),
            title = state.title,
            notes = state.note,
            startAt = date.atTime(state.startTime).toEpochMillis(zone),
            durationMinutes = state.durationMinutes,
            recurrence = state.repeat.toRecurrence(zone),
            location = state.location.pickedPlace ?: GeoLocation(),
            attendeeIds = state.attendeeIds.toList(),
            reminderMinutesBefore = state.reminders.minutesBefore,
        )

    _uiState.update { it.copy(isAdding = true) }
    viewModelScope.launch {
      try {
        val circleId =
            findActiveCircleId(authRepo, profileRepo, activeCircleRepo).getOrElse { error ->
              Log.e(TAG, "Reading the profile failed", error)
              fail(R.string.addAppointmentErrorAdd)
              return@launch
            }
        if (circleId == null) {
          fail(R.string.appointmentErrorNoCircle)
          return@launch
        }
        val circle =
            careCircleRepo.getCircle(circleId).getOrElse { error ->
              Log.e(TAG, "Loading the care circle failed", error)
              fail(R.string.addAppointmentErrorAdd)
              return@launch
            }
        appointmentRepo
            .addAppointment(circle, appointment)
            .onSuccess {
              _events.send(AddAppointmentEvent.Added)
              _uiState.update { it.copy(isAdding = false) }
            }
            .onFailure { error ->
              Log.e(TAG, "Adding the appointment failed", error)
              fail(errorMsgResOf(error))
            }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Adding the appointment failed", e)
        fail(R.string.addAppointmentErrorAdd)
      }
    }
  }

  // ---------- State helpers ----------

  /** Replaces the reminders section of the state with [change] of it. */
  private fun updateReminders(
      change: (AppointmentRemindersUIState) -> AppointmentRemindersUIState
  ) {
    _uiState.update { it.copy(reminders = change(it.reminders)) }
  }

  /** Replaces the repeat section of the state with [change] of it. */
  private fun updateRepeat(change: (AppointmentRepeatUIState) -> AppointmentRepeatUIState) {
    _uiState.update { it.copy(repeat = change(it.repeat)) }
  }

  /** The default last day of a series whose first occurrence is on [startDate]. */
  private fun defaultUntilDate(startDate: LocalDate): LocalDate =
      startDate.plusYears(DEFAULT_RECURRENCE_END_YEARS)

  /**
   * Replaces the reminder of the popup with [change] of it. Does nothing when the popup is closed,
   * or when [canChange] refuses it.
   */
  private fun changeReminderDraft(canChange: (Int) -> Boolean, change: (Int) -> Int) {
    updateReminders { reminders ->
      val draft = reminders.draftMinutes
      if (draft == null || !canChange(draft)) return@updateReminders reminders
      reminders.copy(draftMinutes = change(draft))
    }
  }

  // ---------- Errors ----------

  /**
   * The message to show for a failed add, one for each [AppointmentError] the repository can give.
   * Any other failure gets the generic message.
   */
  @StringRes
  private fun errorMsgResOf(error: Throwable): Int =
      when (error) {
        is AppointmentError.InvalidCircleId -> R.string.addAppointmentErrorInvalidCircle
        is AppointmentError.InvalidAppointmentId -> R.string.addAppointmentErrorInvalidId
        is AppointmentError.InvalidAppointment ->
            when (error.reason) {
              AppointmentValidationError.BLANK_TITLE -> R.string.addAppointmentErrorTitleEmpty
              AppointmentValidationError.MISSING_START -> R.string.addAppointmentErrorMissingStart
              AppointmentValidationError.INVALID_DURATION ->
                  R.string.addAppointmentErrorInvalidDuration
              AppointmentValidationError.INVALID_REMINDERS ->
                  R.string.addAppointmentErrorInvalidReminders
              AppointmentValidationError.INVALID_RECURRENCE ->
                  R.string.addAppointmentErrorInvalidRecurrence
            }
        is AppointmentError.NoPatient -> R.string.addAppointmentErrorNoPatient
        is AppointmentError.NotFound -> R.string.addAppointmentErrorNotFound
        is AppointmentError.NotAuthenticated -> R.string.appointmentErrorNotSignedIn
        is AppointmentError.PermissionDenied -> R.string.appointmentErrorPermissionDenied
        is AppointmentError.Unknown -> R.string.addAppointmentErrorAdd
        else -> R.string.addAppointmentErrorAdd
      }

  /** Stops the add and shows [errorMsgRes] as a message. */
  private fun fail(@StringRes errorMsgRes: Int) {
    _uiState.update { it.copy(isAdding = false, errorMsgRes = errorMsgRes) }
  }

  private companion object {
    const val TAG = "AddAppointmentViewModel"
  }
}
