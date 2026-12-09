// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS_PATIENT
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests [calendarCells]: the layout of a month in a grid; [calendarIconSize]; the appointment
 * details popup: [appointmentDateText], [appointmentClockText] and [appointmentEndText];
 * [appointmentDetailsSpacing] and [appointmentDetailsDividerThickness];the day popup:
 * [dayMonthYearText] and [appointmentTimeOnDayText]; and [appointmentDays]: the days that have an
 * appointment.
 */
class CalendarUtilsTest {
  // ---------- dayMonthYearText ----------

  @Test
  fun dayMonthYearTextIsTheDayMonthAndYearInEnglish() {
    assertEquals("December 4, 2026", dayMonthYearText(LocalDate.of(2026, 12, 4), Locale.US))
  }

  @Test
  fun dayMonthYearTextIsTheDayMonthAndYearInFrench() {
    assertEquals("4 décembre 2026", dayMonthYearText(LocalDate.of(2026, 12, 4), Locale.FRENCH))
  }

  @Test
  fun dayMonthYearTextUsesThePhoneLanguageByDefault() {
    val day = LocalDate.of(2026, 12, 4)
    assertEquals(dayMonthYearText(day, Locale.getDefault()), dayMonthYearText(day))
  }

  @Test
  fun dayMonthYearTextWithoutParametersIsWritten() {
    assertTrue(dayMonthYearText().isNotBlank())
  }

  // ---------- appointmentDateText ----------

  // Monday 30 November 2026, 10:00.
  private val appointmentStart = LocalDateTime.of(2026, 11, 30, 10, 0)

  @Test
  fun dateTextIsTheFullDayWithACapitalInFrench() {
    assertEquals("Lundi 30 novembre 2026", appointmentDateText(appointmentStart, Locale.FRENCH))
  }

  @Test
  fun dateTextFollowsTheLanguage() {
    assertNotEquals(
        appointmentDateText(appointmentStart, Locale.FRENCH),
        appointmentDateText(appointmentStart, Locale.US),
    )
  }

  // ---------- appointmentClockText ----------

  @Test
  fun clockTextIsTheTimeAloneInFrench() {
    assertEquals("10:00", appointmentClockText(appointmentStart, Locale.FRENCH))
  }

  // ---------- appointmentEndText ----------

  @Test
  fun endTextIsTheClockTimeWhenItEndsTheSameDay() {
    val end = appointmentStart.plusHours(1)
    assertEquals(
        appointmentClockText(end, Locale.FRENCH),
        appointmentEndText(appointmentStart, end, Locale.FRENCH),
    )
  }

  @Test
  fun endTextHasTheDayWhenItEndsAnotherDay() {
    // Ends on Tuesday 1 December 2026 at 01:00: the medium date, then the short time.
    assertEquals(
        "1 déc. 2026 01:00",
        appointmentEndText(appointmentStart, appointmentStart.plusHours(15), Locale.FRENCH),
    )
  }

  // ---------- appointmentTimeOnDayText ----------

  @Test
  fun timeOnDayIsTheClockTimeWhenItIsOnThatDay() {
    assertEquals(
        appointmentClockText(appointmentStart, Locale.FRENCH),
        appointmentTimeOnDayText(appointmentStart, appointmentStart.toLocalDate(), Locale.FRENCH),
    )
  }

  @Test
  fun timeOnDayHasTheDayWhenItIsTheDayBefore() {
    // Monday 30 November 2026 at 10:00, shown on the popup of Tuesday 1 December.
    assertEquals(
        "30 nov. 2026 10:00",
        appointmentTimeOnDayText(appointmentStart, LocalDate.of(2026, 12, 1), Locale.FRENCH),
    )
  }

  @Test
  fun timeOnDayIsOnItsOwnDayByDefault() {
    assertEquals(
        appointmentClockText(appointmentStart, Locale.FRENCH),
        appointmentTimeOnDayText(dateTime = appointmentStart, locale = Locale.FRENCH),
    )
  }

  @Test
  fun timeOnDayUsesThePhoneLanguageByDefault() {
    val day = LocalDate.of(2026, 12, 1)
    assertEquals(
        appointmentTimeOnDayText(appointmentStart, day, Locale.getDefault()),
        appointmentTimeOnDayText(appointmentStart, day),
    )
  }

  @Test
  fun timeOnDayWithoutParametersIsWritten() {
    assertTrue(appointmentTimeOnDayText().isNotBlank())
  }

  // ---------- Defaults of the formatting helpers ----------

  @Test
  fun dateTextUsesThePhoneLanguageByDefault() {
    assertEquals(
        appointmentDateText(appointmentStart, Locale.getDefault()),
        appointmentDateText(appointmentStart),
    )
  }

