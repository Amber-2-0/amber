// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconTextTestTags.BOX
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconTextTestTags.ICON
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags.BUTTON
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.CHAR_COUNTER
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.ERROR_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.MAX_CHAR_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.MAX_LINES_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.TEXT
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BUTTON_MIN_HEIGHT
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_BORDER_WIDTH
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DISABLED_ALPHA
import com.github.se.amber.ui.theme.DIVIDER_THICKNESS
import com.github.se.amber.ui.theme.ICON_IN_BOX
import com.github.se.amber.ui.theme.MAX_CHAR_DEFAULT
import com.github.se.amber.ui.theme.MAX_LINE_DEFAULT
import com.github.se.amber.ui.theme.MIN_LINE_DEFAULT
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import com.github.se.amber.ui.theme.WEIGHT_ONE

/**
 * Displays a title shared by caregiver screens.
 *
 * @param modifier Modifier applied to the title, including any caller-provided test tag.
 * @param title Text to display.
 * @param titleStyle Typography style of the title, e.g. a smaller one for a section title inside a
 *   screen. Null keeps the style of the screen titles.
 * @param padding space around the title. A popup puts the space on its header row instead.
 */
@Composable
fun DisplayCaregiverTitle(
    modifier: Modifier = Modifier,
    title: String,
    titleStyle: TextStyle? = null,
    padding: PaddingValues =
        PaddingValues(top = CAREGIVER_PADDING_SMALL, bottom = CAREGIVER_PADDING_MEDIUM),
) {
  // Do not force fillMaxWidth here: CenterAlignedTopAppBar centers wrap-content titles. Callers
  // that need a full-width block (e.g. a non-centered Column) pass Modifier.fillMaxWidth().
  Text(
      modifier = modifier.padding(padding),
      text = title,
      textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.primary,
      style = titleStyle ?: MaterialTheme.typography.headlineSmall,
  )
}

/**
 * Labels a group of caregiver actions with a compact heading and a subtle divider.
 *
 * The caller controls the space before each group through [modifier], so buttons within a group can
 * stay close together while separate groups have more breathing room.
 *
 * @param modifier Modifier applied to the full-width heading and divider group.
 * @param title Localized title displayed above the divider.
 * @param titleStyle Typography style of the title, e.g. a bigger one on a patient screen. Null
 *   keeps the style of the caregiver sections.
 */
@Composable
fun DisplayCaregiverSectionTitle(
    modifier: Modifier = Modifier,
    title: String = "",
    titleStyle: TextStyle? = null,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Text(
        text = title,
        color = MaterialTheme.colorScheme.primary,
        style = titleStyle ?: MaterialTheme.typography.titleSmall,
    )
    HorizontalDivider(
        modifier = Modifier.padding(top = CAREGIVER_PADDING_SMALL),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
  }
}

/**
 * Displays a group of caregiver actions under a [DisplayCaregiverSectionTitle]. The actions stay
 * close together; the caller sets the space between groups.
 *
 * @param title Localized title of the group. It has no default value: no title would be correct for
 *   every group, so each caller gives its own.
 * @param titleTestTag Test tag of the title. It has no default value: no tag would be correct for
 *   every group, so each caller gives its own.
 * @param content The actions of the group, such as [DisplayBoxWithIconText] rows.
 */
@Composable
fun DisplayCaregiverSection(
    title: String,
    titleTestTag: String,
    content: @Composable () -> Unit = {},
) {
  Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL)) {
    DisplayCaregiverSectionTitle(modifier = Modifier.testTag(titleTestTag), title = title)
    content()
  }
}

/** Test tags owned by [DisplayCaregiverButton]. */
object DisplayCaregiverButtonTestTags {
  const val TEXT = "caregiver_button_text"
  const val ICON = "caregiver_button_icon"
  const val BUTTON = "caregiver_button"
}

/** How a [DisplayCaregiverButton] is colored. */
enum class CaregiverButtonStyle {
  /** The usual filled button, in `tertiaryContainer` (peach). Red is reserved for [DESTRUCTIVE]. */
  MAIN,
  /** A filled button for an action that removes something, in the error color of the theme. */
  DESTRUCTIVE,
  /** A button outlined and written in the error color, on the surface of the popup. */
  OUTLINED,
  /** A tonal button (`secondaryContainer`) for leaving without doing anything, such as Cancel. */
  NEUTRAL,
}

