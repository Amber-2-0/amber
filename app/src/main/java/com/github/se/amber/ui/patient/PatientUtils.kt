// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.patient

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.BORDER_THICKNESS_PATIENT
import com.github.se.amber.ui.theme.DIALOG_WIDTH
import com.github.se.amber.ui.theme.DISABLED_ALPHA
import com.github.se.amber.ui.theme.ICON_IN_BOX
import com.github.se.amber.ui.theme.MAX_CHAR_DEFAULT
import com.github.se.amber.ui.theme.MAX_LINE_DEFAULT
import com.github.se.amber.ui.theme.MIN_LINE_DEFAULT
import com.github.se.amber.ui.theme.PADDING_NULL
import com.github.se.amber.ui.theme.PATIENT_BUTTON_ELEVATION
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PATIENT_BUTTON_PADDING_BETWEEN
import com.github.se.amber.ui.theme.PATIENT_BUTTON_WIDTH
import com.github.se.amber.ui.theme.PATIENT_BUTTON_WIDTH_BIG
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.SURFACE_BIG
import com.github.se.amber.ui.theme.SURFACE_MEDIUM
import com.github.se.amber.ui.theme.WEIGHT_ONE

object PatientUtilsTestTags {
  const val TITLE = "PatientUtils_test_tag_title"
  const val BUTTON = "PatientUtils_test_tag_button"
  const val BUTTON_WITH_ICON = "PatientUtils_test_tag_button_with_icon"
  const val BUTTON_ICON = "PatientUtils_test_tag_button_icon"
  const val BUTTON_ICON_BOX = "PatientUtils_test_tag_button_icon_box"
  const val BUTTON_CHEVRON = "PatientUtils_test_tag_button_chevron"
  const val ICON_BUTTON = "PatientUtils_test_tag_icon_button"
  const val BOX_WITH_ICON_TEXT_ICON = "PatientUtils_test_tag_box_with_icon_text_icon"
  const val BOX_WITH_ICON_TEXT_TEXT = "PatientUtils_test_tag_box_with_icon_text_text"
  const val BOX_WITH_ICON_TEXT_BOX = "PatientUtils_test_tag_box_with_icon_text_box"
  const val BOX_WITH_ICON_TEXT_CHEVRON = "PatientUtils_test_tag_box_with_icon_text_chevron"
  const val TEXT_FIELD = "PatientUtils_test_tag_text_field"
  const val TEXT_FIELD_ERROR = "PatientUtils_test_tag_text_field_error"
  const val DIALOG = "PatientUtils_test_tag_dialog"
  const val DIALOG_CONFIRM = "PatientUtils_test_tag_dialog_confirm"
  const val DIALOG_DISMISS = "PatientUtils_test_tag_dialog_dismiss"
  const val DIALOG_CLOSE = "PatientUtils_test_tag_dialog_close"
}

/**
 * Displays the title for patient's Screen
 *
 * @param modifier modifier to apply to the text
 * @param title title to display
 * @param titleStyle typography style of the title
 * @param testTag test tag of the title
 */
@NonRestartableComposable
@Composable
fun DisplayPatientTitle(
    modifier: Modifier = Modifier,
    title: String = "",
    titleStyle: TextStyle = MaterialTheme.typography.headlineLarge,
    testTag: String = PatientUtilsTestTags.TITLE,
) {
  // Do not force fillMaxWidth here: CenterAlignedTopAppBar centers wrap-content titles. Callers
  // that need a full-width block (e.g. a non-centered Column) pass Modifier.fillMaxWidth().
  Text(
      text = title,
      color = MaterialTheme.colorScheme.primary,
      style = titleStyle,
      modifier =
          modifier
              .padding(top = PATIENT_PADDING_SMALL, bottom = PATIENT_PADDING_MEDIUM)
              .testTag(testTag),
      textAlign = TextAlign.Center,
  )
}

