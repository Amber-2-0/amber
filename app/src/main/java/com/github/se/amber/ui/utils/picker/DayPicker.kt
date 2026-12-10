// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.ui.theme.AmberAppTheme
import java.time.LocalDate
import java.time.YearMonth

/**
 * Displays a picker for a whole day between [minDate] and [maxDate], such as the last day of a
 * repeating appointment. Unlike [DisplayScrollableDatePicker], the year, the month and the day are
 * all required, and the days may lie in the future.
 *
 * Each box only offers the values that keep the day between the two limits. When a new year or
 * month makes the day impossible, the day moves to the closest one allowed: 31 March becomes 30
 * April, and a day before [minDate] becomes [minDate].
 *
 * The picker keeps no value of its own: it always shows [date], so the caller stays the single
 * owner of the value and must pass back what it stores from [onDateSelected].
 *
 * @param modifier The layout and styling applied to the picker.
 * @param date The day to display, moved between [minDate] and [maxDate] when it lies outside.
 * @param minDate The first day that can be picked.
 * @param maxDate The last day that can be picked. It can't be before [minDate].
 * @param onDateSelected Receives the chosen day when a box is confirmed.
 */
@Composable
fun DisplayScrollableDayPicker(
    modifier: Modifier = Modifier,
    date: LocalDate,
    minDate: LocalDate,
    maxDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit = {},
) {
  require(!maxDate.isBefore(minDate)) { "maxDate $maxDate is before minDate $minDate" }
  val shown = date.coerceIn(minDate, maxDate)
  // Month names follow the app language
  val locale = LocalConfiguration.current.locales[0]

  ScrollablePickerRow(
      modifier = modifier,
      columns =
          DateField.entries.map { field ->
            val range = dayFieldRange(field, shown, minDate, maxDate)
            val value = dayFieldValue(field, shown)
            PickerColumn(
                label = stringResource(field.labelRes),
                dialogTitle = stringResource(field.dialogTitleRes),
                value = field.formatCompact(value, locale),
                items = range.map { field.format(it, locale) },
                selectedIndex = value - range.first,
                tagSuffix = field.name,
                onSelected = { index ->
                  onDateSelected(shown.withDayField(field, range.first + index, minDate, maxDate))
                },
            )
          },
  )
}

/**
 * The values [field] can take for [date] so that the day stays between [minDate] and [maxDate]. The
 * months are limited in the first and the last year, and the days in the first and the last month.
 */
internal fun dayFieldRange(
    field: DateField,
    date: LocalDate,
    minDate: LocalDate,
    maxDate: LocalDate,
): IntRange =
    when (field) {
      DateField.YEAR -> minDate.year..maxDate.year
      DateField.MONTH -> {
        val first = if (date.year == minDate.year) minDate.monthValue else FIRST_MONTH
        val last = if (date.year == maxDate.year) maxDate.monthValue else LAST_MONTH
        first..last
      }
      DateField.DAY -> {
        val month = YearMonth.from(date)
        val first = if (month == YearMonth.from(minDate)) minDate.dayOfMonth else FIRST_DAY
        val last =
            if (month == YearMonth.from(maxDate)) maxDate.dayOfMonth else date.lengthOfMonth()
        first..last
      }
    }

/** The value of [field] in [date]: its year, its month from 1 to 12, or its day of the month. */
internal fun dayFieldValue(field: DateField, date: LocalDate): Int =
    when (field) {
      DateField.YEAR -> date.year
      DateField.MONTH -> date.monthValue
      DateField.DAY -> date.dayOfMonth
    }

/**
 * This day with [field] set to [value]. The day of the month shrinks to fit a shorter month, and
 * the result is moved between [minDate] and [maxDate].
 */
internal fun LocalDate.withDayField(
    field: DateField,
    value: Int,
    minDate: LocalDate,
    maxDate: LocalDate,
): LocalDate {
  val month =
      when (field) {
        DateField.YEAR -> YearMonth.of(value, monthValue)
        DateField.MONTH -> YearMonth.of(year, value)
        DateField.DAY -> YearMonth.from(this)
      }
  val day = if (field == DateField.DAY) value else dayOfMonth.coerceAtMost(month.lengthOfMonth())
  return month.atDay(day).coerceIn(minDate, maxDate)
}

private const val FIRST_MONTH = 1
private const val LAST_MONTH = 12
private const val FIRST_DAY = 1

/** Preview of [DisplayScrollableDayPicker] using the Amber application theme. */
// Not restartable: the restart code that Compose generates adds branches the tests can't reach,
// which lowers the coverage. For the preview, this aspect doesn't matter.
@NonRestartableComposable
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayScrollableDayPickerPreview() {
  val today = LocalDate.of(2026, 12, 7)
  AmberAppTheme(dynamicColor = false) {
    DisplayScrollableDayPicker(date = today, minDate = today, maxDate = today.plusYears(2))
  }
}
