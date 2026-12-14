// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.github.se.amber.R
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.appointment.occurrencesIn
import com.github.se.amber.model.calendar.dayWindow
import com.github.se.amber.model.calendar.toLocalDate
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS_PATIENT
import com.github.se.amber.ui.theme.PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.github.se.amber.ui.utils.DisplayInformation
import java.util.Locale

/**
 * Text style of the month and year at the top of the calendar.
 *
 * Patient screens need larger text than caregiver ones.
 *
 * @param isPatient Boolean indicating if the user viewing the calendar is a Patient.
 * @return the typography style to apply to the month and year.
 */
@Composable
internal fun calendarTitleTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge

/**
 * Text style of the names of the days of the week and of the day numbers of the calendar.
 *
 * Patient screens need larger text than caregiver ones.
 *
 * @param isPatient Boolean indicating if the user viewing the calendar is a Patient.
 * @return the typography style to apply to the weekday names and to the day numbers.
 */
@Composable
internal fun calendarBodyTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium

/**
 * Text style of the current date: the size of the other day numbers, in a title style (bolder than
 * body text), so today stands out by its weight and not only by its color.
 *
 * @param isPatient Boolean indicating if the user viewing the calendar is a Patient.
 * @return the typography style to apply to the number of the current date.
 */
@Composable
internal fun calendarTodayTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall

/**
 * The hint under the calendar. First a filled circle, the same as on a day with an appointment,
 * then "A circle marks an event". Under it, with the information icon, what a click on a day does:
 * a caregiver can also add an event, a patient can only see them.
 *
 * @param modifier modifier applied to the whole hint, for example its test tag.
 * @param isPatient Boolean indicating if the user viewing the calendar is a Patient. A patient
 *   gets larger text and a larger circle and icon, and the sentence without adding an event.
 */
@Composable
fun CalendarHint(modifier: Modifier = Modifier, isPatient: Boolean = true) {
  val style = calendarBodyTextStyle(isPatient)
  val size = calendarIconSize(isPatient)
  val color = MaterialTheme.colorScheme.onSurfaceVariant
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(PADDING_MINI)) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(PADDING_MINI),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      // Decorative: the sentence next to it says what it means.
      Box(
          modifier =
              Modifier.size(size)
                  .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape)
                  .testTag(CalendarTestTags.HINT_CIRCLE)
      )
      Text(text = stringResource(R.string.calendarHintCircle), style = style, color = color)
    }
    DisplayInformation(
        sentences =
            listOf(
                stringResource(
                    if (isPatient) R.string.calendarHintClickPatient
                    else R.string.calendarHintClickCaregiver
                )
            ),
        style = style,
        size = size,
        color = color,
    )
  }
}

/** Preview of [CalendarHint] for a caregiver. */
@Preview(showBackground = true)
@Composable
internal fun CalendarHintPreview() {
  AmberAppTheme { CalendarHint(isPatient = false) }
}

/**
 * Size of the month arrows of the calendar, and of the icons of the appointment details popup.
 *
 * @param isPatient Boolean indicating if the user viewing the calendar is a Patient.
 * @return the patient icon size for a patient, the caregiver icon size otherwise.
 */
internal fun calendarIconSize(isPatient: Boolean = true): Dp =
    if (isPatient) PATIENT_ICON_SIZE else CAREGIVER_ICON_SIZE

/**
 * Text style of the date line of the appointment details popup, the most important information
 * after the title.
 *
 * Patient screens need larger text than caregiver ones.
 *
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient.
 * @return the typography style to apply to the date of the appointment.
 */
@Composable
internal fun appointmentDetailsDateTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium

/**
 * Text style of the other lines of the appointment details popup: time, location, note and
 * reminders.
 *
 * Patient screens need larger text than caregiver ones.
 *
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient.
 * @return the typography style to apply to the lines of the popup.
 */
@Composable
internal fun appointmentDetailsTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge

/**
 * Space between two lines of the appointment details popup. Larger for a patient, so that the
 * larger lines stay easy to tell apart.
 *
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient.
 * @return the patient medium padding for a patient, the caregiver medium padding otherwise.
 */
internal fun appointmentDetailsSpacing(isPatient: Boolean = true): Dp =
    if (isPatient) PATIENT_PADDING_MEDIUM else CAREGIVER_PADDING_MEDIUM

/**
 * Thickness of the line between the location and the note of the appointment details popup. Thicker
 * for a patient, so that it stays visible next to the larger lines.
 *
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient.
 * @return the patient divider thickness for a patient, the caregiver one otherwise.
 */
internal fun appointmentDetailsDividerThickness(isPatient: Boolean = true): Dp =
    if (isPatient) DIVIDER_THICKNESS_PATIENT else DIVIDER_THICKNESS

/**
 * Lays out the days of [month] as the cells of a calendar grid, week after week.
 *
 * @param month the month to lay out.
 * @param firstDayOfWeek the day shown in the first column (Monday in France, Sunday in the US...).
 * @return the cells, row by row. A cell is the day of the month, or null for an empty cell before
 *   the first day or after the last one. The size is always a multiple of the number of days in a
 *   week.
 */
