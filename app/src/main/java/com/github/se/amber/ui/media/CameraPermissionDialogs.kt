// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.PermissionInfoDialog

/** Stable tags for the camera permission popups shared by Upload Pictures and Create Profile. */
object CameraPermissionTestTags {
  const val CONSENT_DIALOG = "camera_permission_consent_dialog"
  const val CONSENT_TITLE = "camera_permission_consent_title"
  const val CONSENT_TEXT_FIRST = "camera_permission_consent_text_first"
  const val CONSENT_TEXT_SECOND = "camera_permission_consent_text_second"
  const val CONSENT_CLOSE = "camera_permission_consent_close"
  const val CONSENT_ACTION = "camera_permission_consent_action"
  const val SETTINGS_DIALOG = "camera_permission_settings_dialog"
  const val SETTINGS_TITLE = "camera_permission_settings_title"
  const val SETTINGS_TEXT_FIRST = "camera_permission_settings_text_first"
  const val SETTINGS_TEXT_SECOND = "camera_permission_settings_text_second"
  const val SETTINGS_CLOSE = "camera_permission_settings_close"
  const val SETTINGS_ACTION = "camera_permission_settings_action"
}

/**
 * Explains why the camera is needed, shown before Android's permission popup when [isOpen] is true.
 *
 * @param isOpen whether the popup is visible.
 * @param onDismiss called when the popup is closed without being understood.
 * @param onAction called when the user taps "I've understood".
 */
@Composable
fun CameraConsentDialog(
    isOpen: Boolean = false,
    onDismiss: () -> Unit = {},
    onAction: () -> Unit = {},
) {
  PermissionInfoDialog(
      isOpen = isOpen,
      title = stringResource(R.string.cameraPermissionTitle),
      actionText = stringResource(R.string.cameraPermissionUnderstood),
      firstTextRes = R.string.cameraPermissionConsentTextFirst,
      secondTextRes = R.string.cameraPermissionConsentTextSecond,
      onDismiss = onDismiss,
      onAction = onAction,
      dialogTestTag = CameraPermissionTestTags.CONSENT_DIALOG,
      titleTestTag = CameraPermissionTestTags.CONSENT_TITLE,
      firstTextTestTag = CameraPermissionTestTags.CONSENT_TEXT_FIRST,
      secondTextTestTag = CameraPermissionTestTags.CONSENT_TEXT_SECOND,
      dismissTestTag = CameraPermissionTestTags.CONSENT_CLOSE,
      actionTestTag = CameraPermissionTestTags.CONSENT_ACTION,
  )
}

/**
 * Tells the user that the camera was refused twice, so Android no longer asks and the permission
 * can only be given in the phone's settings, when [isOpen] is true.
 *
 * @param isOpen whether the popup is visible.
 * @param onDismiss called when the popup is closed with its close button.
 * @param onOpenSettings called when the user taps the button that opens the app's settings page.
 */
@Composable
fun CameraSettingsDialog(
    isOpen: Boolean = false,
    onDismiss: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
  PermissionInfoDialog(
      isOpen = isOpen,
      title = stringResource(R.string.cameraPermissionTitle),
      actionText = stringResource(R.string.cameraPermissionOpenSettings),
      firstTextRes = R.string.cameraPermissionSettingsTextFirst,
      secondTextRes = R.string.cameraPermissionSettingsTextSecond,
      onDismiss = onDismiss,
      onAction = onOpenSettings,
      dialogTestTag = CameraPermissionTestTags.SETTINGS_DIALOG,
      titleTestTag = CameraPermissionTestTags.SETTINGS_TITLE,
      firstTextTestTag = CameraPermissionTestTags.SETTINGS_TEXT_FIRST,
      secondTextTestTag = CameraPermissionTestTags.SETTINGS_TEXT_SECOND,
      dismissTestTag = CameraPermissionTestTags.SETTINGS_CLOSE,
      actionTestTag = CameraPermissionTestTags.SETTINGS_ACTION,
  )
}

/** Preview of [CameraConsentDialog] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun CameraConsentDialogPreview() {
  AmberAppTheme(dynamicColor = false) { CameraConsentDialog(isOpen = true) }
}

/** Preview of [CameraSettingsDialog] using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun CameraSettingsDialogPreview() {
  AmberAppTheme(dynamicColor = false) { CameraSettingsDialog(isOpen = true) }
}
