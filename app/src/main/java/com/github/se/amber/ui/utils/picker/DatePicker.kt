// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils.picker

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DATE_PICKER_WIDTH_FRACTION
import com.github.se.amber.ui.theme.PADDING_MINI
import com.github.se.amber.ui.theme.PADDING_TINY
import com.github.se.amber.ui.theme.WEIGHT_ONE
import com.github.se.amber.ui.theme.YEAR_RANGE
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

internal object DatePickerTestTags {
  const val DIVIDER = "date_picker_divider"
  const val DIALOG = "date_picker_dialog"
  const val DIALOG_LIST = "date_picker_dialog_list"
  const val DONE_BUTTON = "date_picker_done_button"
  const val CANCEL_BUTTON = "date_picker_cancel_button"
  const val DISMISS_BUTTON = CANCEL_BUTTON
  const val MONTH_REQUIRED_ERROR = "date_picker_month_required_error"
  const val TITLE = "date_picker_title"

  const val HOUR = "HOUR"
  const val MINUTE = "MINUTE"

  fun dialogTitle(tagSuffix: String) = "date_picker_dialog_title_$tagSuffix"

  fun dialogTitle(field: DateField) = dialogTitle(field.name)

  fun box(tagSuffix: String) = "date_picker_box_$tagSuffix"

  fun box(field: DateField) = box(field.name)

  fun boxValue(tagSuffix: String) = "date_picker_box_value_$tagSuffix"

  fun boxValue(field: DateField) = boxValue(field.name)

  fun item(index: Int) = "date_picker_item_$index"
}

/**
 * A part of a date the user picks on its own: the year, the month or the day.
 *
 * The members read and change a [MemoryDate], whose month and day may be unknown. The extensions in
 * `BoundedDatePicker.kt` do the same for a whole [java.time.LocalDate] between two limits.
 *
 * @property labelRes the name shown on the field's box, as a string resource.
 * @property dialogTitleRes the title of the dialog that picks the field's value. It is a whole
 *   sentence per field, so each language can use its own grammar ("Choisir l'année", "Choisir le
 *   mois").
 */
enum class DateField(
    @param:StringRes val labelRes: Int,
    @param:StringRes val dialogTitleRes: Int,
) {
  YEAR(R.string.datePickerYear, R.string.datePickerSelectYear),
  MONTH(R.string.datePickerMonth, R.string.datePickerSelectMonth),
  DAY(R.string.datePickerDay, R.string.datePickerSelectDay);

  /**
   * Returns the valid values for this date field.
   *
   * @param date The date whose year and month determine the valid days.
   * @param currentYear The latest year available for a memory.
   */
  fun range(date: MemoryDate, currentYear: Int = Year.now().value): IntRange =
      when (this) {
        YEAR -> currentYear - YEAR_RANGE..currentYear
        MONTH -> 1..12
        DAY -> 1..(date.month?.let { YearMonth.of(date.year, it).lengthOfMonth() } ?: 0)
      }

  /**
   * Returns this field's value from the given date.
   *
   * @param date The date containing the field value to read.
   */
  fun valueIn(date: MemoryDate): Int? =
      when (this) {
        YEAR -> date.year
        MONTH -> date.month?.value
        DAY -> date.day
      }

  /**
   * Returns a date with this field replaced by [value].
   *
   * @param date The original date to update.
   * @param value The replacement field value, or null for an unknown month or day.
   * @return the MemoryDate updated.
   */
  fun applyTo(date: MemoryDate, value: Int?): MemoryDate =
      when (this) {
        YEAR -> date.copy(year = requireNotNull(value)).withValidDay()
        MONTH ->
            date
                .copy(month = value?.let(Month::of), day = if (value == null) null else date.day)
                .withValidDay()
        DAY -> date.copy(day = if (date.month == null) null else value)
      }

  /**
   * Formats this field's numeric value for a dialog choice. Months use their full localized names;
   * days use two digits, and years remain unchanged.
   *
   * @param value The numeric year, month (1 to 12), or day to display.
   * @param locale The locale used for month names: the app locale, so they are translated.
   * @return The label shown for this value in the selection dialog.
   */
  fun format(value: Int, locale: Locale): String =
      when (this) {
        YEAR -> "$value"
        MONTH -> Month.of(value).getDisplayName(TextStyle.FULL, locale)
        DAY -> value.toString().padStart(2, '0')
      }

  /**
   * Formats this field's value for its date box. Months use short localized names to fit the box;
   * years and days use the same labels as [format].
   *
   * @param value The numeric year, month (1 to 12), or day to display.
   * @param locale The locale used for month names: the app locale, so they are translated.
   * @return The label shown in the date box.
   */
  fun formatCompact(value: Int, locale: Locale): String =
      if (this == MONTH) Month.of(value).getDisplayName(TextStyle.SHORT, locale)
      else format(value, locale)
}

