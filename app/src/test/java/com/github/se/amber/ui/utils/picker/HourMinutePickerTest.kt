// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils.picker

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    val selections = showStoringPicker(HourMinutePickerMode.TIME, hour = 0, minute = 0)

    selectColumnValue(DatePickerTestTags.HOUR, index = 14)
    selectColumnValue(DatePickerTestTags.MINUTE, index = 30)

    assertEquals(listOf(14 to 0, 14 to 30), selections)
    boxValue(DatePickerTestTags.HOUR).assertTextEquals("14")
    boxValue(DatePickerTestTags.MINUTE).assertTextEquals("30")
  }

  @Test
  fun showsTheGivenValuesInsteadOfTheLastSelection() {
    val selections = mutableListOf<Pair<Int, Int>>()
    var shown by mutableStateOf(9 to 5)
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(
          mode = HourMinutePickerMode.TIME,
          hour = shown.first,
          minute = shown.second,
          onHourMinuteSelected = { hour, minute -> selections += hour to minute },
      )
    }

    selectColumnValue(DatePickerTestTags.HOUR, index = 14)

    assertEquals(listOf(14 to 5), selections)
    boxValue(DatePickerTestTags.HOUR).assertTextEquals("09")
    boxValue(DatePickerTestTags.MINUTE).assertTextEquals("05")

    shown = 18 to 45
    boxValue(DatePickerTestTags.HOUR).assertTextEquals("18")
    boxValue(DatePickerTestTags.MINUTE).assertTextEquals("45")
  }

  @Test
  fun durationModeAt24HoursReportsZeroMinutes() {
    val selections = showStoringPicker(HourMinutePickerMode.DURATION, hour = 1, minute = 45)

    selectColumnValue(DatePickerTestTags.HOUR, index = 24)

    assertEquals(listOf(24 to 0), selections)
    boxValue(DatePickerTestTags.MINUTE).assertTextEquals("00")
  }

  @Test
  fun durationModeStartingAt24HoursOnlyOffersZeroMinutes() {
    composeTestRule.setContent {
      DisplayScrollableHourMinutePicker(
          mode = HourMinutePickerMode.DURATION,
          hour = 24,
          minute = 30,
      )
    }

    composeTestRule.onNodeWithText(string(R.string.datePickerHours)).assertIsDisplayed()
    composeTestRule.onNodeWithText(string(R.string.datePickerMinutes)).assertIsDisplayed()
    boxValue(DatePickerTestTags.MINUTE).assertTextEquals("00")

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
    val selections = showStoringPicker(HourMinutePickerMode.DURATION, hour = 1, minute = 0)

    selectColumnValue(DatePickerTestTags.HOUR, index = 0)
    assertEquals(listOf(0 to 1), selections)

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.MINUTE)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(0)).assertTextEquals("01")
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(1)).performClick()
    composeTestRule.waitForIdle()
    assertEquals(listOf(0 to 1, 0 to 2), selections)
  }

  @Test
  fun previewShowsTheHourMinutePicker() {
    composeTestRule.setContent { DisplayScrollableHourMinutePickerPreview() }

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.HOUR)).assertExists()
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DatePickerTestTags.MINUTE)).assertExists()
  }

  /**
   * Shows a picker whose host stores every selection and passes it back, like a ViewModel would.
   *
   * @return The selections reported by the picker, in order.
   */
  private fun showStoringPicker(
      mode: HourMinutePickerMode,
      hour: Int,
      minute: Int,
  ): List<Pair<Int, Int>> {
    val selections = mutableListOf<Pair<Int, Int>>()
    composeTestRule.setContent {
      var current by remember { mutableStateOf(hour to minute) }
      DisplayScrollableHourMinutePicker(
          mode = mode,
          hour = current.first,
          minute = current.second,
          onHourMinuteSelected = { newHour, newMinute ->
            selections += newHour to newMinute
            current = newHour to newMinute
          },
      )
    }
    return selections
  }

  private fun boxValue(tagSuffix: String) =
      composeTestRule.onNodeWithTag(DatePickerTestTags.boxValue(tagSuffix), useUnmergedTree = true)

  private fun selectColumnValue(tagSuffix: String, index: Int) {
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(tagSuffix)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(index)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(index)).performClick()
    composeTestRule.waitForIdle()
  }
}