/**
 * Displays a caregiver button with optional icon content.
 *
 * An icon and its content description must either both be provided or both be omitted. If there is
 * no icon, the text is centered. If there is an icon, the text is on the left and the icon on the
 * right, unless [iconAboveText] places the icon above the text, or [iconBeforeText] places it just
 * before the centered text.
 *
 * @param modifier modifier applied to the button.
 * @param onClick callback invoked when the button is clicked.
 * @param enabled whether the button is enabled and can be clicked.
 * @param icon optional icon displayed on the button.
 * @param description content description for [icon], required when an icon is provided.
 * @param text text displayed on the button.
 * @param style style displayed by the text.
 * @param widthPercentage fraction of the available width occupied by the button.
 * @param paddingTextAndIcon padding applied between the button content and its edges.
 * @param buttonTestTag The test tag applied to the button.
 * @param iconAboveText places [icon] above [text]. Ignored when [icon] is null.
 * @param iconBeforeText places [icon] just before [text], both centered. Ignored when [icon] is
 *   null or [iconAboveText] is set.
 * @param buttonStyle how the button is colored. Defaults to [CaregiverButtonStyle.MAIN].
 */
@Composable
fun DisplayCaregiverButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    enabled: Boolean = true,
    icon: ImageVector? = null,
    description: String = "",
    text: String = stringResource(R.string.caregiverButtonDefaultText),
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    widthPercentage: Float = CAREGIVER_BUTTON_WIDTH_MEDIUM,
    paddingTextAndIcon: Dp = CAREGIVER_PADDING_SMALL,
    buttonTestTag: String = BUTTON,
    iconAboveText: Boolean = false,
    iconBeforeText: Boolean = false,
    buttonStyle: CaregiverButtonStyle = CaregiverButtonStyle.MAIN,
) {
  require((icon == null && description.isEmpty()) || (icon != null && description.isNotEmpty())) {
    "An icon requires a description, and a description requires an icon"
  }
  val colorScheme = MaterialTheme.colorScheme
  // A container color always goes with its `on` color.
  val (containerColor, contentColor) =
      when (buttonStyle) {
        CaregiverButtonStyle.MAIN ->
            colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        CaregiverButtonStyle.DESTRUCTIVE -> colorScheme.error to colorScheme.onError
        // Transparent: the outline sits on whatever tone is behind the button (e.g. a dialog).
        CaregiverButtonStyle.OUTLINED -> Color.Transparent to colorScheme.error
        CaregiverButtonStyle.NEUTRAL ->
            colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
      }
  // The outline of a disabled button fades with its label, so that it does not look pressable.
  val outlineColor =
      if (!enabled) colorScheme.onSurface.copy(alpha = DISABLED_ALPHA) else colorScheme.error
  Button(
      onClick = onClick,
      enabled = enabled,
      // The button takes the height of its content: multiline text expands without being clipped.
      modifier =
          modifier
              .fillMaxWidth(widthPercentage)
              .heightIn(min = BUTTON_MIN_HEIGHT)
              .testTag(buttonTestTag),
      // The icon and the text take the content color, which Material fades when disabled.
      colors =
          ButtonDefaults.buttonColors(
              containerColor = containerColor,
              contentColor = contentColor,
          ),
      shape = MaterialTheme.shapes.large,
      border =
          if (buttonStyle == CaregiverButtonStyle.OUTLINED) {
            BorderStroke(CAREGIVER_BUTTON_BORDER_WIDTH, outlineColor)
          } else {
            null
          },
  ) {
    val iconAboveTheText = iconAboveText && icon != null
    val iconContent: @Composable () -> Unit = {
      if (icon != null) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.testTag(DisplayCaregiverButtonTestTags.ICON),
        )
      }
    }
    val textContent: @Composable () -> Unit = {
      Text(
          text = text,
          modifier =
              Modifier.then(if (iconAboveTheText) Modifier.fillMaxWidth() else Modifier)
                  .testTag(DisplayCaregiverButtonTestTags.TEXT),
          textAlign = TextAlign.Center,
          style = style,
      )
    }
    if (iconAboveTheText) {
      Column(
          modifier = Modifier.fillMaxWidth().padding(paddingTextAndIcon),
          verticalArrangement =
              Arrangement.spacedBy(CAREGIVER_PADDING_SMALL, Alignment.CenterVertically),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        iconContent()
        textContent()
      }
    } else {
      Row(
          modifier = Modifier.fillMaxWidth().padding(paddingTextAndIcon),
          horizontalArrangement =
              when {
                icon == null -> Arrangement.Center
                iconBeforeText ->
                    Arrangement.spacedBy(CAREGIVER_PADDING_SMALL, Alignment.CenterHorizontally)
                else -> Arrangement.SpaceBetween
              },
          verticalAlignment = Alignment.CenterVertically,
      ) {
        if (iconBeforeText) {
          iconContent()
          textContent()
        } else {
          textContent()
          iconContent()
        }
      }
    }
  }
}

