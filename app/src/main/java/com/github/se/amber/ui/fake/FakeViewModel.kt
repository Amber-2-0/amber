// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.fake

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.github.se.amber.R
import com.github.se.amber.data.appointment.reminder.AppointmentReminderNotifier
import com.github.se.amber.data.appointment.reminder.ReminderNotification
import com.github.se.amber.data.appointment.reminder.hasNotificationPermission
import com.github.se.amber.data.appointment.reminder.reminderText
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.calendar.AddAppointmentViewModel
import com.github.se.amber.ui.calendar.reminder.DEFAULT_REMINDER_DRAFT_MINUTES
import com.github.se.amber.ui.calendar.reminder.REMINDER_MINUTE_STEP
import com.github.se.amber.ui.calendar.reminder.ReminderStep
import com.github.se.amber.ui.caregiver.upload.audios.UploadAudioViewModel
import com.github.se.amber.ui.caregiver.upload.media.MediaUIState
import com.github.se.amber.ui.caregiver.upload.media.MediaViewModel
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.utils.UiText
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

// =================================================================================================
// Demo values: change them here.
//
// One group per fake button. The texts are written here in English only, on purpose: these
// buttons are only for the presentation.
// =================================================================================================

/** The reminder notification sent by [FakeNotificationButton]. */
object FakeNotificationValues {
  /** The made-up appointment's title, as the notification shows it. */
  const val APPOINTMENT_TITLE = "Lunch at Priya's"

  /** The people who come along, shown as "with …". */
  val OTHER_NAMES = listOf("Alice")

  /** The name of the notification channel, shown in the phone's settings of the app. */
  const val CHANNEL_NAME = "Demo reminders"
}

/**
 * The lunch filled in by [FakePrefillAppointmentButton]. Its day is the day opened on the calendar,
 * so open the form from today. The patient is linked by the app itself.
 */
object FakeAppointmentValues {
  const val TITLE = "Lunch at Priya's"

  /** The note. */
  const val NOTE = "Alice will be there too"

  /**
   * The saved place picked as where it takes place: the first saved place whose name contains this,
   * ignoring upper and lower case. [FALLBACK_PLACE] is picked if no saved place matches.
   */
  const val SAVED_PLACE_NAME = "Priya"

  /**
   * Where it takes place when no saved place matches [SAVED_PLACE_NAME]: Saint-Sulpice, where Priya
   * lives. Nothing has to be saved before the demo. The point comes from OpenStreetMap.
   */
  val FALLBACK_PLACE = GeoLocation(lat = 46.5100832, lng = 6.5580607, placeName = "Saint-Sulpice")

  /**
   * When it starts: this many minutes after the button is tapped, rounded up to
   * [START_ROUNDING_MINUTES]. Tapped at 14:02, it starts at 14:25.
   */
  const val START_MINUTES_FROM_NOW = 20L
  const val START_ROUNDING_MINUTES = 5

  /** How long it lasts: 1 hour. Between 1 minute and the screen's maximum. */
  const val DURATION_HOURS = 1
  const val DURATION_MINUTES = 0

  /**
   * Its reminders, in minutes before the start: 15 minutes. They replace the reminders already
   * there. Each must be a whole number of 15 minutes, at most 7 days, and at most 5 of them.
   */
  val REMINDERS = listOf(15)
}

/** The photo form filled in by [FakePrefillPictureButton]. The photo itself is taken by hand. */
object FakePictureValues {
  const val DESCRIPTION = "Priya's visit"

  /** When it was taken: the day of the presentation, whatever day the button is tapped. */
  val DATE: LocalDate = LocalDate.of(2026, 12, 18)

  /** Where it was taken. */
  val PLACE = GeoLocation(lat = 46.52346, lng = 6.56401, placeName = "SwissTech Convention Center")

  /**
   * Who is in it, by the name the people list shows: their nickname, or else their first name.
   * Upper and lower case are ignored. A name with no one in the circle is skipped.
   */
  val PEOPLE = listOf("Priya", "Charlotte", "EPFL audience")
}

/** The voice form filled in by [FakePrefillAudioButton]. The recording itself is made by hand. */
object FakeAudioValues {
  const val DESCRIPTION = "Lunch on Sunday with Alice"

  /** When it was recorded: the same day as the photo, since both are made in the same scene. */
  val DATE: LocalDate = FakePictureValues.DATE

  /** Where it was recorded: the same place as the photo. */
  val PLACE = FakePictureValues.PLACE

  /** Who is in it, matched like [FakePictureValues.PEOPLE]. */
  val PEOPLE = listOf("Priya", "Charlotte", "Alice")
}

// ---------- Appointment ----------

/**
 * Fills the add appointment form with the lunch of [FakeAppointmentValues], for the presentation:
 * title, note, start time, duration, the place, and the reminders, in place of those already there.
 * The repetition keeps its default. The form is filled through the screen's own setters, so it is
 * checked and saved like one filled by hand.
 *
 * @param viewModel the view model of the add appointment screen.
 * @param now the time the button is tapped, which sets the start.
 */
