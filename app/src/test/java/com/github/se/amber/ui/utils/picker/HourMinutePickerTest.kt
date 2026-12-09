// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils.picker

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Compose tests for [DisplayScrollableHourMinutePicker] time and duration modes. */
@RunWith(RobolectricTestRunner::class)
class HourMinutePickerTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private fun string(id: Int): String = context.getString(id)

  @Test
  fun timeModeShowsHourAndMinuteAndNoUnknownRow() {
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(mode = HourMinutePickerMode.TIME)
    }

    composeTestRule.onNodeWithText(string(R.string.datePickerHour)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.datePickerMinute)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.datePickerUnknown)).assertDoesNotExist()

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.HOUR)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.datePickerUnknown)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DatePickerTestTags.CANCEL_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun confirmingAnHourAndAMinuteReportsThatPair() {
    val selections = mutableListOf<Pair<Int, Int>>()
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(
          mode = HourMinutePickerMode.TIME,
          initialHour = 0,
          initialMinute = 0,
          onHourMinuteSelected = { hour, minute -> selections += hour to minute },
      )
    }

    selectColumnValue(DatePickerTestTags.HOUR, index = 14)
    selectColumnValue(DatePickerTestTags.MINUTE, index = 30)

    assertEquals(listOf(14 to 0, 14 to 30), selections)
    composeTestRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DatePickerTestTags.HOUR), useUnmergedTree = true)
        .assertTextEquals("14")
    composeTestRule
        .onNodeWithTag(
            DatePickerTestTags.boxValue(DatePickerTestTags.MINUTE),
            useUnmergedTree = true,
        )
        .assertTextEquals("30")
  }

  @Test
  fun durationModeAt24HoursReportsZeroMinutes() {
    val selections = mutableListOf<Pair<Int, Int>>()
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(
          mode = HourMinutePickerMode.DURATION,
          initialHour = 1,
          initialMinute = 45,
          onHourMinuteSelected = { hour, minute -> selections += hour to minute },
      )
    }

    selectColumnValue(DatePickerTestTags.HOUR, index = 24)

    assertEquals(listOf(24 to 0), selections)
    composeTestRule
        .onNodeWithTag(
            DatePickerTestTags.boxValue(DatePickerTestTags.MINUTE),
            useUnmergedTree = true,
        )
        .assertTextEquals("00")
  }

  @Test
  fun durationModeStartingAt24HoursOnlyOffersZeroMinutes() {
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(
          mode = HourMinutePickerMode.DURATION,
          initialHour = 24,
          initialMinute = 30,
      )
    }

    composeTestRule.onNodeWithText(string(R.string.datePickerHours)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.datePickerMinutes)).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(
            DatePickerTestTags.boxValue(DatePickerTestTags.MINUTE),
            useUnmergedTree = true,
        )
        .assertTextEquals("00")

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.MINUTE)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(0)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(1)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DONE_BUTTON).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun durationModeAtZeroHoursStartsMinutesAtOne() {
    val selections = mutableListOf<Pair<Int, Int>>()
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(
          mode = HourMinutePickerMode.DURATION,
          initialHour = 1,
          initialMinute = 0,
          onHourMinuteSelected = { hour, minute -> selections += hour to minute },
      )
    }

    selectColumnValue(DatePickerTestTags.HOUR, index = 0)
    assertEquals(listOf(0 to 1), selections)

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.MINUTE)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(0)).assertTextEquals("01")
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(1)).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(0 to 1, 0 to 2), selections)
  }

  @Test
  fun previewsShowTheDateAndHourMinutePickers() {
    composeTestRule.setContent {
      Column {
        DisplayScrollableDatePickerPreview()
        DisplayScrollableHourMinutePickerPreview()
      }
    }

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.YEAR)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.HOUR)).assertExists()
  }

  private fun selectColumnValue(tagSuffix: String, index: Int) {
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(tagSuffix)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(index)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(index)).performClick()
    composeTestRule.waitForIdle()
  }
}