/** How a [DisplayPatientButton] is colored. */
enum class PatientButtonStyle {
  /** The usual filled button, in `tertiaryContainer` (peach). Red is reserved for [DESTRUCTIVE]. */
  MAIN,
  /** A filled button for an irreversible action, in `primary`. */
  DESTRUCTIVE,
  /**
   * A white (`surfaceContainerLowest`) button with a `primary` outline, for a secondary action such
   * as show/hide details on a media card.
   */
  OUTLINED,
  /** A tonal button (`secondaryContainer`) for a softer filled action, such as sign-out. */
  NEUTRAL,
  /**
   * A peach tonal button (`tertiaryContainer`) for leaving without doing anything, such as Cancel.
   */
  PEACH,
}

/**
 * Displays a button with a label, an optional icon, and a click action.
 *
 * This button needs to be displayed in Scrollable Screens only ! (because it contains a fixed
 * height, unless [growWithText] is true)
 *
 * When [showChevron] is true, the button is a navigation row: the icon sits in a surface circle on
 * the left, the label takes the middle, and a chevron on the right marks that it opens another
 * screen. That matches the caregiver [com.github.se.amber.ui.caregiver.DisplayBoxWithIconText]
 * look, with patient sizes.
 *
 * @param modifier modifier applied to the button
 * @param buttonHeight height of the button
 * @param buttonWidth fraction of the available width taken by the button. Ignored when [fillWidth]
 *   is false.
 * @param fillWidth if true, the button fills the available width (scaled by [buttonWidth]) and is
 *   centered. If false, the button only wraps its content.
 * @param growWithText if true, [buttonHeight] is only a minimum: the button grows when the label
 *   wraps on several lines. If false, the height is fixed.
 * @param text label displayed on the button.
 * @param textStyle typography style of the button label
 * @param textCloseToButton boolean that is false if we want to keep the default padding of a button
 *   in Material3, and is true if we want a smaller padding
 * @param icon icon displayed before the label. No icon is displayed when null.
 * @param description content description for the icon. Only used when [icon] is not null. Leave it
 *   null when [text] already names the action, so TalkBack does not read it twice.
 * @param enabled say if the button is clickable or not
 * @param buttonStyle how the button is colored. Defaults to [PatientButtonStyle.MAIN].
 * @param showChevron whether a trailing chevron marks that the button opens another screen. Use it
 *   for navigation rows together with [icon].
 * @param onClick callback invoked when the button is selected.
 * @param testTag test tag of the button. Defaults to [PatientUtilsTestTags.BUTTON_WITH_ICON] when
 *   an icon is displayed, and to [PatientUtilsTestTags.BUTTON] otherwise.
 * @param iconTestTag test tag of the icon. Only used when [icon] is not null.
 */