  @Test
  fun dateTextWithoutParametersIsWritten() {
    assertTrue(appointmentDateText().isNotBlank())
  }

  @Test
  fun clockTextUsesThePhoneLanguageByDefault() {
    assertEquals(
        appointmentClockText(appointmentStart, Locale.getDefault()),
        appointmentClockText(appointmentStart),
    )
  }

  @Test
  fun clockTextWithoutParametersIsWritten() {
    assertTrue(appointmentClockText().isNotBlank())
  }

  @Test
  fun endTextEndsAtTheStartByDefault() {
    assertEquals(
        appointmentClockText(appointmentStart, Locale.FRENCH),
        appointmentEndText(start = appointmentStart, locale = Locale.FRENCH),
    )
  }

  @Test
  fun endTextUsesThePhoneLanguageByDefault() {
    val end = appointmentStart.plusHours(15)
    assertEquals(
        appointmentEndText(appointmentStart, end, Locale.getDefault()),
        appointmentEndText(appointmentStart, end),
    )
  }

  @Test
  fun endTextWithoutParametersIsWritten() {
    assertTrue(appointmentEndText().isNotBlank())
  }

  // ---------- calendarCells ----------

  // November 2026 has 30 days and starts on a Sunday.
  private val november = YearMonth.of(2026, 11)

  @Test
  fun sundayFirstMonthStartingOnSundayHasNoLeadingBlank() {
    assertEquals(1, calendarCells(november, DayOfWeek.SUNDAY).first())
  }

  @Test
  fun mondayFirstMonthStartingOnSundayHasSixLeadingBlanks() {
    assertEquals(6, calendarCells(november, DayOfWeek.MONDAY).takeWhile { it == null }.size)
  }

  @Test
  fun sizeIsAMultipleOfAWeek() {
    assertEquals(0, calendarCells(november, DayOfWeek.MONDAY).size % DayOfWeek.entries.size)
  }

  @Test
  fun sundayFirstNovemberFillsFiveWeeks() {
    assertEquals(35, calendarCells(november, DayOfWeek.SUNDAY).size)
  }

  @Test
  fun mondayFirstNovemberFillsSixWeeks() {
    assertEquals(42, calendarCells(november, DayOfWeek.MONDAY).size)
  }

  @Test
  fun sundayFirstMonthStartingOnMondayHasOneLeadingBlank() {
    // February 2027 starts on a Monday: the difference with Sunday is negative (1 - 7), which is
    // the case that needs the + daysInWeek before the modulo.
    assertEquals(
        listOf(null, 1),
        calendarCells(YearMonth.of(2027, 2), DayOfWeek.SUNDAY).take(2),
    )
  }

  @Test
  fun sundayFirstMonthStartingOnMondayFillsFiveWeeks() {
    assertEquals(35, calendarCells(YearMonth.of(2027, 2), DayOfWeek.SUNDAY).size)
  }

  @Test
  fun everyDayOfTheMonthAppearsOnce() {
    assertEquals((1..30).toList(), calendarCells(november, DayOfWeek.MONDAY).filterNotNull())
  }

  @Test
  fun leapFebruaryHasTwentyNineDays() {
    assertEquals(29, calendarCells(YearMonth.of(2028, 2), DayOfWeek.MONDAY).filterNotNull().size)
  }

  @Test
  fun nonLeapFebruaryStartingOnFirstColumnFillsFourWeeks() {
    // February 2027 has 28 days and starts on a Monday.
    assertEquals(28, calendarCells(YearMonth.of(2027, 2), DayOfWeek.MONDAY).size)
  }

  // ---------- default parameters ----------

  @Test
  fun defaultMonthIsTheCurrentMonth() {
    assertEquals(
        calendarCells(YearMonth.now(), DayOfWeek.SUNDAY),
        calendarCells(firstDayOfWeek = DayOfWeek.SUNDAY),
    )
  }

  @Test
  fun defaultFirstDayOfWeekIsMonday() {
    assertEquals(calendarCells(november, DayOfWeek.MONDAY), calendarCells(november))
  }

  @Test
  fun withoutParametersUsesBothDefaults() {
    assertEquals(calendarCells(YearMonth.now(), DayOfWeek.MONDAY), calendarCells())
  }

  // ---------- calendarIconSize ----------

  @Test
  fun iconSizeIsThePatientOneByDefault() {
    assertEquals(PATIENT_ICON_SIZE, calendarIconSize())
  }

  @Test
  fun iconSizeOfAPatientIsThePatientIconSize() {
    assertEquals(PATIENT_ICON_SIZE, calendarIconSize(isPatient = true))
  }