fun prefillFakeAppointment(viewModel: AddAppointmentViewModel, now: LocalTime = LocalTime.now()) {
  viewModel.setTitle(FakeAppointmentValues.TITLE)
  viewModel.setNote(FakeAppointmentValues.NOTE)
  val start = fakeAppointmentStart(now)
  viewModel.setStartTime(start.hour, start.minute)
  viewModel.setDuration(
      FakeAppointmentValues.DURATION_HOURS,
      FakeAppointmentValues.DURATION_MINUTES,
  )
  pickPlace(viewModel)
  viewModel.dismissReminderDraft()
  viewModel.uiState.value.reminders.minutesBefore.forEach(viewModel::removeReminder)
  FakeAppointmentValues.REMINDERS.forEach { addReminder(viewModel, it) }
}

/**
 * [FakeAppointmentValues.START_MINUTES_FROM_NOW] minutes after [now], rounded up to
 * [FakeAppointmentValues.START_ROUNDING_MINUTES]. Close to midnight it goes over to the next
 * morning, while the day stays the one opened on the calendar.
 */
internal fun fakeAppointmentStart(now: LocalTime): LocalTime =
    fakeAppointmentStart(LocalDate.ofEpochDay(0).atTime(now)).toLocalTime()

/**
 * The same start as for a [LocalTime], with its day: close to midnight it is the next day. The
 * reminder banner uses it, so it shows the same time as the lunch on the calendar.
 */
internal fun fakeAppointmentStart(now: LocalDateTime): LocalDateTime {
  val start = now.plusMinutes(FakeAppointmentValues.START_MINUTES_FROM_NOW)
  val rounding = FakeAppointmentValues.START_ROUNDING_MINUTES
  val extra = (rounding - start.minute % rounding) % rounding
  return start.truncatedTo(ChronoUnit.MINUTES).plusMinutes(extra.toLong())
}

/**
 * Picks the first saved place whose name contains [FakeAppointmentValues.SAVED_PLACE_NAME],
 * ignoring case. If none does, for example while the saved places are still loading, it picks
 * [FakeAppointmentValues.FALLBACK_PLACE] instead. A saved place already picked stays picked:
 * picking it again would drop it.
 */
private fun pickPlace(viewModel: AddAppointmentViewModel) {
  val state = viewModel.uiState.value
  val placeId =
      state.savedPlaceNamesById.entries
          .firstOrNull {
            it.value.contains(FakeAppointmentValues.SAVED_PLACE_NAME, ignoreCase = true)
          }
          ?.key
  when {
    placeId == null -> viewModel.selectPlace(FakeAppointmentValues.FALLBACK_PLACE)
    state.location.selectedPlaceId != placeId -> viewModel.selectPlace(placeId)
  }
}

/**
 * Adds a reminder [minutesBefore] minutes before the start, through the "Add a reminder" popup's
 * own steps, as if its buttons were clicked: the popup starts on [DEFAULT_REMINDER_DRAFT_MINUTES],
 * the days go back to 0, then each column goes up to its share of [minutesBefore]. It all happens
 * before the screen is drawn again, so the popup never shows.
 *
 * @param minutesBefore a whole number of [REMINDER_MINUTE_STEP] minutes, as the popup allows.
 */
private fun addReminder(viewModel: AddAppointmentViewModel, minutesBefore: Int) {
  viewModel.openReminderDraft()
  repeat(DEFAULT_REMINDER_DRAFT_MINUTES / MINUTES_PER_DAY) {
    viewModel.decreaseReminderDraft(ReminderStep.DAYS)
  }
  repeat(minutesBefore / MINUTES_PER_DAY) { viewModel.increaseReminderDraft(ReminderStep.DAYS) }
  repeat(minutesBefore % MINUTES_PER_DAY / MINUTES_PER_HOUR) {
    viewModel.increaseReminderDraft(ReminderStep.HOURS)
  }
  repeat(minutesBefore % MINUTES_PER_HOUR / REMINDER_MINUTE_STEP) {
    viewModel.increaseReminderDraft(ReminderStep.MINUTES)
  }
  viewModel.confirmReminderDraft()
}

// ---------- Photo and voice ----------

/**
 * Fills the photo form with [FakePictureValues], for the presentation. See [prefillFakeMemory] for
 * what is filled. The photo itself is not set.
 *
 * @param viewModel the view model of the picture upload screen.
 * @param date the photo's date.
 */
fun prefillFakePicture(
    viewModel: UploadPictureViewModel,
    date: LocalDate = FakePictureValues.DATE,
) {
  prefillFakeMemory(
      viewModel = viewModel,
      description = FakePictureValues.DESCRIPTION,
      date = date,
      place = FakePictureValues.PLACE,
      people = FakePictureValues.PEOPLE,
  )
}

