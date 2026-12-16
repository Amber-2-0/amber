// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.patient.DisplayPatientButton

/**
 * Role-aware button that chooses [DisplayPatientButton] or [DisplayCaregiverButton] from
 * [isPatient].
 *
 * @param modifier modifier applied to the button.
 * @param isPatient whether the viewer is a patient.
 * @param text label of the button.
 * @param onClick callback invoked when the button is clicked.
 * @param enabled whether the button can be clicked.
 * @param testTag optional test tag. The helper's default tag is kept when null.
 */
@Composable
fun DisplayRoleButton(
    modifier: Modifier = Modifier,
    isPatient: Boolean = true,
    text: String = "",
    onClick: () -> Unit = {},
    enabled: Boolean = true,
    testTag: String? = null,
) {
  if (isPatient) {
    DisplayPatientButton(
        modifier = modifier,
        text = text,
        onClick = onClick,
        enabled = enabled,
        testTag = testTag,
    )
  } else if (testTag != null) {
    DisplayCaregiverButton(
        modifier = modifier,
        text = text,
        onClick = onClick,
        enabled = enabled,
        buttonTestTag = testTag,
    )
  } else {
    DisplayCaregiverButton(
        modifier = modifier,
        text = text,
        onClick = onClick,
        enabled = enabled,
    )
  }
}