@NonRestartableComposable
@Composable
fun DisplayPatientButton(
    modifier: Modifier = Modifier,
    buttonHeight: Dp = PATIENT_BUTTON_HEIGHT_MEDIUM,
    buttonWidth: Float = PATIENT_BUTTON_WIDTH,
    fillWidth: Boolean = true,
    growWithText: Boolean = false,
    text: String = "",
    textStyle: TextStyle = MaterialTheme.typography.headlineMedium,
    textCloseToButton: Boolean = false,
    icon: ImageVector? = null,
    description: String? = null,
    enabled: Boolean = true,
    buttonStyle: PatientButtonStyle = PatientButtonStyle.MAIN,
    showChevron: Boolean = false,
    onClick: () -> Unit = {},
    testTag: String? = null,
    iconTestTag: String = PatientUtilsTestTags.BUTTON_ICON,
) {
  val sizeModifier =
      if (fillWidth) {
        Modifier.fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .fillMaxWidth(buttonWidth)
      } else Modifier
  val heightModifier =
      if (growWithText) Modifier.heightIn(min = buttonHeight) else Modifier.height(buttonHeight)

  val resolvedTestTag =
      testTag
          ?: if (icon != null) PatientUtilsTestTags.BUTTON_WITH_ICON
          else PatientUtilsTestTags.BUTTON
  val colorScheme = MaterialTheme.colorScheme
  val outlined = buttonStyle == PatientButtonStyle.OUTLINED
  // A container color always goes with its `on` color.
  val (resolvedContainer, resolvedContent) =
      when (buttonStyle) {
        PatientButtonStyle.MAIN -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        PatientButtonStyle.DESTRUCTIVE -> colorScheme.primary to colorScheme.onPrimary
        PatientButtonStyle.OUTLINED -> colorScheme.surfaceContainerLowest to colorScheme.primary
        PatientButtonStyle.NEUTRAL ->
            colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        PatientButtonStyle.PEACH -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
      }
  // The outline of a disabled button fades with its label, so that it does not look pressable.
  val outlineColor =
      if (!enabled) colorScheme.onSurface.copy(alpha = DISABLED_ALPHA) else colorScheme.primary
  Button(
      onClick = onClick,
      modifier = modifier.then(sizeModifier).then(heightModifier).testTag(resolvedTestTag),
      contentPadding =
          if (textCloseToButton) {
            PaddingValues(
                horizontal = PATIENT_BUTTON_PADDING_BETWEEN,
                vertical = if (growWithText) PATIENT_BUTTON_PADDING_BETWEEN else PADDING_NULL,
            )
          } else if (showChevron) {
            // Navigation rows keep a small inset so the circle and chevron sit clear of the edge.
            PaddingValues(PATIENT_PADDING_SMALL)
          } else {
            ButtonDefaults.ContentPadding
          },
      enabled = enabled,
      shape = MaterialTheme.shapes.extraLarge,
      border = if (outlined) BorderStroke(BORDER_THICKNESS_PATIENT, outlineColor) else null,
      // A filled button casts a small shadow, so that it reads as something to press.
      elevation =
          if (outlined) null
          else ButtonDefaults.buttonElevation(defaultElevation = PATIENT_BUTTON_ELEVATION),
      colors =
          ButtonDefaults.buttonColors(
              containerColor = resolvedContainer,
              contentColor = resolvedContent,
          ),
  ) {
    if (showChevron) {
      // Navigation row: circle icon | label | chevron, same structure as caregiver action rows.
      Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
      ) {
        icon?.let { navigationIcon ->
          Box(
              modifier =
                  Modifier.size(SURFACE_MEDIUM)
                      .clip(CircleShape)
                      .background(colorScheme.surface)
                      .testTag(PatientUtilsTestTags.BUTTON_ICON_BOX),
              contentAlignment = Alignment.Center,
          ) {
            Icon(
                imageVector = navigationIcon,
                contentDescription = description,
                modifier = Modifier.size(SURFACE_MEDIUM * ICON_IN_BOX).testTag(iconTestTag),
                tint = colorScheme.primary,
            )
          }
        }
        Text(
            text = text,
            style = textStyle,
            textAlign = TextAlign.Start,
            color = colorScheme.onSurface,
            modifier = Modifier.weight(WEIGHT_ONE),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.testTag(PatientUtilsTestTags.BUTTON_CHEVRON),
            tint = colorScheme.onSurface,
        )
      }
    } else {
      // The icon and the label are centered together, the icon first: it is what the eye finds
      // first.
      Row(
          modifier = if (fillWidth) Modifier.fillMaxSize() else Modifier,
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement =
              Arrangement.spacedBy(PATIENT_PADDING_SMALL, Alignment.CenterHorizontally),
      ) {
        icon?.let {
          Icon(
              imageVector = it,
              contentDescription = description,
              modifier = Modifier.size(PATIENT_ICON_SIZE).testTag(iconTestTag),
          )
        }
        Text(
            text,
            style = textStyle,
            textAlign = TextAlign.Center,
            modifier = if (fillWidth) Modifier.weight(WEIGHT_ONE, fill = false) else Modifier,
        )
      }
    }
  }
}