  @Test
  fun iconSizeOfACaregiverIsTheCaregiverIconSize() {
    assertEquals(CAREGIVER_ICON_SIZE, calendarIconSize(isPatient = false))
  }

  // ---------- appointmentDetailsSpacing ----------

  @Test
  fun detailsSpacingDependsOnTheUser() {
    assertEquals(PATIENT_PADDING_MEDIUM, appointmentDetailsSpacing(isPatient = true))
    assertEquals(CAREGIVER_PADDING_MEDIUM, appointmentDetailsSpacing(isPatient = false))
    assertEquals(PATIENT_PADDING_MEDIUM, appointmentDetailsSpacing())
  }

  // ---------- appointmentDetailsDividerThickness ----------

  @Test
  fun dividerThicknessDependsOnTheUser() {
    assertEquals(DIVIDER_THICKNESS_PATIENT, appointmentDetailsDividerThickness(isPatient = true))
    assertEquals(DIVIDER_THICKNESS, appointmentDetailsDividerThickness(isPatient = false))
    assertEquals(DIVIDER_THICKNESS_PATIENT, appointmentDetailsDividerThickness())
  }

  // ---------- appointmentDays ----------

  private fun appointmentAt(start: LocalDateTime, minutes: Int = 60) =
      Appointment(
          startAt = start.toInstant(ZoneOffset.UTC).toEpochMilli(),
          lastEndAt = start.plusMinutes(minutes.toLong()).toInstant(ZoneOffset.UTC).toEpochMilli(),
          durationMinutes = minutes,
      )

  private fun daysInNovember(vararg appointments: Appointment) =
      appointmentDays(appointments.toList(), november, ZoneOffset.UTC)

  @Test
  fun noAppointmentGivesNoDay() {
    assertEquals(emptySet<Int>(), daysInNovember())
  }

  @Test
  fun eachDayWithAnAppointmentIsGiven() {
    val days =
        daysInNovember(
            appointmentAt(LocalDateTime.of(2026, 11, 12, 9, 0)),
            appointmentAt(LocalDateTime.of(2026, 11, 20, 9, 0)),
        )
    assertEquals(setOf(12, 20), days)
  }

  @Test
  fun twoAppointmentsOnTheSameDayGiveThatDayOnce() {
    val days =
        daysInNovember(
            appointmentAt(LocalDateTime.of(2026, 11, 12, 9, 0)),
            appointmentAt(LocalDateTime.of(2026, 11, 12, 15, 0)),
        )
    assertEquals(setOf(12), days)
  }

  @Test
  fun theFirstAndLastDaysOfTheMonthAreIncluded() {
    val days =
        daysInNovember(
            appointmentAt(LocalDateTime.of(2026, 11, 1, 0, 0)),
            appointmentAt(LocalDateTime.of(2026, 11, 30, 23, 0)),
        )
    assertEquals(setOf(1, 30), days)
  }

  @Test
  fun anAppointmentOfAnotherMonthIsIgnored() {
    val days = daysInNovember(appointmentAt(LocalDateTime.of(2026, 12, 12, 9, 0)))
    assertEquals(emptySet<Int>(), days)
  }

  @Test
  fun anAppointmentEndingAfterMidnightOnlyGivesItsStartDay() {
    val days = daysInNovember(appointmentAt(LocalDateTime.of(2026, 11, 12, 23, 30)))
    assertEquals(setOf(12), days)
  }

  @Test
  fun anAppointmentStartedInThePreviousMonthIsIgnored() {
    val days = daysInNovember(appointmentAt(LocalDateTime.of(2026, 10, 31, 23, 30)))
    assertEquals(emptySet<Int>(), days)
  }

  @Test
  fun theDayIsCountedInTheGivenZone() {
    // 23:30 UTC on the 12th is already the 13th one hour east.
    val appointment = appointmentAt(LocalDateTime.of(2026, 11, 12, 23, 30))
    val days = appointmentDays(listOf(appointment), november, ZoneOffset.ofHours(1))
    assertEquals(setOf(13), days)
  }

  @Test
  fun byDefaultTheDaysOfTheCurrentMonthInThePhoneZoneAreGiven() {
    val today = LocalDate.now()
    val noon = today.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val appointment = Appointment(startAt = noon, durationMinutes = 60)
    assertEquals(setOf(today.dayOfMonth), appointmentDays(listOf(appointment)))
  }

  @Test
  fun withoutAnyParameterThereIsNoDay() {
    assertEquals(emptySet<Int>(), appointmentDays())
  }

  /**
   * Tests [calendarTitleTextStyle], [calendarBodyTextStyle], [appointmentDetailsDateTextStyle] and
   * [appointmentDetailsTextStyle].
   *
   * The theme used here gives a different size to every style. A helper that returns the wrong
   * style therefore always fails, which would not be the case with the default sizes if two of them
   * were equal. The tests compare the whole style, not only its size.
   */
  @RunWith(RobolectricTestRunner::class)
  class CalendarTextStyleTest {