/** Test tags owned by [DisplayCaregiverIconButton]. */
object DisplayCaregiverIconButtonTestTags {
  const val BUTTON = "display_caregiver_icon_button"
}

/** How a [DisplayCaregiverIconButton] is colored. */
enum class CaregiverIconButtonStyle {
  /** The usual filled circle, in `primary`. */
  MAIN,
  /** A peach circle (`tertiaryContainer`), such as the stepper − / + controls. */
  PEACH,
}

/**
 * Displays a circular caregiver button holding an icon, or a loading spinner.
 *
 * [DisplayCaregiverButton] always includes a text label and a width fraction, so an icon-only
 * control uses its own container color and content color. The content description is set on the
 * button itself so that screen readers announce the button, not its icon.
 *
 * @param modifier modifier applied to the button.
 * @param icon icon displayed on the button.
 * @param description content description of the button.
 * @param enabled whether the button accepts clicks.
 * @param showSpinner replaces the icon with a loading spinner when true.
 * @param onClick called when the button is clicked.
 * @param testTag test tag of the button.
 * @param spinnerTestTag test tag of the spinner. No tag is set when empty.
 * @param buttonStyle how the button is colored. Defaults to [CaregiverIconButtonStyle.MAIN].
 */
@Composable
fun DisplayCaregiverIconButton(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Add,
    description: String = "",
    enabled: Boolean = true,
    showSpinner: Boolean = false,
    onClick: () -> Unit = {},
    testTag: String = DisplayCaregiverIconButtonTestTags.BUTTON,
    spinnerTestTag: String = "",
    buttonStyle: CaregiverIconButtonStyle = CaregiverIconButtonStyle.MAIN,
) {
  val colorScheme = MaterialTheme.colorScheme
  val (resolvedContainer, resolvedContent) =
      when (buttonStyle) {
        CaregiverIconButtonStyle.MAIN -> colorScheme.tertiary to colorScheme.onTertiary
        CaregiverIconButtonStyle.PEACH ->
            colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
      }
  FilledIconButton(
      onClick = onClick,
      enabled = enabled,
      modifier = modifier.semantics { contentDescription = description }.testTag(testTag),
      shape = CircleShape,
      colors =
          IconButtonDefaults.filledIconButtonColors(
              containerColor = resolvedContainer,
              contentColor = resolvedContent,
              disabledContainerColor = resolvedContainer.copy(alpha = DISABLED_ALPHA),
              disabledContentColor = resolvedContent.copy(alpha = DISABLED_ALPHA),
          ),
  ) {
    if (showSpinner) {
      CircularProgressIndicator(
          modifier =
              Modifier.size(CAREGIVER_ICON_SIZE)
                  .then(
                      if (spinnerTestTag.isNotEmpty()) Modifier.testTag(spinnerTestTag)
                      else Modifier
                  ),
          color = LocalContentColor.current,
      )
    } else {
      Icon(
          imageVector = icon,
          contentDescription = null,
          modifier = Modifier.size(CAREGIVER_ICON_SIZE),
      )
    }
  }
}

/** Test tags owned by [DisplayTextField]. */
object DisplayTextFieldTestTags {
  const val TEXT = "display_textField_text"
  const val MAX_LINES_MESSAGE = "display_textField_max_lines"
  const val MAX_CHAR_MESSAGE = "display_textField_max_char"
  const val CHAR_COUNTER = "display_textField_char_counter"
  const val ERROR_MESSAGE = "display_textField_error_message"
}

