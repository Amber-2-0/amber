// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import com.github.se.amber.ui.caregiver.DisplayCaregiverButton
import com.github.se.amber.ui.patient.DisplayPatientButton
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PATIENT_BUTTON_WIDTH_BIG

/**
 * Text style of the body of the authentication confirmation screens (sign out, delete account).
 *
 * Patient screens need larger text than caregiver ones.
 *
 * @param isPatient Boolean indicating if the user viewing the screen is a Patient.
 * @return the typography style to apply to the body text of the screen.
 */
@Composable
fun authenticationTextStyle(isPatient: Boolean = true): TextStyle =
    if (isPatient) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge

/**
 * Button of the authentication confirmation screens (sign out, delete account), built with the
 * shared helper matching the user's role.
 *
 * @param isPatient Boolean indicating if the user viewing the screen is a Patient.
 * @param text Label of the button.
 * @param onClick Callback invoked when the button is clicked.
 * @param enabled Whether the button can be clicked.
 * @param matchesNavigation When true for a patient, the button uses the colors of the selected
 *   navigation tab (`secondaryContainer`) instead of the filled `primary` of a delete button.
 * @param testTag Optional test tag. The helper's default tag is kept when null.
 */
@Composable
fun DisplayAuthenticationButton(
    isPatient: Boolean = true,
    text: String = "",
    onClick: () -> Unit = {},
    enabled: Boolean = true,
    matchesNavigation: Boolean = false,
    testTag: String? = null,
) {
  if (isPatient) {
    val colorScheme = MaterialTheme.colorScheme
    DisplayPatientButton(
        text = text,
        textStyle =
            if (matchesNavigation) MaterialTheme.typography.titleLarge
            else MaterialTheme.typography.headlineMedium,
        buttonHeight =
            if (matchesNavigation) PATIENT_BUTTON_HEIGHT_SMALL else PATIENT_BUTTON_HEIGHT_MEDIUM,
        buttonWidth = PATIENT_BUTTON_WIDTH_BIG,
        containerColor =
            if (matchesNavigation) colorScheme.secondaryContainer else colorScheme.primary,
        contentColor =
            if (matchesNavigation) colorScheme.onSecondaryContainer else colorScheme.onPrimary,
        onClick = onClick,
        enabled = enabled,
        testTag = testTag,
    )
  } else if (testTag != null) {
    DisplayCaregiverButton(
        text = text,
        onClick = onClick,
        enabled = enabled,
        buttonTestTag = testTag,
    )
  } else {
    DisplayCaregiverButton(text = text, onClick = onClick, enabled = enabled)
  }
}
