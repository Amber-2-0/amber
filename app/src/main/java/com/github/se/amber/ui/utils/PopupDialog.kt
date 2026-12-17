// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.caregiver.DisplayCaregiverTitle
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.patient.DisplayPatientTitle
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_WIDTH_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.DIALOG_WIDTH
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import com.github.se.amber.ui.theme.POPUP_DIALOG_MAX_HEIGHT_FRACTION
import com.github.se.amber.ui.theme.POPUP_DIALOG_MIN_HEIGHT_FOR_ERRORS
import com.github.se.amber.ui.theme.POPUP_DIALOG_MIN_HEIGHT_FRACTION
import com.github.se.amber.ui.theme.POPUP_HEADER_CLOSE_ICON_GAP_MULTIPLIER
import com.github.se.amber.ui.theme.WEIGHT_ONE
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Shared popup frame with a title, close button, caller content, and one bottom action.
 *
 * The surface uses the theme colors and applies IME padding so form content remains accessible
 * while the keyboard is open. It is at least [POPUP_DIALOG_MIN_HEIGHT_FRACTION] of the screen high,
 * and taller if its content needs more, up to the screen height. The header and the content stay at
 * the top and the action at the bottom; only the content scrolls when it is too tall. Dismissal and
 * action callbacks are owned by the caller.
 *
 * The title, the close icon and the action button use the patient helpers and sizes when
 * [isPatient] is true, and the caregiver ones otherwise.
 *
 * @param modifier modifier applied to the popup surface.
 * @param isPatient Boolean indicating if the user viewing the popup is a Patient.
 * @param title text shown in the popup header.
 * @param onDismiss called by the close button and system dismissal.
 * @param actionText label for the bottom action button. Action button is hidden when it is blank.
 * @param onAction called when the enabled action button is pressed.
 * @param actionEnabled whether the bottom action can be pressed.
 * @param actionWidthPercentage width of the caregiver action button, as a fraction of the popup.
 * @param minHeightFraction the min height fraction if it is needed to use another as the default
 * @param properties platform dialog behavior.
 * @param dialogTestTag test tag for the popup surface.
 * @param titleTestTag test tag for the title. Ignored when [header] is set; put the tag on the
 *   custom header instead.
 * @param dismissTestTag test tag for the close button.
 * @param actionTestTag test tag for the bottom action button.
 * @param header optional header shown at the top left in place of [title]. The close icon is
 *   centered on the height of the header.
 * @param content caller-provided body between the header and action button.
 */
@Composable
fun PopupDialog(
    modifier: Modifier = Modifier,
    isPatient: Boolean = true,
    title: String = "",
    onDismiss: () -> Unit = {},
    actionText: String = "",
    onAction: () -> Unit = {},
    actionEnabled: Boolean = true,
    actionWidthPercentage: Float = CAREGIVER_BUTTON_WIDTH_MEDIUM,
    minHeightFraction: Float = POPUP_DIALOG_MIN_HEIGHT_FRACTION,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    dialogTestTag: String = "",
    titleTestTag: String = "",
    dismissTestTag: String = "",
    actionTestTag: String = "",
    header: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
  Dialog(onDismissRequest = onDismiss, properties = properties) {
    // When the content grows, the dialog does not grow beyond the screen
    val availableHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val minHeight = availableHeight * minHeightFraction
    val maxHeight = availableHeight * POPUP_DIALOG_MAX_HEIGHT_FRACTION
    Surface(
        modifier =
            modifier
                .fillMaxWidth(DIALOG_WIDTH)
                .heightIn(min = minHeight, max = maxHeight)
                .testTag(dialogTestTag),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
      // The header and the content stay together at the top, the action button goes to the bottom:
      // when the popup has spare height (see the minimum height), it is left between them. The
      // header stays outside the scroll area so the title and close button remain reachable.
      Column(
          modifier = Modifier.imePadding().padding(CAREGIVER_PADDING_MEDIUM),
          verticalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(WEIGHT_ONE, fill = false)) {
          // Title (or custom header) and close icon share one row so they stay vertically aligned.
          val iconSize = if (isPatient) PATIENT_ICON_SIZE else CAREGIVER_ICON_SIZE
          val closeGap = iconSize * POPUP_HEADER_CLOSE_ICON_GAP_MULTIPLIER
          Box(modifier = Modifier.fillMaxWidth()) {
            if (header != null) {
              // A custom header starts at the left, clear of the close IconButton. It is centered
              // with the X, so a header shorter than the X stays aligned too.
              Box(
                  modifier =
                      Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(end = closeGap)
              ) {
                header()
              }
            } else if (isPatient) {
              // Symmetric end/start inset keeps the centered title clear of the close button.
              DisplayPatientTitle(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = closeGap),
                  title = title,
                  testTag = titleTestTag,
              )
            } else {
              DisplayCaregiverTitle(
                  modifier =
                      Modifier.fillMaxWidth().padding(horizontal = closeGap).testTag(titleTestTag),
                  title = title,
              )
            }
            // A plain title sits on the line of the X. A custom header can hold several lines,
            // like the label and the date of the calendar popup, so the X is centered on all of it.
            PopupCloseButton(
                onClick = onDismiss,
                iconSize = iconSize,
                modifier =
                    Modifier.align(if (header != null) Alignment.CenterEnd else Alignment.TopEnd),
                testTag = dismissTestTag,
                titleStyle =
                    when {
                      header != null -> null
                      isPatient -> MaterialTheme.typography.headlineLarge
                      else -> MaterialTheme.typography.headlineSmall
                    },
                // Must equal the top padding of DisplayPatientTitle and DisplayCaregiverTitle, or
                // the X drifts off the first line of the title.
                titleTopPadding = if (isPatient) PATIENT_PADDING_SMALL else CAREGIVER_PADDING_SMALL,
            )
          }

          // Only the content scrolls when it is taller than the popup.
          Column(
              modifier =
                  Modifier.weight(WEIGHT_ONE, fill = false)
                      .verticalScroll(rememberScrollState())
                      .padding(top = CAREGIVER_PADDING_MEDIUM),
          ) {
            content()
          }
        }

        // The bottom action stays visible below the scrollable content.
        if (actionText.isNotBlank()) {
          val actionModifier =
              Modifier.align(Alignment.CenterHorizontally).padding(top = CAREGIVER_PADDING_MEDIUM)
          if (isPatient) {
            DisplayPatientButton(
                modifier = actionModifier,
                onClick = onAction,
                enabled = actionEnabled,
                text = actionText,
                testTag = actionTestTag,
            )
          } else {
            DisplayCaregiverButton(
                modifier = actionModifier,
                onClick = onAction,
                enabled = actionEnabled,
                text = actionText,
                widthPercentage = actionWidthPercentage,
                buttonTestTag = actionTestTag,
            )
          }
        }
      }
    }
  }
}

