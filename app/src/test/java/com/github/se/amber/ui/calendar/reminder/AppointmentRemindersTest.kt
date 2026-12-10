// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.content.Context
import android.content.res.Resources
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.appointment.MAX_REMINDERS
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableListTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [reminderSentence] and [DisplayAppointmentReminders]: how a reminder is written, the list
 * of reminders, the add button and the hint, in English and in French.
 */
@RunWith(RobolectricTestRunner::class)
class AppointmentRemindersTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val resources: Resources
    get() = ApplicationProvider.getApplicationContext<Context>().resources

  private val sectionTag = "appointment_reminders_section"

  private fun days(n: Int) = resources.getQuantityString(R.plurals.addAppointmentReminderDays, n, n)

  private fun hours(n: Int) =
      resources.getQuantityString(R.plurals.addAppointmentReminderHours, n, n)

  private fun minutes(n: Int) =
      resources.getQuantityString(R.plurals.addAppointmentReminderMinutes, n, n)

  private fun before(duration: String) =
      resources.getString(R.string.addAppointmentReminderBefore, duration)

  private fun hint() =
      resources.getQuantityString(
          R.plurals.addAppointmentReminderHint,
          MAX_REMINDERS,
          MAX_REMINDERS,
      )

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

  // ---------- reminderSentence ----------

  @Test
  fun aSentenceListsTheDaysTheHoursAndTheMinutes() {
    assertEquals(
        before("${days(1)} ${hours(2)} ${minutes(30)}"),
        sentenceOf(MINUTES_PER_DAY + 2 * MINUTES_PER_HOUR + 30),
    )
  }

  @Test
  fun aSentenceLeavesOutThePartsAt0() {
    assertEquals(before("${days(2)} ${minutes(15)}"), sentenceOf(2 * MINUTES_PER_DAY + 15))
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

  // ---------- DisplayAppointmentReminders ----------

  @Test
  fun displaysTheTitleTheRemindersInOrderTheAddButtonAndTheHint() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayAppointmentReminders(reminderMinutesBefore = listOf(MINUTES_PER_DAY, 45))
      }
    }
    composeTestRule
        .onNodeWithText(resources.getString(R.string.addAppointmentReminders))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.LIST).assertIsDisplayed()
    listOf(before(days(1)), before(minutes(45))).forEachIndexed { index, text ->
      composeTestRule
          .onNode(
              hasText(text) and
                  hasAnyAncestor(hasTestTag(DisplayCaregiverRemovableListTestTags.item(index))),
              useUnmergedTree = true,
          )
          .assertIsDisplayed()
    }
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.HINT).assertTextEquals(hint())
  }

  @Test
  fun aGivenModifierIsAppliedToTheWholeSection() {
    // The section fills the width it is given, so a width from the caller sets its size.
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayAppointmentReminders(
            modifier = Modifier.testTag(sectionTag).width(240.dp),
            reminderMinutesBefore = listOf(MINUTES_PER_DAY),
        )
      }
    }
    composeTestRule.onNodeWithTag(sectionTag).assertWidthIsEqualTo(240.dp)
    listOf(
            hasText(resources.getString(R.string.addAppointmentReminders)),
            hasTestTag(AppointmentRemindersTestTags.LIST),
            hasTestTag(AppointmentRemindersTestTags.ADD_BUTTON),
            hasTestTag(AppointmentRemindersTestTags.HINT),
        )
        .forEach { part ->
          composeTestRule.onNode(part and hasAnyAncestor(hasTestTag(sectionTag))).assertExists()
        }
  }

  @Test
  fun removeGivesTheMinutesOfItsReminder() {
    val removed = mutableListOf<Int>()
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayAppointmentReminders(
            reminderMinutesBefore = listOf(MINUTES_PER_DAY, MINUTES_PER_HOUR),
            onRemove = { removed += it },
        )
      }
    }
    composeTestRule.onNodeWithTag(DisplayCaregiverRemovableListTestTags.remove(1)).performClick()
    assertEquals(listOf(MINUTES_PER_HOUR), removed)
  }

  @Test
  fun theAddButtonCallsOnAddClickWhileOneMoreCanBeAdded() {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme { DisplayAppointmentReminders(onAddClick = { clicks++ }) }
    }
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON)
        .assertIsEnabled()
        .performClick()
    assertEquals(1, clicks)
  }

  @Test
  fun theAddButtonIsDisabledWhenTheListIsFull() {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme { DisplayAppointmentReminders(canAdd = false, onAddClick = { clicks++ }) }
    }
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON)
        .assertIsNotEnabled()
        .performClick()
    assertEquals(0, clicks)
  }

  @Test
  fun noReminderShowsNoListButStillTheButtonAndTheHint() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayAppointmentReminders(reminderMinutesBefore = emptyList()) }
    }
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.LIST).assertDoesNotExist()
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.ADD_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AppointmentRemindersTestTags.HINT).assertTextEquals(hint())
  }

  @Test
  fun previewShowsTwoReminders() {
    composeTestRule.setContent { DisplayAppointmentRemindersPreview() }
    composeTestRule.onNodeWithText(before(days(1))).assertIsDisplayed()
    composeTestRule.onNodeWithText(before(hours(1))).assertIsDisplayed()
  }

  // ---------- Notifications off ----------

  @Test
  fun theNoticeShowsOnlyWhileNotificationsAreOffAndItsButtonOpensTheSettings() {
    var notificationsOff by mutableStateOf(false)
    var settingsOpened = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayAppointmentReminders(
            notificationsOff = notificationsOff,
            onOpenNotificationSettings = { settingsOpened++ },
        )
      }
    }
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.NOTIFICATIONS_OFF)
        .assertDoesNotExist()

    notificationsOff = true

    composeTestRule
        .onNodeWithText(resources.getString(R.string.addAppointmentReminderNotificationsOff))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithContentDescription(
            resources.getString(R.string.addAppointmentReminderNotificationsOffIcon)
        )
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AppointmentRemindersTestTags.OPEN_SETTINGS_BUTTON)
        .assertTextEquals(resources.getString(R.string.addAppointmentReminderOpenSettings))
        .performClick()
    assertEquals(1, settingsOpened)
  }

  // ---------- French ----------

  @Test
  @Config(qualifiers = "fr")
  fun theSectionIsInFrench() {
    assertEquals("fr", resources.configuration.locales[0].language)
    composeTestRule.setContent {
      AmberAppTheme { DisplayAppointmentReminders(reminderMinutesBefore = listOf(MINUTES_PER_DAY)) }
    }
    composeTestRule
        .onNodeWithText(resources.getString(R.string.addAppointmentReminders))
        .assertIsDisplayed()
    composeTestRule.onNodeWithText(before(days(1))).assertIsDisplayed()
  }

  @Test
  fun aReminderAppearsWhenTheGivenListGrows() {
    // A snapshot list is read by the section itself, so adding to it recomposes only the section.
    val reminders = mutableStateListOf(MINUTES_PER_HOUR)
    composeTestRule.setContent {
      AmberAppTheme { DisplayAppointmentReminders(reminderMinutesBefore = reminders) }
    }
    composeTestRule.onNodeWithText(before(minutes(30))).assertDoesNotExist()

    composeTestRule.runOnIdle { reminders.add(30) }

    composeTestRule.onNodeWithText(before(hours(1))).assertIsDisplayed()
    composeTestRule.onNodeWithText(before(minutes(30))).assertIsDisplayed()
  }
}
