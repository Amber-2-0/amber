// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils.picker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.amber.R
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.theme.AmberAppTheme
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Fake for the `onDateSelected` callback: records every selection, never touches the network. */
private class FakeDateSelectionListener {
  val selections = mutableListOf<MemoryDate>()

  fun onDateSelected(date: MemoryDate) {
    selections += date
  }
}

/**
 * UI tests for [DisplayScrollableDatePicker]. Everything is located through test tags, and expected
 * values are derived from the date under test (never from displayed strings).
 */
class DatePickerTest {

  // ------------------DisplayScrollableDatePickerTest-------------------------

  @get:Rule val composeRule = createComposeRule()

  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private val listener = FakeDateSelectionListener()

  // Jan 31 of a leap year: lets us test month clamping (31 -> 29) and a 31-day month.
  private val initialDate = MemoryDate(2024, Month.JANUARY, 31)

  // The picker shows month names in the app language, which follows the device language.
  private val appLocale: Locale =
      InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]

  // ---------- helpers ----------

  private fun launch(date: MemoryDate = initialDate) {
    composeRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayScrollableDatePicker(initialDate = date, onDateSelected = listener::onDateSelected)
      }
    }
  }

  private fun openDialog(field: DateField) {
    composeRule.onNodeWithTag(DatePickerTestTags.box(field)).performClick()
  }

  private fun selectItem(index: Int) {
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(index)
    composeRule.onNodeWithTag(DatePickerTestTags.item(index)).performClick()
  }

  private fun tapDone() {
    composeRule.onNodeWithTag(DatePickerTestTags.DONE_BUTTON).performClick()
  }

  private fun tapCancel() {
    composeRule.onNodeWithTag(DatePickerTestTags.CANCEL_BUTTON).performClick()
  }

  // ---------- initial display ----------
  @Test
  fun yearBox_isDisplayed() {
    launch()
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.YEAR)).assertIsDisplayed()
  }

  @Test
  fun monthBox_isDisplayed() {
    launch()
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.MONTH)).assertIsDisplayed()
  }

  @Test
  fun dayBox_isDisplayed() {
    launch()
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).assertIsDisplayed()
  }

  @Test
  fun clickingDayBoxWhenMonthIsUnknown_showsMonthRequiredError() {
    launch(MemoryDate(2024))
    composeRule.onNodeWithTag(DatePickerTestTags.MONTH_REQUIRED_ERROR).assertDoesNotExist()
    openDialog(DateField.DAY)
    composeRule
        .onNodeWithTag(DatePickerTestTags.MONTH_REQUIRED_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(context.getString(R.string.datePickerMonthRequired))
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun dayBox_isEnabledAfterMonthIsSelected() {
    launch(MemoryDate(2024))
    openDialog(DateField.MONTH)
    selectItem(1)
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).assertIsEnabled()
  }

  @Test
  fun yearBox_showsYearOfInitialDate() {
    launch()
    composeRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.YEAR), useUnmergedTree = true)
        .assertTextEquals(DateField.YEAR.format(DateField.YEAR.valueIn(initialDate)!!, appLocale))
  }

  @Test
  fun monthBox_showsMonthOfInitialDate() {
    launch()
    composeRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.MONTH), useUnmergedTree = true)
        .assertTextEquals(
            DateField.MONTH.formatCompact(DateField.MONTH.valueIn(initialDate)!!, appLocale)
        )
  }

  @Test
  fun dayBox_showsDayOfInitialDate() {
    launch()
    composeRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.DAY), useUnmergedTree = true)
        .assertTextEquals(DateField.DAY.format(DateField.DAY.valueIn(initialDate)!!, appLocale))
  }

  @Test
  fun yearOnlyDate_showsUnknownMonthAndDay() {
    launch(MemoryDate(2024))
    composeRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.MONTH), useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.datePickerUnknown))
    composeRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.DAY), useUnmergedTree = true)
        .assertTextEquals(context.getString(R.string.datePickerUnknown))
  }

  @Test
  fun dialog_isNotDisplayedInitially() {
    launch()
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun callback_isNotCalledInitially() {
    launch()
    assertEquals(emptyList<MemoryDate>(), listener.selections)
  }

  // ---------- opening the dialog ----------

  @Test
  fun clickingYearBox_opensYearDialog() {
    launch()
    openDialog(DateField.YEAR)
    composeRule.onNodeWithTag(DatePickerTestTags.dialogTitle(DateField.YEAR)).assertIsDisplayed()
  }

  @Test
  fun clickingMonthBox_opensMonthDialog() {
    launch()
    openDialog(DateField.MONTH)
    composeRule.onNodeWithTag(DatePickerTestTags.dialogTitle(DateField.MONTH)).assertIsDisplayed()
  }

  @Test
  fun monthDialog_showsFullMonthName() {
    launch()
    openDialog(DateField.MONTH)
    composeRule
        .onNodeWithTag(DatePickerTestTags.item(1))
        .assertTextEquals(Month.JANUARY.getDisplayName(TextStyle.FULL, appLocale))
  }

  @Test
  fun clickingDayBox_opensDayDialog() {
    launch()
    openDialog(DateField.DAY)
    composeRule.onNodeWithTag(DatePickerTestTags.dialogTitle(DateField.DAY)).assertIsDisplayed()
  }

  @Test
  fun dialog_displaysList() {
    launch()
    openDialog(DateField.DAY)
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).assertIsDisplayed()
  }

  @Test
  fun dialog_displaysDoneButton() {
    launch()
    openDialog(DateField.DAY)
    composeRule.onNodeWithTag(DatePickerTestTags.DONE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun dialog_displaysCancelButton() {
    launch()
    openDialog(DateField.DAY)
    composeRule.onNodeWithTag(DatePickerTestTags.CANCEL_BUTTON).assertIsDisplayed()
  }

  @Test
  fun dialog_showsCurrentValueOfFieldAsInitiallySelectedItem() {
    launch()
    openDialog(DateField.DAY)
    val index = DateField.DAY.valueIn(initialDate)!! - DateField.DAY.range(initialDate).first + 1
    composeRule.onNodeWithTag(DatePickerTestTags.item(index)).assertIsDisplayed()
  }

  // ---------- list content ----------
  @Test
  fun dayList_hasNoItemBeyondLengthOfMonth() {
    val february = MemoryDate(2023, Month.FEBRUARY, 10)
    launch(february)
    openDialog(DateField.DAY)
    val lastIndex = DateField.DAY.range(february).count()
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(lastIndex)
    composeRule.onNodeWithTag(DatePickerTestTags.item(lastIndex + 1)).assertDoesNotExist()
  }

  // ---------- dismissing ----------

  @Test
  fun cancel_closesDialog() {
    launch()
    openDialog(DateField.DAY)
    tapCancel()
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun cancel_doesNotCallCallback() {
    launch()
    openDialog(DateField.DAY)
    tapCancel()
    assertEquals(emptyList<MemoryDate>(), listener.selections)
  }

  // ---------- confirming with Done ----------

  @Test
  fun done_closesDialog() {
    launch()
    openDialog(DateField.DAY)
    tapDone()
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun done_withoutScrolling_callsCallbackWithUnchangedDate() {
    launch()
    openDialog(DateField.DAY)
    tapDone()
    assertEquals(listOf(initialDate), listener.selections)
  }

  @Test
  fun done_afterScrolling_callsCallbackExactlyOnce() {
    launch()
    openDialog(DateField.DAY)
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(0)
    composeRule.waitForIdle()
    tapDone()
    assertEquals(1, listener.selections.size)
  }

  // ---------- selecting an item by clicking it ----------

  @Test
  fun clickingDayItem_closesDialog() {
    launch()
    openDialog(DateField.DAY)
    selectItem(1)
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun clickingDayItem_reportsSelectedDay() {
    launch()
    openDialog(DateField.DAY)
    selectItem(1)
    assertEquals(
        listOf(initialDate.copy(day = DateField.DAY.range(initialDate).first)),
        listener.selections,
    )
  }

  @Test
  fun clickingMonthItem_reportsSelectedMonth() {
    launch()
    openDialog(DateField.MONTH)
    selectItem(Month.MARCH.value - DateField.MONTH.range(initialDate).first + 1)
    assertEquals(listOf(initialDate.copy(month = Month.MARCH)), listener.selections)
  }

  @Test
  fun clickingYearItem_reportsSelectedYear() {
    launch()
    openDialog(DateField.YEAR)
    selectItem(0)
    assertEquals(
        listOf(initialDate.copy(year = DateField.YEAR.range(initialDate).first)),
        listener.selections,
    )
  }

  @Test
  fun selectingUnknownMonth_clearsMonthAndDay() {
    launch()
    openDialog(DateField.MONTH)
    selectItem(0)
    assertEquals(listOf(MemoryDate(initialDate.year)), listener.selections)
  }

  @Test
  fun clickingShorterMonth_clampsDayToLastDayOfThatMonth() {
    launch()
    openDialog(DateField.MONTH)
    selectItem(Month.FEBRUARY.value - DateField.MONTH.range(initialDate).first + 1)
    assertEquals(
        listOf(initialDate.copy(month = Month.FEBRUARY, day = 29)),
        listener.selections,
    )
  }

  @Test
  fun cancel_afterScrolling_leavesBoxUnchanged() {
    launch()
    openDialog(DateField.DAY)
    composeRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(0)
    tapCancel()
    composeRule
        .onNodeWithTag(DatePickerTestTags.boxValue(DateField.DAY), useUnmergedTree = true)
        .assertTextEquals(DateField.DAY.format(DateField.DAY.valueIn(initialDate)!!, appLocale))
  }

  // ---------- preview ----------

  @Test
  fun preview_showsTheDatePicker() {
    composeRule.setContent { DisplayScrollableDatePickerPreview() }
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.YEAR)).assertIsDisplayed()
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.MONTH)).assertIsDisplayed()
    composeRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).assertIsDisplayed()
  }
}
