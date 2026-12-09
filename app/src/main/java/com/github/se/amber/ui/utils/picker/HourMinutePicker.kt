// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme

/** Whether the hour/minute picker edits a clock time or a duration. */
enum class HourMinutePickerMode {
  /** Hours from 0 to 23, labeled Hour and Minute. */
  TIME,

  /**
   * Hours from 0 to 24, labeled Hours and Minutes. 24 hours forces minutes to 0, and 0 hours starts
   * minutes at 1, so the duration is never 0.
   */
  DURATION,
}

/**
 * Displays a picker for an hour and a minute: a clock time, or a duration.
 *
 * There is no Unknown choice. In [HourMinutePickerMode.DURATION], choosing 24 hours forces minutes
 * to 0 and the minute list then only offers 00; choosing 0 hours removes 00 from the minute list.
 *
 * The picker keeps no value of its own: it always shows [hour] and [minute], so the caller stays
 * the single owner of the value and must pass back what it stores from [onHourMinuteSelected].
 *
 * @param modifier The layout and styling applied to the picker.
 * @param mode Whether the columns edit a time of day or a duration.
 * @param hour The hour to display, clamped to the hours allowed by [mode].
 * @param minute The minute to display, clamped to the minutes allowed for [hour].
 * @param onHourMinuteSelected Receives the chosen hour and minute when a column is confirmed.
 */
@Composable
fun DisplayScrollableHourMinutePicker(
    modifier: Modifier = Modifier,
    mode: HourMinutePickerMode = HourMinutePickerMode.TIME,
    hour: Int = 0,
    minute: Int = 0,
    onHourMinuteSelected: (hour: Int, minute: Int) -> Unit = { _, _ -> },
) {
  val isTime = mode == HourMinutePickerMode.TIME
  val hourRange = MIN_HOUR_MINUTE..if (isTime) MAX_TIME_HOUR else MAX_DURATION_HOUR
  val shownHour = hour.coerceIn(hourRange)
  val minuteRange = minuteRange(mode, shownHour)
  val shownMinute = minute.coerceIn(minuteRange)

  ScrollablePickerRow(
      modifier = modifier,
      columns =
          listOf(
              PickerColumn(
                  label =
                      stringResource(
                          if (isTime) R.string.datePickerHour else R.string.datePickerHours
                      ),
                  dialogTitle =
                      stringResource(
                          if (isTime) R.string.datePickerSelectHour
                          else R.string.datePickerSelectHours
                      ),
                  value = formatHourMinute(shownHour),
                  items = hourRange.map(::formatHourMinute),
                  selectedIndex = shownHour - hourRange.first,
                  tagSuffix = DatePickerTestTags.HOUR,
                  onSelected = { index ->
                    val newHour = hourRange.first + index
                    onHourMinuteSelected(newHour, shownMinute.coerceIn(minuteRange(mode, newHour)))
                  },
              ),
              PickerColumn(
                  label =
                      stringResource(
                          if (isTime) R.string.datePickerMinute else R.string.datePickerMinutes
                      ),
                  dialogTitle =
                      stringResource(
                          if (isTime) R.string.datePickerSelectMinute
                          else R.string.datePickerSelectMinutes
                      ),
                  value = formatHourMinute(shownMinute),
                  items = minuteRange.map(::formatHourMinute),
                  selectedIndex = shownMinute - minuteRange.first,
                  tagSuffix = DatePickerTestTags.MINUTE,
                  onSelected = { index ->
                    onHourMinuteSelected(shownHour, minuteRange.first + index)
                  },
              ),
          ),
  )
}

/** The minutes offered for [hour] in [mode]. */
private fun minuteRange(mode: HourMinutePickerMode, hour: Int): IntRange =
    when {
      mode == HourMinutePickerMode.TIME -> MIN_HOUR_MINUTE..MAX_MINUTE
      hour == MAX_DURATION_HOUR -> MIN_HOUR_MINUTE..MIN_HOUR_MINUTE
      hour == MIN_HOUR_MINUTE -> MIN_DURATION_MINUTE..MAX_MINUTE
      else -> MIN_HOUR_MINUTE..MAX_MINUTE
    }

private fun formatHourMinute(value: Int): String = value.toString().padStart(2, '0')

private const val MIN_HOUR_MINUTE = 0
private const val MIN_DURATION_MINUTE = 1
private const val MAX_TIME_HOUR = 23
private const val MAX_DURATION_HOUR = 24
private const val MAX_MINUTE = 59

/** Preview of [DisplayScrollableHourMinutePicker] using the Amber application theme. */
// Not restartable: the restart code that Compose generates adds branches the tests can't reach,
// which lowers the coverage. For the preview, this aspect doesn't matter.
@NonRestartableComposable
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayScrollableHourMinutePickerPreview() {
  AmberAppTheme(dynamicColor = false) { DisplayScrollableHourMinutePicker() }
}