/** How a [DisplayPatientIconButton] is colored. */
enum class PatientIconButtonStyle {
  /** Dark rust (`primary` / `onPrimary`), the previous default for existing call sites. */
  PRIMARY,
  /** Warm orange (`tertiary` / `onTertiary`), matching the caregiver MAIN icon button. */
  MAIN,
}

/**
 * Displays a patient button holding an icon, or a loading spinner. It is round unless [shape] says
 * otherwise, such as the rounded square of a map control.
 *
 * [DisplayPatientButton] always includes a text label and a width fraction, so an icon-only control
 * uses its own container color, content color, and height. The content description is set on the
 * button itself so that screen readers announce the button, not its icon.
 *
 * @param modifier modifier applied to the button
 * @param icon icon displayed on the button
 * @param description content description of the button
 * @param enabled say if the button is clickable or not
 * @param showSpinner replaces the icon with a loading spinner when true
 * @param shape shape of the button; round by default, a rounded square for a map control
 * @param onClick callback invoked when the button is selected
 * @param testTag test tag of the button
 * @param spinnerTestTag test tag of the spinner. No tag is set when empty.
 * @param buttonStyle how the button is colored. Defaults to [PatientIconButtonStyle.PRIMARY].
 */
@NonRestartableComposable
@Composable
fun DisplayPatientIconButton(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Add,
    description: String = "",
    enabled: Boolean = true,
    showSpinner: Boolean = false,
    shape: Shape = CircleShape,
    onClick: () -> Unit = {},
    testTag: String = PatientUtilsTestTags.ICON_BUTTON,
    spinnerTestTag: String = "",
    buttonStyle: PatientIconButtonStyle = PatientIconButtonStyle.PRIMARY,
) {
  val colorScheme = MaterialTheme.colorScheme
  val (resolvedContainer, resolvedContent) =
      when (buttonStyle) {
        PatientIconButtonStyle.PRIMARY -> colorScheme.primary to colorScheme.onPrimary
        PatientIconButtonStyle.MAIN -> colorScheme.tertiary to colorScheme.onTertiary
      }
  FilledIconButton(
      onClick = onClick,
      enabled = enabled,
      modifier =
          modifier
              .size(PATIENT_BUTTON_HEIGHT_SMALL)
              .semantics { contentDescription = description }
              .testTag(testTag),
      shape = shape,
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
              Modifier.size(PATIENT_ICON_SIZE)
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
          modifier = Modifier.size(PATIENT_ICON_SIZE),
      )
    }
  }
}

/** How a [DisplayPatientBoxWithIconText] row is colored. */
enum class PatientBoxWithIconTextStyle {
  /** Peach row (`tertiaryContainer`), with text and chevron in `onSurface`. */
  MAIN,
  /**
   * Soft warm row for an attention-drawing action such as delete account (`surfaceContainer` /
   * `warmSurface`, with text and chevron in `onSurface`).
   */
  ATTENTION,
}

/**
 * Displays a tinted, fully clickable patient row with a circular icon and a label. Use it for one
 * entry in a list of actions on a patient screen.
 *
 * Patient defaults: [MaterialTheme.typography.headlineSmall], [SURFACE_BIG], and
 * [PATIENT_PADDING_SMALL]. The icon circle stays white with a primary icon unless the caller
 * overrides [iconContainerColor] / [iconColor].
 *
 * @param modifier The modifier applied to the action container.
 * @param icon The icon shown inside the circle.
 * @param contentDescription The accessibility description of the icon. Leave it empty when [text]
 *   already names the action, so that it is not read twice.
 * @param text The text displayed next to the icon.
 * @param style The typography style of [text].
 * @param rowStyle How the row background and text/chevron colors are paired.
 * @param iconContainerColor The color of the circle behind the icon.
 * @param iconColor The color of the icon; it MUST be the `on` color of [iconContainerColor].
 * @param iconTextSpacing The space between the icon and the text.
 * @param iconBoxSize The size of the circle behind the icon.
 * @param contentPadding The padding inside the row.
 * @param showChevron whether a trailing chevron marks that the row opens another screen.
 * @param onClick The callback invoked when the row is pressed.
 */
