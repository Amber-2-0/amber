// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
 * @param modifier The layout and styling applied to the picker.
 * @param mode Whether the columns edit a time of day or a duration.
 * @param initialHour The hour shown before the user makes a selection.
 * @param initialMinute The minute shown before the user makes a selection.
 * @param onHourMinuteSelected Receives the current hour and minute when a column is confirmed.
 */
@Composable
fun DisplayScrollableHourMinutePicker(
    modifier: Modifier = Modifier,
    mode: HourMinutePickerMode = HourMinutePickerMode.TIME,
    initialHour: Int = 0,
    initialMinute: Int = 0,
    onHourMinuteSelected: (hour: Int, minute: Int) -> Unit = { _, _ -> },
) {
  val isTime = mode == HourMinutePickerMode.TIME
  val hourRange = MIN_HOUR_MINUTE..if (isTime) MAX_TIME_HOUR else MAX_DURATION_HOUR
  var hour by remember { mutableIntStateOf(initialHour.coerceIn(hourRange)) }
  var minute by remember { mutableIntStateOf(initialMinute.coerceIn(minuteRange(mode, hour))) }
  val minuteRange = minuteRange(mode, hour)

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
                  value = formatHourMinute(hour),
                  items = hourRange.map(::formatHourMinute),
                  selectedIndex = hour - hourRange.first,
                  tagSuffix = DatePickerTestTags.HOUR,
                  onSelected = { index ->
                    hour = hourRange.first + index
                    minute = minute.coerceIn(minuteRange(mode, hour))
                    onHourMinuteSelected(hour, minute)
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
                  value = formatHourMinute(minute),
                  items = minuteRange.map(::formatHourMinute),
                  selectedIndex = minute - minuteRange.first,
                  tagSuffix = DatePickerTestTags.MINUTE,
                  onSelected = { index ->
                    minute = minuteRange.first + index
                    onHourMinuteSelected(hour, minute)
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