/**
 * Displays a text field with optional validation feedback.
 *
 * @param modifier The modifier applied to the text field.
 * @param value The current text field value.
 * @param onValueChange The callback invoked when the text changes.
 * @param label The label displayed for the text field.
 * @param placeholder The optional placeholder displayed when the field is empty.
 * @param emptyErrorMessage The optional error message displayed when the field is empty after
 *   focus.
 * @param error The optional error message displayed under the field, e.g. for a wrong format; it is
 *   shown instead of [emptyErrorMessage].
 * @param containerModifier The modifier applied to the outer column that wraps the field and its
 *   error; use this for the component's width, padding, alignment, or weight. [modifier] stays on
 *   the editable field for tags, focus, or height.
 * @param minLines The minimum number of lines displayed by the text field.
 * @param maxLines The maximum number of lines displayed by the text field.
 * @param maxChar The maximum number of character displayed by the text field.
 * @param singleLine Whether the text stays on one line, Enter not adding a new one; [maxLines] is
 *   then ignored.
 */
@Composable
fun DisplayTextField(
    modifier: Modifier = Modifier,
    value: String = "",
    onValueChange: (String) -> Unit = {},
    label: String = "",
    placeholder: String? = null,
    emptyErrorMessage: String? = null,
    minLines: Int = MIN_LINE_DEFAULT,
    maxLines: Int = MAX_LINE_DEFAULT,
    maxChar: Int = MAX_CHAR_DEFAULT,
    singleLine: Boolean = false,
    error: String? = null,
    containerModifier: Modifier = Modifier,
) {
  assert(maxChar > 0)
  assert(minLines > 0)

  var hasBeenFocused by remember { mutableStateOf(false) }
  val interactionSource = remember { MutableInteractionSource() }
  val isFocused by interactionSource.collectIsFocusedAsState()
  val isError = error != null
  val shape = MaterialTheme.shapes.large
  val colorScheme = MaterialTheme.colorScheme
  // Warm beige outline; error still uses the theme's error border.
  val colors =
      OutlinedTextFieldDefaults.colors(
          focusedBorderColor = colorScheme.outline,
          unfocusedBorderColor = colorScheme.outline,
      )
  val textColor =
      when {
        isError -> colors.errorTextColor
        isFocused -> colors.focusedTextColor
        else -> colors.unfocusedTextColor
      }
  // Half the floating label's height, the room OutlinedTextField keeps above its outline
  val floatingLabelRoom =
      with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() / 2 }

  // One Column so a parent Box cannot stack the field and its error on top of each other.
  // Keep [modifier] on the focusable field so caller testTags still hit RequestFocus / Error.
  Column(modifier = containerModifier.fillMaxWidth()) {
    // The body of an OutlinedTextField, so that the error read by accessibility services is the
    // message shown under the field.
    CompositionLocalProvider(LocalTextSelectionColors provides colors.textSelectionColors) {
      BasicTextField(
          value = value,
          onValueChange = onValueChange,
          modifier =
              modifier
                  .fillMaxWidth()
                  .onFocusChanged { focusState -> if (focusState.isFocused) hasBeenFocused = true }
                  .testTag(TEXT)
                  // Like OutlinedTextField, so accessibility services say the field has an error
                  .semantics(mergeDescendants = true) { if (error != null) error(error) }
                  .padding(top = floatingLabelRoom),
          textStyle = LocalTextStyle.current.copy(color = textColor),
          cursorBrush = SolidColor(if (isError) colors.errorCursorColor else colors.cursorColor),
          interactionSource = interactionSource,
          singleLine = singleLine,
          minLines = minLines,
          maxLines = if (singleLine) 1 else maxLines,
          decorationBox = { innerTextField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = value,
                visualTransformation = VisualTransformation.None,
                innerTextField = innerTextField,
                // No fixed text style, so the label shrinks when it floats and fits in the gap
                label = { Text(text = label) },
                placeholder =
                    placeholder?.let { { Text(it, style = MaterialTheme.typography.bodyMedium) } },
                singleLine = singleLine,
                enabled = true,
                isError = isError,
                interactionSource = interactionSource,
                colors = colors,
                container = {
                  OutlinedTextFieldDefaults.Container(
                      enabled = true,
                      isError = isError,
                      interactionSource = interactionSource,
                      colors = colors,
                      shape = shape,
                      focusedBorderThickness = CAREGIVER_BUTTON_BORDER_WIDTH,
                      unfocusedBorderThickness = CAREGIVER_BUTTON_BORDER_WIDTH,
                  )
                },
            )
          },
      )
    }

    Text(
        modifier = Modifier.testTag(CHAR_COUNTER),
        text =
            pluralStringResource(
                R.plurals.textFieldCharCount,
                value.length,
                value.length,
                maxChar,
            ),
        color = if (value.length >= maxChar) colorScheme.error else colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    if (value.length >= maxChar && hasBeenFocused) {
      Text(
          modifier = Modifier.testTag(MAX_CHAR_MESSAGE),
          text = pluralStringResource(R.plurals.textFieldMaxCharReached, maxChar, maxChar),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
    if (!singleLine && value.lines().size >= maxLines && hasBeenFocused) {
      Text(
          modifier = Modifier.testTag(MAX_LINES_MESSAGE),
          text = pluralStringResource(R.plurals.textFieldMaxLinesReached, maxLines, maxLines),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
    val shownError = error ?: emptyErrorMessage?.takeIf { value.isBlank() && hasBeenFocused }
    if (shownError != null) {
      Text(
          modifier = Modifier.testTag(ERROR_MESSAGE),
          text = shownError,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/** Test tags owned by [DisplayBoxWithIconText]. */
object DisplayBoxWithIconTextTestTags {
  const val ICON = "box_with_icon_text_icon_"
  const val TEXT = "box_with_icon_text_text"
  const val BOX = "box_with_icon_text_box"
  const val CHEVRON = "box_with_icon_text_chevron"
}

/**
 * Displays a tinted, fully clickable row with a circular icon and a label. Use it for one entry in
 * a list of actions.
 *
 * @param modifier The modifier applied to the action container.
 * @param icon The icon shown inside the button.
 * @param contentDescription The accessibility description of the icon. Leave it empty when [text]
 *   already names the action, so that it is not read twice.
 * @param text The text displayed next to the button.
 * @param style The typography style of [text].
 * @param containerColor The color of the row. Give `errorContainer` for an action that cannot be
 *   undone.
 * @param contentColor The color of [text] and of the chevron; it MUST be the `on` color of
 *   [containerColor].
 * @param iconContainerColor The color of the circle behind the icon. Give `error` for an action
 *   that cannot be undone.
 * @param iconColor The color of the icon; it MUST be the `on` color of [iconContainerColor].
 * @param iconTextSpacing The space between the icon and the text.
 * @param iconBoxSize The size of the circle behind the icon. Patient rows pass a larger one.
 * @param contentPadding The padding inside the row. Patient rows pass a larger one.
 * @param showChevron whether a trailing chevron marks that the row opens another screen.
 * @param onClick The callback invoked when the box is pressed.
 */
@Composable
fun DisplayBoxWithIconText(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.BlurOn, // chose BlurOn for aesthetic reason.
    contentDescription: String = "",
    text: String = "",
    style: TextStyle = MaterialTheme.typography.titleSmall,
    containerColor: Color = MaterialTheme.colorScheme.tertiaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    iconContainerColor: Color = MaterialTheme.colorScheme.surface,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    iconTextSpacing: Dp = CAREGIVER_PADDING_MEDIUM,
    iconBoxSize: Dp = SURFACE_MEDIUM,
    contentPadding: Dp = CAREGIVER_PADDING_MEDIUM,
    showChevron: Boolean = true,
    onClick: () -> Unit = {},
) {
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .background(containerColor)
              .clickable(role = Role.Button, onClick = onClick)
              .padding(contentPadding)
              .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(iconTextSpacing),
  ) {
    Box(
        modifier =
            Modifier.size(iconBoxSize)
                .clip(CircleShape)
                .background(iconContainerColor)
                .testTag(BOX),
        contentAlignment = Alignment.Center,
    ) {
      Icon(
          modifier = Modifier.size(iconBoxSize * ICON_IN_BOX).testTag(ICON),
          imageVector = icon,
          // Without a description the icon is decorative: TalkBack reads the text of the row
          contentDescription = contentDescription.ifEmpty { null },
          tint = iconColor,
      )
    }

    Text(
        modifier = Modifier.weight(WEIGHT_ONE).testTag(DisplayBoxWithIconTextTestTags.TEXT),
        text = text,
        color = contentColor,
        style = style,
    )
    if (showChevron) {
      Icon(
          modifier = Modifier.testTag(DisplayBoxWithIconTextTestTags.CHEVRON),
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = null,
          tint = contentColor,
      )
    }
  }
}

/** Test tags owned by [DisplayCaregiverStepper]. */
object DisplayCaregiverStepperTestTags {
  const val DECREASE = "caregiver_stepper_decrease"
  const val VALUE = "caregiver_stepper_value"
  const val INCREASE = "caregiver_stepper_increase"
}

/**
 * Displays a stepper: a value between a minus and a plus button, made of
 * [DisplayCaregiverIconButton]s.
 *
 * Side by side, it shows the minus button, the value, then the plus button. Stacked, it shows the
 * plus button on top, then the value, the minus button and the [label] under them, like one column
 * of a time picker. The stepper only shows the value it is given and reports the clicks: the caller
 * owns the value and its limits.
 *
 * @param modifier modifier applied to the stepper.
 * @param value the value shown between the buttons.
 * @param onDecrease called by the minus button.
 * @param onIncrease called by the plus button.
 * @param canDecrease whether the minus button accepts clicks.
 * @param canIncrease whether the plus button accepts clicks.
 * @param decreaseDescription content description of the minus button.
 * @param increaseDescription content description of the plus button.
 * @param label what the value counts, such as "days". Shown under a stacked stepper, after a side
 *   by side one. Nothing is shown when it is empty.
 * @param isVertical whether the buttons are stacked instead of side by side.
 * @param decreaseTestTag test tag of the minus button.
 * @param valueTestTag test tag of the value.
 * @param increaseTestTag test tag of the plus button.
 */
@Composable
fun DisplayCaregiverStepper(
    modifier: Modifier = Modifier,
    value: String = "0",
    onDecrease: () -> Unit = {},
    onIncrease: () -> Unit = {},
    canDecrease: Boolean = true,
    canIncrease: Boolean = true,
    decreaseDescription: String = stringResource(R.string.caregiverStepperLess),
    increaseDescription: String = stringResource(R.string.caregiverStepperMore),
    label: String = "",
    isVertical: Boolean = false,
    decreaseTestTag: String = DisplayCaregiverStepperTestTags.DECREASE,
    valueTestTag: String = DisplayCaregiverStepperTestTags.VALUE,
    increaseTestTag: String = DisplayCaregiverStepperTestTags.INCREASE,
) {
  val decreaseButton: @Composable () -> Unit = {
    DisplayCaregiverIconButton(
        icon = Icons.Default.Remove,
        description = decreaseDescription,
        enabled = canDecrease,
        onClick = onDecrease,
        testTag = decreaseTestTag,
        buttonStyle = CaregiverIconButtonStyle.PEACH,
    )
  }
  val increaseButton: @Composable () -> Unit = {
    DisplayCaregiverIconButton(
        icon = Icons.Default.Add,
        description = increaseDescription,
        enabled = canIncrease,
        onClick = onIncrease,
        testTag = increaseTestTag,
        buttonStyle = CaregiverIconButtonStyle.PEACH,
    )
  }
  val valueText: @Composable () -> Unit = {
    Text(
        modifier = Modifier.testTag(valueTestTag),
        text = value,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge,
        textAlign = TextAlign.Center,
    )
  }
  val labelText: @Composable () -> Unit = {
    if (label.isNotEmpty()) {
      Text(
          text = label,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.labelLarge,
          textAlign = TextAlign.Center,
      )
    }
  }

  if (isVertical) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      increaseButton()
      valueText()
      decreaseButton()
      labelText()
    }
  } else {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      decreaseButton()
      valueText()
      increaseButton()
      labelText()
    }
  }
}

/** Test tags owned by [DisplayCaregiverRemovableList]. */
object DisplayCaregiverRemovableListTestTags {
  const val LIST = "caregiver_removable_list"

  /** The row of the item at [index]. */
  fun item(index: Int) = "caregiver_removable_list_item_$index"

  /** The remove button of the item at [index]. */
  fun remove(index: Int) = "caregiver_removable_list_remove_$index"
}

/**
 * Displays a list of items in a tinted box, one row per item: an icon, the text of the item, then a
 * button that removes it. A line separates two rows. Nothing is shown for an empty list.
 *
 * The list only shows the items it is given and reports the clicks: the caller removes the item.
 *
 * @param modifier modifier applied to the box.
 * @param items the texts of the items, in the order they are shown.
 * @param icon the icon at the start of each row. It only decorates the row.
 * @param removeDescription gives the content description of the remove button of an item, from the
 *   text of the item.
 * @param onRemove called with the index of the item whose remove button is clicked.
 * @param testTag test tag of the box.
 */
@Composable
fun DisplayCaregiverRemovableList(
    modifier: Modifier = Modifier,
    items: List<String> = emptyList(),
    icon: ImageVector = Icons.Outlined.Notifications,
    removeDescription: (String) -> String = removableListDescription(),
    onRemove: (Int) -> Unit = {},
    testTag: String = DisplayCaregiverRemovableListTestTags.LIST,
) {
  if (items.isNotEmpty()) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .testTag(testTag)
    ) {
      items.forEachIndexed { index, item ->
        if (index > 0) {
          HorizontalDivider(
              thickness = DIVIDER_THICKNESS,
              color = MaterialTheme.colorScheme.outlineVariant,
          )
        }
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = CAREGIVER_PADDING_MEDIUM, end = CAREGIVER_PADDING_SMALL)
                    .testTag(DisplayCaregiverRemovableListTestTags.item(index)),
            horizontalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
              imageVector = icon,
              contentDescription = null,
              modifier = Modifier.size(CAREGIVER_ICON_SIZE),
              tint = MaterialTheme.colorScheme.onSurface,
          )
          Text(
              modifier = Modifier.weight(WEIGHT_ONE),
              text = item,
              color = MaterialTheme.colorScheme.onSurface,
              style = MaterialTheme.typography.titleSmall,
          )
          IconButton(
              modifier = Modifier.testTag(DisplayCaregiverRemovableListTestTags.remove(index)),
              onClick = { onRemove(index) },
          ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = removeDescription(item),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

/**
 * The default content description of the remove buttons of [DisplayCaregiverRemovableList]: "Remove
 * " followed by the text of the item, in the app language.
 */
@Composable
private fun removableListDescription(): (String) -> String {
  val resources = LocalResources.current
  return { item -> resources.getString(R.string.caregiverRemovableListRemove, item) }
}

/** Preview of [DisplayBoxWithIconText] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayBoxWithIconTextPreview() {
  AmberAppTheme { DisplayBoxWithIconText() }
}

/** Preview of [DisplayCaregiverButton] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun DisplayCaregiverButtonPreview() {
  AmberAppTheme { DisplayCaregiverButton() }
}

/** Preview of [DisplayCaregiverButton] with the icon above the text. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayCaregiverButtonIconAboveTextPreview() {
  AmberAppTheme {
    DisplayCaregiverButton(
        icon = Icons.Default.Add,
        description = stringResource(R.string.caregiverIconButtonAdd),
        iconAboveText = true,
    )
  }
}

/** Preview of [DisplayCaregiverIconButton] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
internal fun DisplayCaregiverIconButtonPreview() {
  AmberAppTheme {
    DisplayCaregiverIconButton(description = stringResource(R.string.caregiverIconButtonAdd))
  }
}

/** Preview of [DisplayCaregiverTitle] using the Amber application theme. */
@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun DisplayCaregiverTitlePreview() {
  AmberAppTheme { DisplayCaregiverTitle(title = "Title") }
}

/** Previews the shared section heading with the localized People label and the app theme. */
@Preview(showBackground = true)
@Composable
internal fun DisplayCaregiverSectionTitlePreview() {
  AmberAppTheme {
    DisplayCaregiverSectionTitle(title = stringResource(R.string.caregiverParameterPeopleSection))
  }
}

/** Preview of [DisplayCaregiverStepper], side by side and stacked with a label. */
@Preview(showBackground = true)
@Composable
internal fun DisplayCaregiverStepperPreview() {
  AmberAppTheme {
    Column(verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_MEDIUM)) {
      DisplayCaregiverStepper(value = "2", canDecrease = false)
      DisplayCaregiverStepper(value = "1", label = "days", isVertical = true)
    }
  }
}

/** Preview of [DisplayCaregiverRemovableList] holding two names. */
@Preview(showBackground = true)
@Composable
internal fun DisplayCaregiverRemovableListPreview() {
  AmberAppTheme { DisplayCaregiverRemovableList(items = listOf("Mum", "Paul")) }
}
