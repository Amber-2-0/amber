// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.content.Context
import android.content.res.Resources
import android.icu.text.ListFormatter
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Tests [reminderSentence]: how a reminder is written, in English and in French. */
@RunWith(RobolectricTestRunner::class)
class AppointmentRemindersUtilsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val resources: Resources
    get() = ApplicationProvider.getApplicationContext<Context>().resources

  private fun days(n: Int) = resources.getQuantityString(R.plurals.addAppointmentReminderDays, n, n)

  private fun hours(n: Int) =
      resources.getQuantityString(R.plurals.addAppointmentReminderHours, n, n)

  private fun minutes(n: Int) =
      resources.getQuantityString(R.plurals.addAppointmentReminderMinutes, n, n)

  /** The [parts] joined as a list in the configured language, with its commas and "and". */
  private fun joined(vararg parts: String) =
      ListFormatter.getInstance(resources.configuration.locales[0]).format(parts.toList())

  private fun before(duration: String) =
      resources.getString(R.string.addAppointmentReminderBefore, duration)

  /** The sentence [reminderSentence] writes for [minutesBefore], in [sentenceRes] if given. */
  private fun sentenceOf(minutesBefore: Int, sentenceRes: Int? = null): String {
    var sentence = ""
    composeTestRule.setContent {
      sentence =
          if (sentenceRes == null) reminderSentence(minutesBefore)
          else reminderSentence(minutesBefore, sentenceRes)
    }
    composeTestRule.waitForIdle()
    return sentence
  }

  @Test
  fun aSentenceListsTheDaysTheHoursAndTheMinutes() {
    assertEquals(
        before(joined(days(1), hours(2), minutes(30))),
        sentenceOf(MINUTES_PER_DAY + 2 * MINUTES_PER_HOUR + 30),
    )
  }

  @Test
  fun aSentenceLeavesOutThePartsAt0() {
    assertEquals(before(joined(days(2), minutes(15))), sentenceOf(2 * MINUTES_PER_DAY + 15))
  }

  @Test
  fun aSentenceGoesInTheGivenSentence() {
    assertEquals(
        resources.getString(R.string.addAppointmentReminderBeforeStart, hours(1)),
        sentenceOf(MINUTES_PER_HOUR, R.string.addAppointmentReminderBeforeStart),
    )
  }

  @Test
  fun aReminderAt0ComesAtTheStart() {
    // Without parameters, the reminder is at 0 minutes.
    var sentence = ""
    composeTestRule.setContent { sentence = reminderSentence() }
    composeTestRule.waitForIdle()
    assertEquals(resources.getString(R.string.addAppointmentReminderAtStart), sentence)
  }

  @Test
  @Config(qualifiers = "fr")
  fun aSentenceJoinsItsPartsInFrench() {
    // The parts are joined with the French "et", not the English "and": "1 jour et 2 heures avant".
    assertEquals("fr", resources.configuration.locales[0].language)
    assertEquals(
        before(joined(days(1), hours(2))),
        sentenceOf(MINUTES_PER_DAY + 2 * MINUTES_PER_HOUR),
    )
  }
}
