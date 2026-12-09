// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverStepperTestTags.DECREASE
import com.github.se.amber.ui.caregiver.DisplayCaregiverStepperTestTags.INCREASE
import com.github.se.amber.ui.caregiver.DisplayCaregiverStepperTestTags.VALUE
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests [DisplayCaregiverStepper]: the value and the buttons it shows, the clicks it reports, and
 * how its two layouts place them.
 */
@RunWith(AndroidJUnit4::class)
class DisplayCaregiverStepperTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun node(tag: String) = composeTestRule.onNodeWithTag(tag)

  @Test
  fun defaultsShowZeroBetweenTwoEnabledButtons() {
    composeTestRule.setContent { AmberAppTheme { DisplayCaregiverStepper() } }
    node(VALUE).assertTextEquals("0")
    node(DECREASE)
        .assertIsEnabled()
        .assertContentDescriptionEquals(string(R.string.caregiverStepperLess))
    node(INCREASE)
        .assertIsEnabled()
        .assertContentDescriptionEquals(string(R.string.caregiverStepperMore))
  }

  @Test
  fun clicksAreReportedToTheCaller() {
    var decreases = 0
    var increases = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayCaregiverStepper(
            value = "3",
            onDecrease = { decreases++ },
            onIncrease = { increases++ },
        )
      }
    }
    node(DECREASE).performClick()
    node(INCREASE).performClick()
    node(INCREASE).performClick()
    assertEquals(1, decreases)
    assertEquals(2, increases)
    // The stepper only shows what it is given: the caller owns the value.
    node(VALUE).assertTextEquals("3")
  }

  @Test
  fun disabledButtonsDoNotReportClicks() {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayCaregiverStepper(
            onDecrease = { clicks++ },
            onIncrease = { clicks++ },
            canDecrease = false,
            canIncrease = false,
        )
      }
    }
    node(DECREASE).assertIsNotEnabled().performClick()
    node(INCREASE).assertIsNotEnabled().performClick()
    assertEquals(0, clicks)
  }

  @Test
  fun sideBySideShowsMinusValuePlusThenTheLabel() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayCaregiverStepper(value = "2", label = "days") }
    }
    val minus = node(DECREASE).getUnclippedBoundsInRoot()
    val value = node(VALUE).getUnclippedBoundsInRoot()
    val plus = node(INCREASE).getUnclippedBoundsInRoot()
    val label =
        composeTestRule.onNodeWithText("days").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue(minus.right <= value.left)
    assertTrue(value.right <= plus.left)
    assertTrue(plus.right <= label.left)
  }

  @Test
  fun stackedShowsPlusValueMinusThenTheLabel() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayCaregiverStepper(value = "1", label = "days", isVertical = true) }
    }
    val plus = node(INCREASE).getUnclippedBoundsInRoot()
    val value = node(VALUE).getUnclippedBoundsInRoot()
    val minus = node(DECREASE).getUnclippedBoundsInRoot()
    val label =
        composeTestRule.onNodeWithText("days").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue(plus.bottom <= value.top)
    assertTrue(value.bottom <= minus.top)
    assertTrue(minus.bottom <= label.top)
  }

  @Test
  fun givenTagsAndDescriptionsReplaceTheDefaults() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayCaregiverStepper(
            decreaseDescription = "fewer",
            increaseDescription = "more",
            decreaseTestTag = "minus",
            valueTestTag = "value",
            increaseTestTag = "plus",
        )
      }
    }
    node("minus").assertContentDescriptionEquals("fewer")
    node("plus").assertContentDescriptionEquals("more")
    node("value").assertTextEquals("0")
    node(VALUE).assertDoesNotExist()
  }

  @Test
  fun previewShowsBothLayouts() {
    composeTestRule.setContent { DisplayCaregiverStepperPreview() }
    composeTestRule.onNodeWithText("2").assertIsDisplayed()
    composeTestRule.onNodeWithText("days").assertIsDisplayed()
  }

  @Test
  fun aModifierThatChangesIsAppliedAgain() {
    // The modifier reads the state while the stepper builds its layout, so changing the state
    // recomposes only the stepper.
    var version by mutableIntStateOf(1)
    val tagged = Modifier.composed { Modifier.testTag("stepper_$version") }
    composeTestRule.setContent {
      AmberAppTheme { DisplayCaregiverStepper(modifier = tagged, value = "4") }
    }
    node("stepper_1").assertIsDisplayed()

    composeTestRule.runOnIdle { version = 2 }

    node("stepper_1").assertDoesNotExist()
    node("stepper_2").assertIsDisplayed()
    node(VALUE).assertTextEquals("4")
  }
}