internal fun calendarCells(
    month: YearMonth = YearMonth.now(),
    firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
): List<Int?> {
  val daysInWeek = DayOfWeek.entries.size

  // Represent the empty cells before the 1st.
  // In other words, how many columns the 1st is after the first column.
  // DayOfWeek values go from 1 (Monday) to 7 (Sunday). The difference can be negative
  // (a month starting on a Monday, with Sunday as first column), so daysInWeek is added before
  // the modulo to get a value between 0 and 6.
  val leadingBlanks =
      (month.atDay(1).dayOfWeek.value - firstDayOfWeek.value + daysInWeek) % daysInWeek
  val days: List<Int?> = List(month.lengthOfMonth()) { it + 1 }
  val beforeFirstDay: List<Int?> = List(leadingBlanks) { null }

  // Empty cells after the last day, to complete the last week.
  val trailingBlanks = (daysInWeek - (leadingBlanks + days.size) % daysInWeek) % daysInWeek
  val afterLastDay: List<Int?> = List(trailingBlanks) { null }

  return beforeFirstDay + days + afterLastDay
}

/**
 * The days of [month] on which at least one of the [appointments] starts. Only the start counts: an
 * appointment ending after midnight does not mark the next day.
 *
 * @param appointments the appointments to look at. Those starting in another month are ignored.
 * @param month the month to look at.
 * @param zone the time zone the days are counted in. Defaults to the phone's.
 * @return the days of the month (1 to 31) that have an appointment.
 */
internal fun appointmentDays(
    appointments: List<Appointment> = emptyList(),
    month: YearMonth = YearMonth.now(),
    zone: ZoneId = ZoneId.systemDefault(),
): Set<Int> {
  val window = dayWindow(month.atDay(1), month.lengthOfMonth(), zone)
  return appointments
      .asSequence()
      .flatMap { it.occurrencesIn(window) }
      .map { it.startAt.toLocalDate(zone) }
      .filter { YearMonth.from(it) == month }
      .map { it.dayOfMonth }
      .toSet()
}

/**
 * The day of an appointment, written in full as the language of [locale] writes it, with a capital
 * first letter ("Monday, November 30, 2026" / "Lundi 30 novembre 2026").
 *
 * @param dateTime when the appointment starts.
 * @param locale the app language.
 * @return the day, to show under the title of the appointment.
 */
internal fun appointmentDateText(
    dateTime: LocalDateTime = LocalDateTime.now(),
    locale: Locale = Locale.getDefault(),
): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
        .withLocale(locale)
        .format(dateTime)
        // e.g. lowercase in French ("lundi"), which looks wrong at the start of a line.
        .replaceFirstChar { it.titlecase(locale) }

/**
 * The day, month and year of [date], as the language of [locale] writes them, without the day of
 * the week ("December 4, 2026" / "4 décembre 2026").
 *
 * @param date the day to write.
 * @param locale the app language.
 * @return the day, month and year.
 */
internal fun dayMonthYearText(
    date: LocalDate = LocalDate.now(),
    locale: Locale = Locale.getDefault(),
): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(date)

/**
 * The clock time of [dateTime], as the language of [locale] writes it ("10:00 AM" / "10:00").
 *
 * @param dateTime the time to write.
 * @param locale the app language.
 * @return the clock time, without the day.
 */
internal fun appointmentClockText(
    dateTime: LocalDateTime = LocalDateTime.now(),
    locale: Locale = Locale.getDefault(),
): String = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(dateTime)

/**
 * The end of an appointment, as the language of [locale] writes it. It is the clock time alone when
 * the appointment ends on the day it starts. Otherwise the day is written too, so that an
 * appointment ending after midnight isn't read as ending before it starts.
 *
 * @param start when the appointment starts.
 * @param end when the appointment ends.
 * @param locale the app language.
 * @return the end, to show after the start time.
 */
internal fun appointmentEndText(
    start: LocalDateTime = LocalDateTime.now(),
    end: LocalDateTime = start,
    locale: Locale = Locale.getDefault(),
): String = appointmentTimeOnDayText(end, start.toLocalDate(), locale)

/**
 * A time of an appointment shown on [day], as the language of [locale] writes it. It is the clock
 * time alone when it falls on [day] ("10:00 AM" / "10:00"). Otherwise the day is written too ("Dec
 * 5, 2026, 1:00 AM" / "5 déc. 2026, 01:00"), so that an appointment starting the day before or
 * ending the day after isn't read as fitting inside [day].
 *
 * @param dateTime the time to write.
 * @param day the day the time is shown on.
 * @param locale the app language.
 * @return the time, with its day when it isn't [day].
 */
internal fun appointmentTimeOnDayText(
    dateTime: LocalDateTime = LocalDateTime.now(),
    day: LocalDate = dateTime.toLocalDate(),
    locale: Locale = Locale.getDefault(),
): String =
    if (dateTime.toLocalDate() == day) appointmentClockText(dateTime, locale)
    else
        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(locale)
            .format(dateTime)