/**
 * Close X of a popup: an [IconButton] that TalkBack reads as "Close", with no visible label.
 *
 * When [titleStyle] is given, the middle of the X is put on the middle of the first line of a title
 * drawn in that style, with [titleTopPadding] above it. So a title of one line sits on the same
 * line as the X. A longer title wraps below, and the X stays next to its first line. The X is
 * placed from the size of the button, so it stays aligned when a small system font makes the line
 * shorter than the button. The button can still be pressed on 48 dp.
 *
 * The line height of [titleStyle] can be in sp, or in em of a font size in sp. When it is not set,
 * the height of the line is not known, and the X stays at the top. The space of the line height
 * must not be trimmed above the first line, as in the typography of the app.
 *
 * @param onClick called when the X is pressed.
 * @param iconSize size of the X icon.
 * @param modifier modifier applied to the area that holds the X.
 * @param testTag test tag for the close button.
 * @param titleStyle style of the title beside the X, or null to leave the X at the top.
 * @param titleTopPadding space the title leaves above its first line. It must equal the top padding
 *   of the title composable, or the X drifts off the first line.
 */
@Composable
fun PopupCloseButton(
    onClick: () -> Unit,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    testTag: String = "",
    titleStyle: TextStyle? = null,
    titleTopPadding: Dp = 0.dp,
) {
  val lineHeight = titleStyle?.firstLineHeight()
  Layout(
      modifier = modifier,
      content = {
        IconButton(onClick = onClick, modifier = Modifier.testTag(testTag)) {
          Icon(
              Icons.Default.Close,
              contentDescription = stringResource(R.string.popupDialogClose),
              modifier = Modifier.size(iconSize),
              tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      },
  ) { measurables, constraints ->
    val button = measurables.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
    // The middle of the X goes on the middle of the first line of the title. Without a known line
    // height, the X stays at the top.
    val buttonTop =
        if (lineHeight == null) 0
        else (titleTopPadding.toPx() + lineHeight.toPx() / 2 - button.height / 2f).roundToInt()
    // A line shorter than the button moves the X up, into the padding of the popup.
    layout(button.width, max(button.height, buttonTop + button.height)) {
      button.place(0, buttonTop)
    }
  }
}

/** Height of one line of text in this style, or null when it is not known. */
private fun TextStyle.firstLineHeight(): TextUnit? =
    when {
      lineHeight.isSp -> lineHeight
      lineHeight.isEm && fontSize.isSp -> fontSize * lineHeight.value
      else -> null
    }

object PopupDialogForErrorsTestTags {
  const val DIALOG = "popup_error_dialog"
  const val TITLE = "popup_error_title"
  const val MESSAGE = "popup_error_message"
  const val DISMISS = "popup_error_dismiss"
}

/**
 * Standard error popup: displays [errorMsgRes] centered in a [PopupDialog].
 *
 * @param errorMsgRes resource of the error message to display.
 * @param onDismiss called when the popup is dismissed.
 * @param isPatient true if the user is a patient (patient styles), caregiver otherwise. Defaults to
 *   the patient style, which is also used when the role is not known yet (before sign-in).
 */
@Composable
fun PopupDialogForErrors(
    @StringRes errorMsgRes: Int = R.string.popupDialogErrorTitle,
    onDismiss: () -> Unit = {},
    isPatient: Boolean = true,
) {
  PopupDialog(
      isPatient = isPatient,
      title = stringResource(R.string.popupDialogErrorTitle),
      onDismiss = onDismiss,
      minHeightFraction = POPUP_DIALOG_MIN_HEIGHT_FOR_ERRORS,
      dialogTestTag = PopupDialogForErrorsTestTags.DIALOG,
      titleTestTag = PopupDialogForErrorsTestTags.TITLE,
      dismissTestTag = PopupDialogForErrorsTestTags.DISMISS,
  ) {
    Text(
        text = stringResource(errorMsgRes),
        style =
            if (isPatient) MaterialTheme.typography.titleLarge
            else MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag(PopupDialogForErrorsTestTags.MESSAGE),
    )
  }
}
