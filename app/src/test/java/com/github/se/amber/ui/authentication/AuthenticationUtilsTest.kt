// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.authentication

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextStyle
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AuthenticationUtilsTest {
  @get:Rule val composeTestRule = createComposeRule()

  private var style: TextStyle? = null
  private var expected: TextStyle? = null

  @Test
  fun patientGetsLargeHeadlineStyle() {
    composeTestRule.setContent {
      AmberAppTheme {
        style = authenticationTextStyle(isPatient = true)
        expected = MaterialTheme.typography.headlineSmall
      }
    }

    assertEquals(expected, style)
  }

  @Test
  fun caregiverGetsBodyStyle() {
    composeTestRule.setContent {
      AmberAppTheme {
        style = authenticationTextStyle(isPatient = false)
        expected = MaterialTheme.typography.bodyLarge
      }
    }

    assertEquals(expected, style)
  }

  @Test
  fun defaultIsPatientStyle() {
    composeTestRule.setContent {
      AmberAppTheme {
        style = authenticationTextStyle()
        expected = MaterialTheme.typography.headlineSmall
      }
    }

    assertEquals(expected, style)
  }
}