@Composable
fun DisplayPatientBoxWithIconText(
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.BlurOn,
    contentDescription: String = "",
    text: String = "",
    style: TextStyle = MaterialTheme.typography.headlineSmall,
    rowStyle: PatientBoxWithIconTextStyle = PatientBoxWithIconTextStyle.MAIN,
    iconContainerColor: Color = MaterialTheme.colorScheme.surface,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    iconTextSpacing: Dp = PATIENT_PADDING_MEDIUM,
    iconBoxSize: Dp = SURFACE_BIG,
    contentPadding: Dp = PATIENT_PADDING_SMALL,
    showChevron: Boolean = true,
    onClick: () -> Unit = {},
) {
  val colorScheme = MaterialTheme.colorScheme
  val (resolvedContainer, resolvedContent) =
      when (rowStyle) {
        PatientBoxWithIconTextStyle.MAIN -> colorScheme.tertiaryContainer to colorScheme.onSurface
        PatientBoxWithIconTextStyle.ATTENTION ->
            colorScheme.surfaceContainer to colorScheme.onSurface
      }
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .background(resolvedContainer)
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
                .testTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_BOX),
        contentAlignment = Alignment.Center,
    ) {
      Icon(
          modifier =
              Modifier.size(iconBoxSize * ICON_IN_BOX)
                  .testTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_ICON),
          imageVector = icon,
          // Without a description the icon is decorative: TalkBack reads the text of the row
          contentDescription = contentDescription.ifEmpty { null },
          tint = iconColor,
      )
    }

    Text(
        modifier =
            Modifier.weight(WEIGHT_ONE).testTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_TEXT),
        text = text,
        color = resolvedContent,
        style = style,
    )
    if (showChevron) {
      Icon(
          modifier = Modifier.testTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_CHEVRON),
          imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
          contentDescription = null,
          tint = resolvedContent,
      )
    }
  }
}

/** Preview of [DisplayPatientBoxWithIconText] using the Amber application theme. */
@Preview(showBackground = true, name = "Patient box with icon text")
@Composable
internal fun DisplayPatientBoxWithIconTextPreview() {
  AmberAppTheme(dynamicColor = false) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(PATIENT_PADDING_SMALL),
        verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
    ) {
      DisplayPatientBoxWithIconText(text = "Sign out")
      DisplayPatientBoxWithIconText(
          text = "Delete account",
          rowStyle = PatientBoxWithIconTextStyle.ATTENTION,
      )
    }
  }
}

/**
 * Displays a patient text field using theme colors for its text, border, and validation messages.
 * Character and line limits produce guidance after the field has received focus; callers own the
 * actual input value.
 *
 * @param modifier Modifier applied to the text field.
 * @param value Current text supplied by the caller.
 * @param onValueChange Called whenever the user edits the text.
 * @param label Optional label displayed above the input while focused or filled.
 * @param placeholder Optional hint displayed while the input is empty.
 * @param emptyErrorMessage Message shown after focus when the input is blank.
 * @param minLines Minimum number of visible input lines.
 * @param maxLines Maximum number of visible input lines when [singleLine] is false.
 * @param maxChar Character threshold for the guidance message; the caller enforces any hard limit.
 * @param singleLine Whether the keyboard should keep the input on one line.
 * @param error Validation message shown instead of [emptyErrorMessage] when present.
 * @param leadingIcon Optional icon before the input text.
 * @param trailingIcon Optional control after the input text.
 * @param keyboardOptions Keyboard type and IME action for the field.
 * @param keyboardActions Callbacks for IME actions such as Search.
 * @param testTag Tag used to find this field in UI tests.
 */