    @get:Rule val composeTestRule = createComposeRule()

    // Every style the helpers can return has its own size.
    private val testTypography =
        Typography(
            titleLarge = TextStyle(fontSize = 21.sp),
            headlineMedium = TextStyle(fontSize = 22.sp),
            bodyMedium = TextStyle(fontSize = 23.sp),
            bodyLarge = TextStyle(fontSize = 24.sp),
            headlineSmall = TextStyle(fontSize = 25.sp),
            titleMedium = TextStyle(fontSize = 26.sp),
        )

    /**
     * Asserts that [style], read inside [testTypography], is the style [expected] picks in that
     * same typography.
     */
    private fun assertStyle(
        expected: Typography.() -> TextStyle,
        style: @Composable () -> TextStyle,
    ) {
      var actual: TextStyle? = null
      var wanted: TextStyle? = null
      composeTestRule.setContent {
        MaterialTheme(typography = testTypography) {
          actual = style()
          wanted = MaterialTheme.typography.expected()
        }
      }
      composeTestRule.waitForIdle()
      assertEquals(wanted, actual)
    }

    /**
     * Asserts, in a single composition, that a helper gives [expectedPatient] for a patient,
     * [expectedCaregiver] for a caregiver, and the patient style by default. All the styles are
     * read inside [testTypography].
     */
    private fun assertStylesDependOnTheUser(
        expectedPatient: Typography.() -> TextStyle,
        expectedCaregiver: Typography.() -> TextStyle,
        patient: @Composable () -> TextStyle,
        caregiver: @Composable () -> TextStyle,
        default: @Composable () -> TextStyle,
    ) {
      var patientStyle: TextStyle? = null
      var caregiverStyle: TextStyle? = null
      var defaultStyle: TextStyle? = null
      var wantedPatient: TextStyle? = null
      var wantedCaregiver: TextStyle? = null
      composeTestRule.setContent {
        MaterialTheme(typography = testTypography) {
          patientStyle = patient()
          caregiverStyle = caregiver()
          defaultStyle = default()
          wantedPatient = MaterialTheme.typography.expectedPatient()
          wantedCaregiver = MaterialTheme.typography.expectedCaregiver()
        }
      }
      composeTestRule.waitForIdle()
      assertEquals(wantedPatient, patientStyle)
      assertEquals(wantedCaregiver, caregiverStyle)
      assertEquals(wantedPatient, defaultStyle)
    }

    // ---------- calendarTitleTextStyle ----------

    @Test
    fun titleStyleOfAPatientIsHeadlineMedium() {
      assertStyle({ headlineMedium }) { calendarTitleTextStyle(isPatient = true) }
    }

    @Test
    fun titleStyleOfACaregiverIsTitleLarge() {
      assertStyle({ titleLarge }) { calendarTitleTextStyle(isPatient = false) }
    }

    @Test
    fun titleStyleIsThePatientOneByDefault() {
      assertStyle({ headlineMedium }) { calendarTitleTextStyle() }
    }

    // ---------- calendarBodyTextStyle ----------

    @Test
    fun bodyStyleOfAPatientIsBodyLarge() {
      assertStyle({ bodyLarge }) { calendarBodyTextStyle(isPatient = true) }
    }

    @Test
    fun bodyStyleOfACaregiverIsBodyMedium() {
      assertStyle({ bodyMedium }) { calendarBodyTextStyle(isPatient = false) }
    }

    @Test
    fun bodyStyleIsThePatientOneByDefault() {
      assertStyle({ bodyLarge }) { calendarBodyTextStyle() }
    }

    // ---------- appointmentDetailsDateTextStyle ----------

    @Test
    fun detailsDateStyleDependsOnTheUser() {
      assertStylesDependOnTheUser(
          expectedPatient = { headlineSmall },
          expectedCaregiver = { titleMedium },
          patient = { appointmentDetailsDateTextStyle(isPatient = true) },
          caregiver = { appointmentDetailsDateTextStyle(isPatient = false) },
          default = { appointmentDetailsDateTextStyle() },
      )
    }

    // ---------- appointmentDetailsTextStyle ----------

    @Test
    fun detailsStyleDependsOnTheUser() {
      assertStylesDependOnTheUser(
          expectedPatient = { titleLarge },
          expectedCaregiver = { bodyLarge },
          patient = { appointmentDetailsTextStyle(isPatient = true) },
          caregiver = { appointmentDetailsTextStyle(isPatient = false) },
          default = { appointmentDetailsTextStyle() },
      )
    }
  }
}
