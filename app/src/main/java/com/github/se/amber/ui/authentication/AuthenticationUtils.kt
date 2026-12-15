// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.authentication

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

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