@Composable
fun DisplayPatientTextField(
    modifier: Modifier = Modifier,
    value: String = "",
    onValueChange: (String) -> Unit = {},
    label: String? = null,
    placeholder: String? = null,
    emptyErrorMessage: String? = null,
    minLines: Int = MIN_LINE_DEFAULT,
    maxLines: Int = MAX_LINE_DEFAULT,
    maxChar: Int = MAX_CHAR_DEFAULT,
    singleLine: Boolean = false,
    error: String? = null,
    leadingIcon: ImageVector? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    testTag: String = PatientUtilsTestTags.TEXT_FIELD,
) {
  require(maxChar > 0) { "maxChar must be positive, was $maxChar" }
  require(minLines > 0) { "minLines must be positive, was $minLines" }
  require(singleLine || minLines <= maxLines) {
    "minLines ($minLines) must not exceed maxLines ($maxLines)"
  }

  var hasBeenFocused by rememberSaveable { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxWidth()) {
    // The outline, the label and their focused and error colors are Material's, from the theme.
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        // No style on the label: Material shrinks it itself when it moves up to the outline
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it, style = MaterialTheme.typography.bodyLarge) } },
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = trailingIcon,
        modifier =
            Modifier.fillMaxWidth()
                .onFocusChanged { focus -> if (focus.isFocused) hasBeenFocused = true }
                .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.bodyLarge,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = if (singleLine) MIN_LINE_DEFAULT else maxLines,
        isError = error != null,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
    )

    if (value.length >= maxChar && hasBeenFocused) {
      Text(
          text = pluralStringResource(R.plurals.textFieldMaxCharReached, maxChar, maxChar),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
    if (!singleLine && value.lines().size >= maxLines && hasBeenFocused) {
      Text(
          text = pluralStringResource(R.plurals.textFieldMaxLinesReached, maxLines, maxLines),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
    val shownError = error ?: emptyErrorMessage?.takeIf { value.isBlank() && hasBeenFocused }
    if (shownError != null) {
      Text(
          text = shownError,
          modifier = Modifier.testTag(PatientUtilsTestTags.TEXT_FIELD_ERROR),
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

@Preview(showBackground = true, name = "Patient text field")
@Composable
internal fun DisplayPatientTextFieldPreview() {
  AmberAppTheme(darkTheme = false) {
    DisplayPatientTextField(placeholder = stringResource(R.string.patientMapSearchHint))
  }
}

@Preview(showBackground = true, name = "Patient utils light")
@Composable
internal fun DisplayPatientButtonsPreview() {
  AmberAppTheme(darkTheme = false) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(PATIENT_PADDING_SMALL),
        verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      DisplayPatientButton(
          text = "Button",
          onClick = {},
          modifier = Modifier,
      )
      DisplayPatientButton(
          text = "Add",
          icon = Icons.Default.Add,
          description = "Add patient",
          fillWidth = false,
          onClick = {},
      )
      DisplayPatientIconButton(
          description = "Add patient",
          onClick = {},
      )
    }
  }
}

@Preview(
    showBackground = true,
    name = "Patient utils dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
internal fun DisplayPatientButtonsDarkPreview() {
  AmberAppTheme(darkTheme = true) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(PATIENT_PADDING_SMALL),
        verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      DisplayPatientButton(
          text = "Button",
          onClick = {},
          modifier = Modifier,
      )
      DisplayPatientButton(
          text = "Add",
          icon = Icons.Default.Add,
          description = "Add patient",
          fillWidth = false,
          onClick = {},
      )
      DisplayPatientIconButton(
          description = "Add patient",
          onClick = {},
      )
    }
  }
}

/**
 * Displays a patient dialog: a title, a message, a main button and a secondary button to cancel.
 *
 * Same frame as the caregiver popup (width, corners, background), with the patient title and
 * buttons, so its text stays large. Tapping outside, the close control, or the system back button
 * cancels, like the secondary button.
 *
 * @param title the question asked, shown as the title.
 * @param message more detail under the title; nothing is shown when empty.
 * @param detail a smaller line under the message, such as an address to check; none when empty.
 * @param confirmText label of the main button.
 * @param dismissText label of the secondary peach button.
 * @param onConfirm called when the main button is pressed.
 * @param onDismiss called when the secondary button or close control is pressed, or the dialog is
 *   dismissed.
 * @param testTag test tag of the dialog surface.
 */
@Composable
fun DisplayPatientDialog(
    title: String = "",
    message: String = "",
    detail: String = "",
    confirmText: String = "",
    dismissText: String = "",
    onConfirm: () -> Unit = {},
    onDismiss: () -> Unit = {},
    testTag: String = PatientUtilsTestTags.DIALOG,
) {
  val colorScheme = MaterialTheme.colorScheme
  Dialog(onDismissRequest = onDismiss) {
    Surface(
        modifier = Modifier.fillMaxWidth(DIALOG_WIDTH).testTag(testTag),
        shape = MaterialTheme.shapes.extraLarge,
        color = colorScheme.background,
        contentColor = colorScheme.onBackground,
    ) {
      // Scrolls: the patient buttons have a fixed height, and large text may not fit
      Column(
          modifier = Modifier.verticalScroll(rememberScrollState()).padding(PATIENT_PADDING_MEDIUM),
          verticalArrangement = Arrangement.spacedBy(PATIENT_PADDING_SMALL),
      ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
          DisplayPatientTitle(
              modifier = Modifier.weight(WEIGHT_ONE),
              title = title,
              titleStyle = MaterialTheme.typography.headlineMedium,
          )
          // Icon is decorative: the visible label names the action for TalkBack.
          Column(
              modifier =
                  Modifier.clip(MaterialTheme.shapes.small)
                      .clickable(role = Role.Button, onClick = onDismiss)
                      .testTag(PatientUtilsTestTags.DIALOG_CLOSE),
              horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Icon(
                Icons.Default.Close,
                contentDescription = null,
                modifier = Modifier.size(PATIENT_ICON_SIZE),
                tint = colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.popupDialogClose),
                color = colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
          }
        }
        if (message.isNotEmpty()) {
          Text(
              text = message,
              modifier = Modifier.fillMaxWidth(),
              style = MaterialTheme.typography.bodyLarge,
              textAlign = TextAlign.Center,
          )
        }
        if (detail.isNotEmpty()) {
          Text(
              text = detail,
              modifier = Modifier.fillMaxWidth(),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
          )
        }
        DisplayPatientButton(
            buttonHeight = PATIENT_BUTTON_HEIGHT_SMALL,
            buttonWidth = PATIENT_BUTTON_WIDTH_BIG,
            text = confirmText,
            textStyle = MaterialTheme.typography.titleLarge,
            onClick = onConfirm,
            testTag = PatientUtilsTestTags.DIALOG_CONFIRM,
        )
        DisplayPatientButton(
            buttonHeight = PATIENT_BUTTON_HEIGHT_SMALL,
            buttonWidth = PATIENT_BUTTON_WIDTH_BIG,
            text = dismissText,
            textStyle = MaterialTheme.typography.titleLarge,
            buttonStyle = PatientButtonStyle.PEACH,
            onClick = onDismiss,
            testTag = PatientUtilsTestTags.DIALOG_DISMISS,
        )
      }
    }
  }
}

/** Preview of [DisplayPatientDialog] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun DisplayPatientDialogPreview() {
  AmberAppTheme(darkTheme = false) {
    DisplayPatientDialog(
        title = stringResource(R.string.guidanceStopTitle),
        confirmText = stringResource(R.string.guidanceStop),
        dismissText = stringResource(R.string.guidanceKeepGoing),
    )
  }
}
