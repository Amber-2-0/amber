// TEMP PR PREVIEW — DELETE BEFORE MERGE (#333)
// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.github.se.amber.ui.theme.AmberAppTheme

/**
 * Temporary @Preview helpers for PR #333 visual evidence.
 *
 * Not wired into navigation. Delete this file before merge.
 *
 * Photo-filled and take/choose menu states need an emulator/device: [personPhotoPreviewPath]
 * requires a real local file, and the menu lives inside [ProfilePhotoField] /
 * [com.github.se.amber.ui.onboarding.createProfile.ProfilePhotoPicker].
 */
@Preview(showBackground = true, name = "Add Person — empty photo + blank names")
@Composable
internal fun AddPersonDialogEmptyPreview() {
  AmberAppTheme(dynamicColor = false) {
    AddPersonDialog(
        isOpen = true,
        canAddPerson = false,
        firstName = "",
        lastName = "",
        nickname = "",
        personPhotoPreviewPath = null,
        onDismiss = {},
        onSave = {},
    )
  }
}

@Preview(showBackground = true, name = "Add Person — empty photo + Anne initial")
@Composable
internal fun AddPersonDialogInitialPreview() {
  AmberAppTheme(dynamicColor = false) {
    AddPersonDialog(
        isOpen = true,
        canAddPerson = true,
        firstName = "Anne",
        lastName = "",
        nickname = "",
        personPhotoPreviewPath = null,
        onDismiss = {},
        onSave = {},
    )
  }
}

/**
 * Documented-only: a fake [personPhotoPreviewPath] will not render a real image in Preview
 * unless that path exists on the preview host. Capture `03-add-person-with-photo.png` and
 * `02-add-person-menu.png` on emulator/device instead (see `.pr-media/README.md`).
 */
@Preview(showBackground = true, name = "Add Person — photo path note (use emulator)")
@Composable
internal fun AddPersonDialogPhotoPathNotePreview() {
  AmberAppTheme(dynamicColor = false) {
    AddPersonDialog(
        isOpen = true,
        canAddPerson = true,
        firstName = "Anne",
        lastName = "",
        nickname = "",
        // Non-existent path: circle falls back to initial. Overwrite with a real device capture.
        personPhotoPreviewPath = "/tmp/pr333-does-not-exist.jpg",
        onDismiss = {},
        onSave = {},
    )
  }
}
