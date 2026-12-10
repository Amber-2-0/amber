// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.audios

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.PermissionInfoDialog

/**
 * Displays the popup that explains why the microphone is needed, when [isOpen] is true. It is shown
 * before the Android permission popup, which is only requested once the user has understood.
 *
 * @param isOpen whether the popup is visible.
 * @param onDismiss called when the popup is closed without being understood.
 * @param onAction called when the user taps "I've understood".
 */
@Composable
fun MicrophoneConsentDialog(
    isOpen: Boolean = false,
    onDismiss: () -> Unit = {},
    onAction: () -> Unit = {},
) {
  PermissionInfoDialog(
      isOpen = isOpen,
      title = stringResource(R.string.uploadAudioMicrophoneTitle),
      actionText = stringResource(R.string.uploadAudioMicrophoneUnderstood),
      firstTextRes = R.string.uploadAudioMicrophoneConsentTextFirst,
      secondTextRes = R.string.uploadAudioMicrophoneConsentTextSecond,
      onDismiss = onDismiss,
      onAction = onAction,
      dialogTestTag = UploadAudioScreenTestTags.MICROPHONE_CONSENT_DIALOG,
      titleTestTag = UploadAudioScreenTestTags.MICROPHONE_CONSENT_TITLE,
      firstTextTestTag = UploadAudioScreenTestTags.MICROPHONE_CONSENT_TEXT_FIRST,
      secondTextTestTag = UploadAudioScreenTestTags.MICROPHONE_CONSENT_TEXT_SECOND,
      dismissTestTag = UploadAudioScreenTestTags.MICROPHONE_CONSENT_CLOSE,
      actionTestTag = UploadAudioScreenTestTags.MICROPHONE_CONSENT_ACTION,
  )
}

/**
 * Displays the popup telling the user that the microphone was refused twice, so Android no longer
 * asks and the permission can only be given in the phone's settings, when [isOpen] is true.
 *
 * @param isOpen whether the popup is visible.
 * @param onDismiss called when the popup is closed, by its button or its close button.
 */
@Composable
fun MicrophoneSettingsDialog(
    isOpen: Boolean = false,
    onDismiss: () -> Unit = {},
) {
  PermissionInfoDialog(
      isOpen = isOpen,
      title = stringResource(R.string.uploadAudioMicrophoneTitle),
      actionText = stringResource(R.string.uploadAudioMicrophoneUnderstood),
      firstTextRes = R.string.uploadAudioMicrophoneSettingsTextFirst,
      secondTextRes = R.string.uploadAudioMicrophoneSettingsTextSecond,
      onDismiss = onDismiss,
      onAction = onDismiss,
      dialogTestTag = UploadAudioScreenTestTags.MICROPHONE_SETTINGS_DIALOG,
      titleTestTag = UploadAudioScreenTestTags.MICROPHONE_SETTINGS_TITLE,
      firstTextTestTag = UploadAudioScreenTestTags.MICROPHONE_SETTINGS_TEXT_FIRST,
      secondTextTestTag = UploadAudioScreenTestTags.MICROPHONE_SETTINGS_TEXT_SECOND,
      dismissTestTag = UploadAudioScreenTestTags.MICROPHONE_SETTINGS_CLOSE,
      actionTestTag = UploadAudioScreenTestTags.MICROPHONE_SETTINGS_ACTION,
  )
}

/** Preview of [MicrophoneConsentDialog] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun MicrophoneConsentDialogPreview() {
  AmberAppTheme(dynamicColor = false) { MicrophoneConsentDialog(isOpen = true) }
}

/** Preview of [MicrophoneSettingsDialog] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun MicrophoneSettingsDialogPreview() {
  AmberAppTheme(dynamicColor = false) { MicrophoneSettingsDialog(isOpen = true) }
}