/** Keeps a known day valid when the selected month or year changes. */
private fun MemoryDate.withValidDay(): MemoryDate =
    if (month == null) copy(day = null)
    else copy(day = day?.coerceAtMost(YearMonth.of(year, month).lengthOfMonth()))

/**
 * Displays a picker for a memory date, under a "Date" heading. Month and day may be unknown.
 *
 * @param modifier The layout and styling applied to the picker.
 * @param initialDate The date shown before the user makes a selection.
 * @param onDateSelected Receives the selected date, including any unknown month or day.
 */
@Composable
fun DisplayScrollableDatePicker(
    modifier: Modifier = Modifier,
    initialDate: MemoryDate = MemoryDate(LocalDate.now().year),
    onDateSelected: (MemoryDate) -> Unit = {},
) {
  var date by remember { mutableStateOf(initialDate) }
  // Month names follow the app language
  val locale = LocalConfiguration.current.locales[0]
  val unknown = stringResource(R.string.datePickerUnknown)

  // Day cannot be chosen until month is specified
  var showMonthRequiredError by remember { mutableStateOf(false) }

  // Displays the date field (c.f year, month, and day)
  Column(modifier = modifier) {
    // Same heading as the other sections of the upload forms. Its padding leaves room for the box
    // labels, which sit on the top outline of the boxes.
    Text(
        text = stringResource(R.string.datePickerTitle),
        modifier =
            Modifier.padding(bottom = CAREGIVER_PADDING_MEDIUM).testTag(DatePickerTestTags.TITLE),
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.bodyLarge,
    )
    ScrollablePickerRow(
        columns =
            DateField.entries.map { field ->
              val range = field.range(date)
              val allowsUnknown = field != DateField.YEAR // Month and day can be unknown
              val choices = range.map { field.format(it, locale) }
              PickerColumn(
                  label = stringResource(field.labelRes),
                  dialogTitle = stringResource(field.dialogTitleRes),
                  value = field.valueIn(date)?.let { field.formatCompact(it, locale) } ?: "",
                  items = if (allowsUnknown) listOf(unknown) + choices else choices,
                  selectedIndex =
                      field.valueIn(date)?.let { it - range.first + if (allowsUnknown) 1 else 0 }
                          ?: 0,
                  tagSuffix = field.name,
                  // Disabling the day button when month is not selected would not detect tentative
                  // clicks on the day button, so we show an error instead
                  canOpen = field != DateField.DAY || date.month != null,
                  onBlockedClick = { showMonthRequiredError = true },
                  onSelected = { index ->
                    val value =
                        if (allowsUnknown && index == 0) null
                        else range.first + index - if (allowsUnknown) 1 else 0
                    date = field.applyTo(date, value)

                    // Clear error state
                    if (date.month != null) {
                      showMonthRequiredError = false
                    }
                    onDateSelected(date)
                  },
              )
            },
    )
    // Day cannot be selected before the month is
    if (showMonthRequiredError) {
      Text(
          modifier =
              Modifier.align(Alignment.End)
                  .padding(top = CAREGIVER_PADDING_SMALL)
                  .testTag(DatePickerTestTags.MONTH_REQUIRED_ERROR),
          text = stringResource(R.string.datePickerMonthRequired),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/**
 * One box of a [ScrollablePickerRow], with the choices of the dialog it opens.
 *
 * @property label The name shown on the box.
 * @property dialogTitle The title of the dialog that picks the value.
 * @property value The formatted current value shown in the box.
 * @property items The choices of the dialog, in list order.
 * @property selectedIndex The index of the current value in [items].
 * @property tagSuffix Suffix of the box and dialog title test tags.
 * @property canOpen Whether clicking the box opens its dialog; otherwise [onBlockedClick] is
 *   called.
 * @property onBlockedClick Called when the box is clicked while [canOpen] is false.
 * @property onSelected Receives the index of the chosen item in [items].
 */
internal data class PickerColumn(
    val label: String = "",
    val dialogTitle: String = "",
    val value: String = "",
    val items: List<String> = emptyList(),
    val selectedIndex: Int = 0,
    val tagSuffix: String = "",
    val canOpen: Boolean = true,
    val onBlockedClick: () -> Unit = {},
    val onSelected: (Int) -> Unit = {},
)

/**
 * Displays [columns] as a tinted row of boxes. Clicking a box opens a [ScrollablePickerDialog] with
 * its choices, and the chosen index is sent to that column.
 *
 * @param modifier The layout and styling applied to the row.
 * @param columns The boxes of the row, from left to right.
 */
@Composable
internal fun ScrollablePickerRow(
    modifier: Modifier = Modifier,
    columns: List<PickerColumn> = emptyList(),
) {
  var openIndex by remember { mutableStateOf<Int?>(null) }

  Row(
      modifier = modifier.fillMaxWidth(DATE_PICKER_WIDTH_FRACTION),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
  ) {
    columns.forEachIndexed { index, column ->
      DateBox(
          label = column.label,
          tagSuffix = column.tagSuffix,
          value = column.value,
          onClick = { if (column.canOpen) openIndex = index else column.onBlockedClick() },
          modifier = Modifier.weight(WEIGHT_ONE).testTag(DatePickerTestTags.box(column.tagSuffix)),
      )
    }
  }

  // Displayed a window when a box is clicked.
  // This window allows you to select a value for the column in question
  openIndex?.let { index ->
    val column = columns[index]
    ScrollablePickerDialog(
        title = column.dialogTitle,
        tagSuffix = column.tagSuffix,
        items = column.items,
        initialIndex = column.selectedIndex,
        onDismiss = { openIndex = null },
        onSelected = { selected ->
          column.onSelected(selected)
          openIndex = null
        },
    )
  }
}

/**
 * Displays one labeled value box in a scrollable picker row.
 *
 * @param modifier The layout and styling applied to the box.
 * @param label The field name shown above the value.
 * @param tagSuffix Suffix used for the box value test tag (`date_picker_box_value_<suffix>`).
 * @param value The formatted value shown in the box.
 * @param onClick Opens the selection dialog for this field.
 */
@Composable
private fun DateBox(
    modifier: Modifier = Modifier,
    label: String = "",
    tagSuffix: String = "",
    value: String = "",
    onClick: () -> Unit = {},
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val colorScheme = MaterialTheme.colorScheme
  val shape = MaterialTheme.shapes.large
  val isPlaceholder = value.isEmpty()
  val labelOffset =
      with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() / 2 }

  Box(modifier = modifier.padding(top = labelOffset)) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clip(shape)
                .border(BORDER_THICKNESS, colorScheme.outline, shape)
                .then(
                    if (isPressed) {
                      Modifier.background(colorScheme.surfaceContainerHighest)
                    } else Modifier.background(colorScheme.surface)
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(
                    horizontal = CAREGIVER_PADDING_SMALL,
                    vertical = CAREGIVER_PADDING_SMALL,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
          modifier = Modifier.testTag(DatePickerTestTags.boxValue(tagSuffix)),
          text = if (isPlaceholder) label else value,
          color = if (isPlaceholder) colorScheme.onSurfaceVariant else colorScheme.onSurface,
          style = MaterialTheme.typography.bodyMedium,
      )
      Icon(
          imageVector = Icons.Default.KeyboardArrowDown,
          contentDescription = null,
          modifier = Modifier.padding(start = PADDING_MINI).size(CAREGIVER_ICON_SIZE),
          tint = colorScheme.onSurfaceVariant,
      )
    }
    // Label sits on the outline, like an OutlinedTextField floating label.
    Text(
        text = label,
        modifier =
            Modifier.align(Alignment.TopStart)
                .offset(x = CAREGIVER_PADDING_SMALL, y = (-labelOffset))
                .background(colorScheme.background)
                .padding(horizontal = PADDING_TINY),
        color = colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
  }
}

/** Preview of [DisplayScrollableDatePicker] using the Amber application theme. */
// Not restartable: the restart code that Compose generates adds branches the tests can't reach,
// which lowers the coverage. For the preview, this aspect doesn't matter.
@NonRestartableComposable
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayScrollableDatePickerPreview() {
  AmberAppTheme(dynamicColor = false) { DisplayScrollableDatePicker() }
}
