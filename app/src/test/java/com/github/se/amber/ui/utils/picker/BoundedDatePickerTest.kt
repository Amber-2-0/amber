// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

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
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Compose tests for [DisplayScrollableBoundedDatePicker]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class BoundedDatePickerTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  private val minDate = LocalDate.of(2026, 12, 7)
  private val maxDate = LocalDate.of(2028, 3, 15)

  @Test
  fun showsTheYearTheMonthAndTheDayWithNoUnknownChoice() {
    showStoringPicker(LocalDate.of(2027, 2, 5))

    composeTestRule.onNodeWithText(context.getString(R.string.datePickerYear)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.datePickerMonth)).assertIsDisplayed()
    composeTestRule.onNodeWithText(context.getString(R.string.datePickerDay)).assertIsDisplayed()
    boxValue(DateField.YEAR).assertTextEquals("2027")
    boxValue(DateField.MONTH).assertTextEquals("Feb")
    boxValue(DateField.DAY).assertTextEquals("05")

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG).assertIsDisplayed()
    // The list opens on the shown day, the 5th, which is the fifth choice
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(4)).assertTextEquals("05")
    composeTestRule
        .onNodeWithText(context.getString(R.string.datePickerUnknown))
        .assertDoesNotExist()
  }

  @Test
  fun pickingEachBoxReportsAndShowsTheNewDay() {
    val selections = showStoringPicker(LocalDate.of(2027, 1, 10))

    selectItem(DateField.YEAR, index = 2) // 2026, 2027, 2028
    selectItem(DateField.MONTH, index = 1) // January to March in 2028
    selectItem(DateField.DAY, index = 28) // the 29th: 2028 is a leap year

    assertEquals(
        listOf(LocalDate.of(2028, 1, 10), LocalDate.of(2028, 2, 10), LocalDate.of(2028, 2, 29)),
        selections,
    )
    boxValue(DateField.YEAR).assertTextEquals("2028")
    boxValue(DateField.MONTH).assertTextEquals("Feb")
    boxValue(DateField.DAY).assertTextEquals("29")
  }

  @Test
  fun theFirstAllowedMonthOnlyOffersTheDaysFromTheFirstAllowedDay() {
    showStoringPicker(minDate)

    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(0)).assertTextEquals("07")
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(24)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(24)).assertTextEquals("31")
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(25)).assertDoesNotExist()
  }

  @Test
  fun movingToTheFirstYearBringsALaterDayBackToTheFirstAllowedDay() {
    val selections = showStoringPicker(LocalDate.of(2027, 3, 1))

    selectItem(DateField.YEAR, index = 0)

    assertEquals(listOf(minDate), selections)
    boxValue(DateField.MONTH).assertTextEquals("Dec")
    boxValue(DateField.DAY).assertTextEquals("07")
  }

  @Test
  fun aDayOutsideTheLimitsIsShownAtTheClosestLimit() {
    var shown by mutableStateOf(LocalDate.of(2020, 1, 1))
    composeTestRule.setContent {
      DisplayScrollableBoundedDatePicker(date = shown, minDate = minDate, maxDate = maxDate)
    }
    boxValue(DateField.YEAR).assertTextEquals("2026")
    boxValue(DateField.DAY).assertTextEquals("07")

    shown = LocalDate.of(2030, 1, 1)
    boxValue(DateField.YEAR).assertTextEquals("2028")
    boxValue(DateField.MONTH).assertTextEquals("Mar")
    boxValue(DateField.DAY).assertTextEquals("15")
  }

  @Test
  fun aLastDayBeforeTheFirstDayOnlyOffersTheFirstDayInsteadOfCrashing() {
    val selections = mutableListOf<LocalDate>()
    composeTestRule.setContent {
      DisplayScrollableBoundedDatePicker(
          date = LocalDate.of(2027, 5, 1),
          minDate = minDate,
          maxDate = minDate.minusDays(1),
          onDateSelected = { selections += it },
      )
    }

    boxValue(DateField.YEAR).assertTextEquals("2026")
    boxValue(DateField.MONTH).assertTextEquals("Dec")
    boxValue(DateField.DAY).assertTextEquals("07")
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(DateField.DAY)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(1)).assertDoesNotExist()
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(0)).performClick()
    assertEquals(listOf(minDate), selections)
  }

  @Test
  fun previewShowsTheBoundedDatePicker() {
    composeTestRule.setContent { DisplayScrollableBoundedDatePickerPreview() }

    boxValue(DateField.YEAR).assertTextEquals("2026")
    boxValue(DateField.MONTH).assertTextEquals("Dec")
    boxValue(DateField.DAY).assertTextEquals("07")
  }

  /**
   * Shows a picker whose host stores every selection and passes it back, like a ViewModel would.
   *
   * @return The days reported by the picker, in order.
   */
  private fun showStoringPicker(start: LocalDate): List<LocalDate> {
    val selections = mutableListOf<LocalDate>()
    composeTestRule.setContent {
      var current by remember { mutableStateOf(start) }
      DisplayScrollableBoundedDatePicker(
          date = current,
          minDate = minDate,
          maxDate = maxDate,
          onDateSelected = {
            selections += it
            current = it
          },
      )
    }
    return selections
  }

  private fun boxValue(field: DateField) =
      composeTestRule.onNodeWithTag(DatePickerTestTags.boxValue(field), useUnmergedTree = true)

  private fun selectItem(field: DateField, index: Int) {
    composeTestRule.onNodeWithTag(DatePickerTestTags.box(field)).performClick()
    composeTestRule.onNodeWithTag(DatePickerTestTags.DIALOG_LIST).performScrollToIndex(index)
    composeTestRule.onNodeWithTag(DatePickerTestTags.item(index)).performClick()
    composeTestRule.waitForIdle()
  }
}
