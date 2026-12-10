// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.reminder

import android.content.res.Resources
import android.icu.text.ListFormatter
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.R
import com.github.se.amber.model.appointment.MAX_REMINDER_DAYS
import com.github.se.amber.model.appointment.MAX_REMINDER_MINUTES
import com.github.se.amber.model.calendar.MINUTES_PER_DAY
import com.github.se.amber.model.calendar.MINUTES_PER_HOUR
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.ALREADY_ADDED
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.CANCEL_BUTTON
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.CONFIRM_BUTTON
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.DIALOG
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.MAX_HINT
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.SUMMARY
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.decrease
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.increase
import com.github.se.amber.ui.calendar.reminder.AppointmentReminderTestTags.value
import com.github.se.amber.ui.calendar.reminder.ReminderStep.DAYS
import com.github.se.amber.ui.calendar.reminder.ReminderStep.HOURS
import com.github.se.amber.ui.calendar.reminder.ReminderStep.MINUTES
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [AppointmentReminderPopup]: the three columns and their limits, the summary sentence, the
 * hints, and the clicks it reports.
 */
@RunWith(RobolectricTestRunner::class)
class AppointmentReminderPopupTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private val resources: Resources
    get() = composeTestRule.activity.resources

  private fun tag(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun setPopup(
      draftMinutes: Int = MINUTES_PER_DAY,
      isAlreadyAdded: Boolean = false,
      onIncrease: (ReminderStep) -> Unit = {},
      onDecrease: (ReminderStep) -> Unit = {},
      onConfirm: () -> Unit = {},
      onDismiss: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        AppointmentReminderPopup(
            draftMinutes = draftMinutes,
            isAlreadyAdded = isAlreadyAdded,
            onIncrease = onIncrease,
            onDecrease = onDecrease,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
      }
    }
  }

  @Test
  fun eachColumnShowsItsShareOfTheReminder() {
    setPopup(draftMinutes = 2 * MINUTES_PER_DAY + 3 * MINUTES_PER_HOUR + 45)
    tag(DIALOG).assertIsDisplayed()
    tag(value(DAYS)).assertTextEquals("2")
    tag(value(HOURS)).assertTextEquals("3")
    tag(value(MINUTES)).assertTextEquals("45")
  }

  @Test
  fun theSummarySaysWhenTheReminderComes() {
    setPopup(draftMinutes = MINUTES_PER_HOUR + 15)
    // The parts are joined as a list in the app language: "1 hour and 15 minutes".
    val duration =
        ListFormatter.getInstance(resources.configuration.locales[0])
            .format(
                listOf(
                    resources.getQuantityString(R.plurals.addAppointmentReminderHours, 1, 1),
                    resources.getQuantityString(R.plurals.addAppointmentReminderMinutes, 15, 15),
                )
            )
    tag(SUMMARY)
        .assertTextEquals(resources.getString(R.string.addAppointmentReminderBeforeStart, duration))
  }

  @Test
  fun theMaxHintRecallsTheSevenDays() {
    setPopup()
    tag(MAX_HINT)
        .assertTextEquals(
            resources.getQuantityString(
                R.plurals.addAppointmentReminderMaxHint,
                MAX_REMINDER_DAYS,
                MAX_REMINDER_DAYS,
            )
        )
  }

  @Test
  fun theButtonsOfAColumnReportItsStep() {
    val increased = mutableListOf<ReminderStep>()
    val decreased = mutableListOf<ReminderStep>()
    setPopup(
        draftMinutes = MINUTES_PER_DAY + MINUTES_PER_HOUR + 15,
        onIncrease = { increased += it },
        onDecrease = { decreased += it },
    )
    ReminderStep.entries.forEach {
      tag(increase(it)).performClick()
      tag(decrease(it)).performClick()
    }
    assertEquals(ReminderStep.entries, increased)
    assertEquals(ReminderStep.entries, decreased)
  }

  @Test
  fun theButtonsFollowTheLimitsOfEachColumn() {
    // 1 day exactly: the hours and the minutes are at 0, and nothing is at its top.
    setPopup(draftMinutes = MINUTES_PER_DAY)
    tag(decrease(DAYS)).assertIsEnabled()
    tag(decrease(HOURS)).assertIsNotEnabled()
    tag(decrease(MINUTES)).assertIsNotEnabled()
    ReminderStep.entries.forEach { tag(increase(it)).assertIsEnabled() }
  }

  @Test
  fun nothingCanGoUpAtSevenDays() {
    setPopup(draftMinutes = MAX_REMINDER_MINUTES)
    ReminderStep.entries.forEach { tag(increase(it)).assertIsNotEnabled() }
  }

  @Test
  fun theButtonsAreDescribedWithTheirStep() {
    setPopup()
    tag(increase(MINUTES))
        .assertContentDescriptionEquals(
            resources.getQuantityString(R.plurals.addAppointmentReminderMoreMinutes, 15, 15)
        )
    tag(decrease(HOURS))
        .assertContentDescriptionEquals(
            resources.getQuantityString(R.plurals.addAppointmentReminderLessHours, 1, 1)
        )
  }

  @Test
  fun confirmAndCancelAreReported() {
    var confirmed = 0
    var dismissed = 0
    setPopup(onConfirm = { confirmed++ }, onDismiss = { dismissed++ })
    tag(ALREADY_ADDED).assertDoesNotExist()
    tag(CONFIRM_BUTTON).assertIsEnabled().performClick()
    tag(CANCEL_BUTTON).performClick()
    composeTestRule
        .onNodeWithContentDescription(resources.getString(R.string.popupDialogClose))
        .performClick()
    assertEquals(1, confirmed)
    assertEquals(2, dismissed)
  }

  @Test
  fun aReminderAlreadyInTheListCannotBeAdded() {
    var confirmed = 0
    setPopup(isAlreadyAdded = true, onConfirm = { confirmed++ })
    tag(ALREADY_ADDED)
        .assertTextEquals(resources.getString(R.string.addAppointmentReminderAlreadyAdded))
    tag(CONFIRM_BUTTON).assertIsNotEnabled().performClick()
    assertEquals(0, confirmed)
  }

  @Test
  fun popupWithoutParametersStartsOneDayBefore() {
    composeTestRule.setContent { AmberAppTheme { AppointmentReminderPopup() } }
    tag(value(DAYS)).assertTextEquals("1")
    tag(value(HOURS)).assertTextEquals("0")
    tag(value(MINUTES)).assertTextEquals("0")
  }

  @Test
  fun previewIsDisplayed() {
    composeTestRule.setContent { AppointmentReminderPopupPreview() }
    tag(DIALOG).assertIsDisplayed()
    tag(value(DAYS)).assertTextEquals("1")
  }

  @Test
  @Config(qualifiers = "fr")
  fun thePopupIsInFrench() {
    setPopup()
    tag(CONFIRM_BUTTON)
        .assertTextEquals(resources.getString(R.string.addAppointmentReminderConfirm))
    tag(SUMMARY)
        .assertTextEquals(
            resources.getString(
                R.string.addAppointmentReminderBeforeStart,
                resources.getQuantityString(R.plurals.addAppointmentReminderDays, 1, 1),
            )
        )
  }
}
