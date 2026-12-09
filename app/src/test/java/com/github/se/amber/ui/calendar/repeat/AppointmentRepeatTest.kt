// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.calendar.repeat

import android.content.Context
import android.content.res.Resources
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.appointment.RecurrenceUnit
import com.github.se.amber.ui.calendar.dayMonthYearText
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.DECREASE_EVERY
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.EVERY_VALUE
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.INCREASE_EVERY
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.OPTIONS
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.RECURRENT_SWITCH
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.SUMMARY
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.UNTIL_BUTTON
import com.github.se.amber.ui.calendar.repeat.AppointmentRepeatTestTags.unitChip
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.asString
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests [DisplayAppointmentRepeat]: the switch, the box shown once it is on, the stepper and the
 * unit chips, the end date and the summary sentence.
 */
@RunWith(RobolectricTestRunner::class)
class AppointmentRepeatTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val resources: Resources
    get() = ApplicationProvider.getApplicationContext<Context>().resources

  private val locale: Locale
    get() = resources.configuration.locales[0]

  private val start = LocalDate.of(2026, 12, 7)
  private val until = LocalDate.of(2027, 3, 1)

  private fun tag(tag: String) = composeTestRule.onNodeWithTag(tag)

  private fun setRepeat(
      isRecurrent: Boolean = true,
      onRecurrentChange: (Boolean) -> Unit = {},
      unit: RecurrenceUnit = RecurrenceUnit.WEEK,
      onUnitSelected: (RecurrenceUnit) -> Unit = {},
      every: Int = 2,
      maxEvery: Int = MAX_RECURRENCE_EVERY,
      onDecreaseEvery: () -> Unit = {},
      onIncreaseEvery: () -> Unit = {},
      untilDate: LocalDate? = null,
      canPickUntilDate: Boolean = true,
      onPickUntilDate: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayAppointmentRepeat(
            isRecurrent = isRecurrent,
            onRecurrentChange = onRecurrentChange,
            unit = unit,
            onUnitSelected = onUnitSelected,
            every = every,
            maxEvery = maxEvery,
            onDecreaseEvery = onDecreaseEvery,
            onIncreaseEvery = onIncreaseEvery,
            startDate = start,
            untilDate = untilDate,
            canPickUntilDate = canPickUntilDate,
            onPickUntilDate = onPickUntilDate,
        )
      }
    }
  }

  // ---------- Switch ----------

  @Test
  fun offShowsTheSwitchAlone() {
    val changes = mutableListOf<Boolean>()
    setRepeat(isRecurrent = false, onRecurrentChange = { changes += it })
    tag(RECURRENT_SWITCH).assertIsOff()
    tag(OPTIONS).assertDoesNotExist()
    tag(RECURRENT_SWITCH).performClick()
    assertEquals(listOf(true), changes)
  }

  @Test
  fun onShowsTheBoxAndFlippingItAsksToTurnItOff() {
    val changes = mutableListOf<Boolean>()
    setRepeat(onRecurrentChange = { changes += it })
    tag(RECURRENT_SWITCH).assertIsOn()
    tag(OPTIONS).assertIsDisplayed()
    tag(RECURRENT_SWITCH).performClick()
    assertEquals(listOf(false), changes)
  }

  // ---------- Every ----------

  @Test
  fun theStepperShowsEveryAndReportsItsClicks() {
    var decreases = 0
    var increases = 0
    setRepeat(every = 3, onDecreaseEvery = { decreases++ }, onIncreaseEvery = { increases++ })
    tag(EVERY_VALUE).assertTextEquals("3")
    tag(DECREASE_EVERY).assertIsEnabled().performClick()
    tag(INCREASE_EVERY).assertIsEnabled().performClick()
    assertEquals(1, decreases)
    assertEquals(1, increases)
  }

  @Test
  fun theMinusButtonIsDisabledAt1() {
    setRepeat(every = 1)
    tag(DECREASE_EVERY).assertIsNotEnabled()
  }

  @Test
  fun thePlusButtonIsDisabledAtTheMax() {
    setRepeat(every = 4, maxEvery = 4)
    tag(INCREASE_EVERY).assertIsNotEnabled()
  }

  // ---------- Unit ----------

  @Test
  fun onlyTheChipOfTheUnitIsSelectedAndEachChipReportsItsUnit() {
    val selected = mutableListOf<RecurrenceUnit>()
    setRepeat(unit = RecurrenceUnit.MONTH, onUnitSelected = { selected += it })
    tag(unitChip(RecurrenceUnit.MONTH)).assertIsSelected()
    tag(unitChip(RecurrenceUnit.DAY)).assertIsNotSelected()
    tag(unitChip(RecurrenceUnit.WEEK)).assertIsNotSelected()
    RecurrenceUnit.entries.forEach { tag(unitChip(it)).performClick() }
    assertEquals(RecurrenceUnit.entries, selected)
  }

  @Test
  fun theChipsAreReadWithTheNumberOfUnits() {
    setRepeat(every = 2)
    composeTestRule
        .onNode(
            hasText(resources.getQuantityString(R.plurals.addAppointmentRepeatUnitDays, 2)) and
                hasAnyAncestor(hasTestTag(unitChip(RecurrenceUnit.DAY))),
            useUnmergedTree = true,
        )
        .assertIsDisplayed()
  }

  // ---------- End date and summary ----------

  @Test
  fun noEndDateIsSaidOnTheButtonAndInTheSummary() {
    setRepeat(every = 2, unit = RecurrenceUnit.WEEK)
    tag(UNTIL_BUTTON).assertTextEquals(resources.getString(R.string.addAppointmentRepeatNoEnd))
    tag(SUMMARY)
        .assertTextEquals(
            resources.getString(
                R.string.addAppointmentRepeatSummaryNoEnd,
                recurrenceRhythm(RecurrenceUnit.WEEK, 2).asString(resources),
                dayMonthYearText(start, locale),
            )
        )
  }

  @Test
  fun anEndDateIsShownOnTheButtonAndInTheSummary() {
    setRepeat(every = 1, unit = RecurrenceUnit.DAY, untilDate = until)
    tag(UNTIL_BUTTON).assertTextEquals(dayMonthYearText(until, locale))
    tag(SUMMARY)
        .assertTextEquals(
            resources.getString(
                R.string.addAppointmentRepeatSummaryUntil,
                recurrenceRhythm(RecurrenceUnit.DAY, 1).asString(resources),
                dayMonthYearText(start, locale),
                dayMonthYearText(until, locale),
            )
        )
  }

  @Test
  fun theEndDateButtonReportsItsClicksOnlyWhenItCanPick() {
    var picks = 0
    setRepeat(onPickUntilDate = { picks++ })
    tag(UNTIL_BUTTON).assertIsEnabled().performClick()
    assertEquals(1, picks)
  }

  @Test
  fun theEndDateButtonIsDisabledWhenItCannotPick() {
    var picks = 0
    setRepeat(canPickUntilDate = false, onPickUntilDate = { picks++ })
    tag(UNTIL_BUTTON).assertIsNotEnabled().performClick()
    assertEquals(0, picks)
  }

  // ---------- Defaults, preview and French ----------

  @Test
  fun repeatWithoutParametersIsOff() {
    composeTestRule.setContent { AmberAppTheme { DisplayAppointmentRepeat() } }
    tag(RECURRENT_SWITCH).assertIsOff().performClick()
    tag(OPTIONS).assertDoesNotExist()
  }

  @Test
  fun previewShowsEveryTwoWeeksWithNoEnd() {
    composeTestRule.setContent { DisplayAppointmentRepeatPreview() }
    tag(EVERY_VALUE).assertTextEquals("2")
    tag(unitChip(RecurrenceUnit.WEEK)).assertIsSelected()
    // The default callbacks do nothing.
    tag(INCREASE_EVERY).performClick()
    tag(DECREASE_EVERY).performClick()
    tag(unitChip(RecurrenceUnit.DAY)).performClick()
    tag(UNTIL_BUTTON).performClick()
  }

  @Test
  @Config(qualifiers = "fr")
  fun theDatesAndTheTextsAreInFrench() {
    setRepeat(untilDate = until)
    assertEquals("fr", locale.language)
    tag(UNTIL_BUTTON).assertTextEquals(dayMonthYearText(until, Locale.FRENCH))
    tag(SUMMARY)
        .assertTextEquals(
            resources.getString(
                R.string.addAppointmentRepeatSummaryUntil,
                recurrenceRhythm(RecurrenceUnit.WEEK, 2).asString(resources),
                dayMonthYearText(start, Locale.FRENCH),
                dayMonthYearText(until, Locale.FRENCH),
            )
        )
  }
}