/**
 * Fills the voice form with [FakeAudioValues], for the presentation. See [prefillFakeMemory] for
 * what is filled. The recording itself is not set.
 *
 * @param viewModel the view model of the audio upload screen.
 * @param date the recording's date.
 */
fun prefillFakeAudio(viewModel: UploadAudioViewModel, date: LocalDate = FakeAudioValues.DATE) {
  prefillFakeMemory(
      viewModel = viewModel,
      description = FakeAudioValues.DESCRIPTION,
      date = date,
      place = FakeAudioValues.PLACE,
      people = FakeAudioValues.PEOPLE,
  )
}

/**
 * Fills the fields every upload screen shares: description, [date], the place, and the [people]
 * found in the circle, by name. The media file is left as it is: the presenter records or takes it
 * by hand. The form is filled through the screen's own setters, so it is checked and saved like one
 * filled by hand.
 *
 * People already tagged stay tagged. No one is tagged while the circle's people are still loading.
 *
 * @param viewModel the view model of the upload screen.
 * @param description the memory's description.
 * @param date the memory's date.
 * @param place where it happened, with the name the place field shows.
 * @param people the names to tag, as the people list shows them. Case is ignored.
 */
private fun <S : MediaUIState<S>> prefillFakeMemory(
    viewModel: MediaViewModel<S>,
    description: String,
    date: LocalDate,
    place: GeoLocation,
    people: List<String>,
) {
  viewModel.setDescription(description)
  viewModel.setDate(MemoryDate(year = date.year, month = date.month, day = date.dayOfMonth))
  viewModel.selectPlace(place)
  val alreadyShown = viewModel.uiState.value.common.shownIds
  viewModel.involvedOptions.value
      .filter { (id, label) ->
        id !in alreadyShown &&
            label is UiText.Dynamic &&
            people.any { it.equals(label.value.trim(), ignoreCase = true) }
      }
      .keys
      .forEach(viewModel::toggleShownId)
}

// ---------- Notification ----------

/**
 * Sends the made-up appointment reminder of [FakeNotificationValues] at once, for the presentation.
 * Nothing is read from or written to the database: the reminder only exists in the notification.
 *
 * @param notifier shows the reminder. The app uses [AndroidFakeReminderNotifier].
 * @param clock gives the current time, which sets the appointment's start.
 */
class FakeViewModel(
    private val notifier: AppointmentReminderNotifier,
    private val clock: Clock = Clock.systemDefaultZone(),
) : ViewModel() {

  /**
   * Shows a reminder for an appointment that starts at the same time as the lunch filled in by
   * [prefillFakeAppointment] when tapped now. Each call shows a new notification, so the demo can
   * be repeated without clearing the old one.
   */
  fun sendFakeReminder() {
    val now = LocalDateTime.now(clock)
    notifier.show(
        ReminderNotification(
            tag = "$TAG_PREFIX${clock.millis()}",
            title = FakeNotificationValues.APPOINTMENT_TITLE,
            start = fakeAppointmentStart(now),
            today = now.toLocalDate(),
            otherNames = FakeNotificationValues.OTHER_NAMES,
        )
    )
  }

  companion object {
    /** Starts the tag of every made-up reminder, so they never replace a real one. */
    const val TAG_PREFIX = "fake-reminder-"

    val Factory = viewModelFactory {
      initializer { FakeViewModel(AndroidFakeReminderNotifier(this[APPLICATION_KEY]!!)) }
    }
  }
}

/**
 * Shows the made-up reminder like a real one: same title, text, icon and tap action. It uses its
 * own channel with high importance, so Android also shows it as a banner on top of the app while
 * Amber is open. The real reminder channel has default importance and only shows in the status bar.
 *
 * It shows nothing without the notification permission.
 *
 * @param context any context of the app. Only the application context is kept.
 */
class AndroidFakeReminderNotifier(context: Context) : AppointmentReminderNotifier {

  private val context = context.applicationContext
  private val manager = this.context.getSystemService(NotificationManager::class.java)

  override fun show(reminder: ReminderNotification) {
    if (!hasNotificationPermission(context)) return
    // A channel's importance cannot change after it is created, hence a channel of its own
    manager.createNotificationChannel(
        NotificationChannel(
            CHANNEL_ID,
            FakeNotificationValues.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH,
        )
    )
    val openApp =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
          PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
    val text = reminderText(context, reminder)
    val notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.amber_logomark)
            .setContentTitle(context.getString(R.string.appointmentReminderTitle))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
    manager.notify(reminder.tag, NOTIFICATION_ID, notification)
  }

  companion object {
    /** The channel of the made-up reminders, apart from the real ones. */
    const val CHANNEL_ID = "fake-reminders"

    /** Each made-up reminder has its own tag, so they can share an id. */
    const val NOTIFICATION_ID = 1
  }
}
