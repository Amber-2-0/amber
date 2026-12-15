// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Grok Build.

package com.github.se.amber.ui.utils

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DisplayRoleButtonTest {
  @get:Rule val composeTestRule = createComposeRule()

  private fun setButton(
      isPatient: Boolean,
      onClick: () -> Unit = {},
      enabled: Boolean = true,
      testTag: String? = TEST_TAG,
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayRoleButton(
            isPatient = isPatient,
            text = "text",
            onClick = onClick,
            enabled = enabled,
            testTag = testTag,
        )
      }
    }
  }

  @Test
  fun patientVariantIsDisplayedWithGivenText() {
    setButton(isPatient = true)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsDisplayed().assertTextEquals("text")
  }

  @Test
  fun caregiverVariantIsDisplayedWithGivenText() {
    setButton(isPatient = false)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsDisplayed().assertTextEquals("text")
  }

  @Test
  fun customTagIsAppliedForPatient() {
    setButton(isPatient = true, testTag = TEST_TAG)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsDisplayed()
  }

  @Test
  fun customTagIsAppliedForCaregiver() {
    setButton(isPatient = false, testTag = TEST_TAG)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsDisplayed()
  }

  @Test
  fun patientKeepsDefaultTagWhenNoneGiven() {
    setButton(isPatient = true, testTag = null)

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun omittedArgumentsUseThePatientButtonWithEmptyText() {
    composeTestRule.setContent { AmberAppTheme { DisplayRoleButton() } }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON)
        .assertIsDisplayed()
        .assertTextEquals("")
        .assertIsEnabled()
  }

  @Test
  fun caregiverKeepsDefaultTagWhenNoneGiven() {
    setButton(isPatient = false, testTag = null)

    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun patientButtonIsDisabledWhenNotEnabled() {
    setButton(isPatient = true, enabled = false)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsNotEnabled()
  }

  @Test
  fun caregiverButtonIsDisabledWhenNotEnabled() {
    setButton(isPatient = false, enabled = false)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsNotEnabled()
  }

  @Test
  fun patientButtonIsEnabledByDefault() {
    setButton(isPatient = true)

    composeTestRule.onNodeWithTag(TEST_TAG).assertIsEnabled()
  }

  @Test
  fun patientButtonClickInvokesCallback() {
    var clicks = 0
    setButton(isPatient = true, onClick = { clicks++ })

    composeTestRule.onNodeWithTag(TEST_TAG).performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun caregiverButtonClickInvokesCallback() {
    var clicks = 0
    setButton(isPatient = false, onClick = { clicks++ })

    composeTestRule.onNodeWithTag(TEST_TAG).performClick()

    assertEquals(1, clicks)
  }

  private companion object {
    const val TEST_TAG = "role_button_test_tag"
  }
}
