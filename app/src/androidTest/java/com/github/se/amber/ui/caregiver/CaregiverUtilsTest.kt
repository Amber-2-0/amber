// Written by LaMaier, with the assistance of Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconTextTestTags.BOX
import com.github.se.amber.ui.caregiver.DisplayBoxWithIconTextTestTags.ICON
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.ERROR_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.MAX_CHAR_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.MAX_LINES_MESSAGE
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags.TEXT
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_BUTTON_HEIGHT_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.MAX_LINE_DEFAULT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

// --------------------- TEST DisplayTextField -------------------

class DisplayTextFieldTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun setField(
      value: String = "",
      onValueChange: (String) -> Unit = {},
      placeholder: String? = null,
      emptyErrorMessage: String? = null,
      maxLines: Int = 1,
      maxChar: Int = MAX_LINE_DEFAULT,
  ) {
    composeTestRule.setContent {
      DisplayTextField(
          value = value,
          onValueChange = onValueChange,
          label = "Label",
          placeholder = placeholder,
          emptyErrorMessage = emptyErrorMessage,
          maxLines = maxLines,
          maxChar = maxChar,
      )
    }
  }

  private val ERROR_TEXT = "Wrong format"

  private fun focusField() {
    composeTestRule.onNodeWithTag(TEXT).performClick()
  }

  @Test
  fun textField_isDisplayed() {
    setField()
    composeTestRule.onNodeWithTag(TEXT).assertIsDisplayed()
  }

  @Test
  fun label_isDisplayed() {
    setField()
    composeTestRule.onNodeWithText("Label").assertIsDisplayed()
  }

  @Test
  fun floatingLabel_staysInsideTheField() {
    setField(value = "abc")

    val fieldTop = composeTestRule.onNodeWithTag(TEXT).getUnclippedBoundsInRoot().top
    val labelTop =
        composeTestRule
            .onNodeWithText("Label", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
            .top
    // a label poking out above the field crosses its outline
    assertTrue("label top $labelTop is above the field top $fieldTop", labelTop >= fieldTop)
  }

  @Test
  fun error_isAnnouncedOnTheFieldOnlyWhileThereIsOne() {
    var error by mutableStateOf<String?>(ERROR_TEXT)
    composeTestRule.setContent { DisplayTextField(label = "Label", error = error) }

    composeTestRule
        .onNodeWithTag(TEXT)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, ERROR_TEXT))
    composeTestRule.runOnIdle { error = null }
    composeTestRule
        .onNodeWithTag(TEXT)
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
  }

  @Test
  fun maxCharMessage_isDisplayed_whenValueReachesMaxChar() {
    setField(value = "abc", maxChar = 3)
    focusField()
    composeTestRule.onNodeWithTag(MAX_CHAR_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun maxCharMessage_isNotDisplayed_whenValueIsBelowMaxChar() {
    setField(value = "ab", maxChar = 3)
    composeTestRule.onNodeWithTag(MAX_CHAR_MESSAGE).assertDoesNotExist()
  }

  @Test
  fun maxLinesMessage_isDisplayed_whenLineCountReachesMaxLines() {
    setField(value = "a\nb", maxLines = 2)
    focusField()
    composeTestRule.onNodeWithTag(MAX_LINES_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun maxLinesMessage_isNeverDisplayed_forASingleLineField() {
    composeTestRule.setContent {
      DisplayTextField(value = "a", onValueChange = {}, label = "Label", singleLine = true)
    }
    focusField()
    composeTestRule.onNodeWithTag(MAX_LINES_MESSAGE).assertDoesNotExist()
  }

  @Test
  fun maxLinesMessage_isNotDisplayed_whenLineCountIsBelowMaxLines() {
    setField(value = "a", maxLines = 2)
    composeTestRule.onNodeWithTag(MAX_LINES_MESSAGE).assertDoesNotExist()
  }

  @Test
  fun errorMessage_isDisplayed_whenValueIsBlankAndMessageProvided() {
    setField(value = "", emptyErrorMessage = "Required")
    focusField()
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun errorMessage_isNotDisplayed_whenNoMessageProvided() {
    setField(value = "", emptyErrorMessage = null)
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
  }

  @Test
  fun errorMessage_isNotDisplayed_whenValueIsNotBlank() {
    setField(value = "abc", emptyErrorMessage = "Required")
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
  }

  @Test
  fun errorMessage_isNotDisplayed_beforeFieldIsFocused() {
    setField(value = "", emptyErrorMessage = "Required")
    composeTestRule.onNodeWithTag(ERROR_MESSAGE).assertDoesNotExist()
  }

  @Test
  fun maxCharMessage_isNotDisplayed_beforeFieldIsFocused() {
    setField(value = "abc", maxChar = 3)
    composeTestRule.onNodeWithTag(MAX_CHAR_MESSAGE).assertDoesNotExist()
  }
}

// --------------------- TEST DisplayCaregiverButton -------------------

class DisplayCaregiverButtonTest {

  @get:Rule val composeTestRule = createComposeRule()
  private val buttonTagFromAnotherFunction = "caregiverButtonTagFromAnotherFunction"
  private val iconDescription = "icon description"
  private val icon = Icons.Default.Add

  private fun setButton(
      onClick: () -> Unit = {},
      enabled: Boolean = true,
      withIcon: Boolean = false,
      height: Dp = CAREGIVER_BUTTON_HEIGHT_MEDIUM,
  ) {
    composeTestRule.setContent {
      DisplayCaregiverButton(
          modifier = Modifier.testTag(buttonTagFromAnotherFunction),
          onClick = onClick,
          enabled = enabled,
          icon = if (withIcon) icon else null,
          description = if (withIcon) iconDescription else "",
          height = height,
      )
    }
  }

  // The button wraps its content in a merged semantics node, so children are looked up in the
  // unmerged tree.
  private fun textNode() =
      composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)

  private fun iconNode() =
      composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.ICON, useUnmergedTree = true)

  @Test
  fun button_isDisplayed() {
    setButton()
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).assertIsDisplayed()
  }

  @Test
  fun text_isDisplayed() {
    setButton()
    textNode().assertIsDisplayed()
  }

  @Test
  fun icon_isDisplayed_whenIconProvided() {
    setButton(withIcon = true)
    iconNode().assertIsDisplayed()
  }

  @Test
  fun iconAboveText_placesTheIconAboveTheLabel() {
    composeTestRule.setContent {
      DisplayCaregiverButton(
          icon = icon,
          description = iconDescription,
          iconAboveText = true,
      )
    }

    val iconBounds = iconNode().fetchSemanticsNode().boundsInRoot
    val textBounds = textNode().fetchSemanticsNode().boundsInRoot
    assertTrue(iconBounds.bottom <= textBounds.top)
  }

  @Test
  fun icon_doesNotExist_whenNoIconProvided() {
    setButton(withIcon = false)
    iconNode().assertDoesNotExist()
  }

  @Test
  fun text_isDisplayed_whenIconProvided() {
    setButton(withIcon = true)
    textNode().assertIsDisplayed()
  }

  @Test
  fun button_isEnabled_byDefault() {
    setButton()
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).assertIsEnabled()
  }

  @Test
  fun button_isNotEnabled_whenDisabled() {
    setButton(enabled = false)
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).assertIsNotEnabled()
  }

  @Test
  fun click_callsOnClickOnce() {
    var clickCount = 0
    setButton(onClick = { clickCount++ })
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).performClick()
    assertEquals(1, clickCount)
  }

  @Test
  fun click_doesNotCallOnClick_whenDisabled() {
    var clickCount = 0
    setButton(onClick = { clickCount++ }, enabled = false)
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).performClick()
    assertEquals(0, clickCount)
  }

  @Test
  fun button_becomesEnabled_whenConditionTurnsTrue() {
    var condition by mutableStateOf(false)
    composeTestRule.setContent {
      DisplayCaregiverButton(
          modifier = Modifier.testTag(buttonTagFromAnotherFunction),
          enabled = condition,
      )
    }
    composeTestRule.runOnIdle { condition = true }
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).assertIsEnabled()
  }

  @Test
  fun button_usesGivenHeight() {
    val customHeight = 77.dp
    setButton(height = customHeight)
    composeTestRule.onNodeWithTag(buttonTagFromAnotherFunction).assertHeightIsEqualTo(customHeight)
  }

  @Test
  fun widthPercentageIsTakenIntoAccount() {
    composeTestRule.setContent {
      Box(modifier = Modifier.requiredWidth(BOX_HEIGHT)) {
        DisplayCaregiverButton(
            text = "Test Button",
            widthPercentage = WIDTH,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON)
        .assertWidthIsEqualTo(BOX_HEIGHT * WIDTH)
  }

  private companion object {
    val BOX_HEIGHT = 500.dp
    const val WIDTH = 0.55f
  }

  @Test
  fun allTextIsVisible_multilineText() {
    composeTestRule.setContent {
      Column(
          modifier = Modifier.fillMaxSize().padding(CAREGIVER_PADDING_MEDIUM),
          horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        DisplayCaregiverButton(
            text =
                "This is a very long text that should wrap to multiple lines and remain fully visible",
            height = CAREGIVER_BUTTON_HEIGHT_MEDIUM,
            widthPercentage = 0.8f,
        )
      }
    }

    // Verify the text node exists and contains the full content
    composeTestRule
        .onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)
        .assertExists()
        .assertTextEquals(
            "This is a very long text that should wrap to multiple lines and remain fully visible"
        )
  }

  @Test
  fun iconWithoutDescription_isRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      composeTestRule.setContent { DisplayCaregiverButton(icon = icon, description = "") }
    }
  }

  @Test
  fun descriptionWithoutIcon_isRejected() {
    assertThrows(IllegalArgumentException::class.java) {
      composeTestRule.setContent {
        DisplayCaregiverButton(
            icon = null,
            description = iconDescription,
        )
      }
    }
  }
}

// --------------------- TEST DisplayBoxWithIconAndText -------------------
class DisplayBoxWithIconTextTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val containerTag = "box_container"
  private val iconDescription = "Add icon"
  private val label = "Box label"

  private fun setBox(
      onClick: () -> Unit = {},
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayBoxWithIconText(
            modifier = Modifier.testTag(containerTag),
            icon = Icons.Default.Add,
            contentDescription = iconDescription,
            text = label,
            onClick = onClick,
        )
      }
    }
  }

  // ----- Display -----
  @Test
  fun elements_areDisplayed() {
    setBox()
    composeTestRule.onNodeWithTag(BOX, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ICON, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.TEXT, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.CHEVRON, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun showChevronFalse_hidesChevron() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayBoxWithIconText(
            icon = Icons.Default.Add,
            contentDescription = iconDescription,
            text = label,
            showChevron = false,
        )
      }
    }
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.CHEVRON, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  fun text_showsGivenLabel() {
    setBox()
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.TEXT, useUnmergedTree = true)
        .assertTextEquals(label)
  }

  @Test
  fun icon_usesGivenContentDescription() {
    setBox()
    composeTestRule
        .onNodeWithTag(ICON, useUnmergedTree = true)
        .assertContentDescriptionEquals(iconDescription)
  }

  // ----- Spacing -----

  @Test
  fun iconTextSpacing_movesTheTextAwayFromTheIcon() {
    var spacing by mutableStateOf(CAREGIVER_PADDING_SMALL)
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayBoxWithIconText(
            icon = Icons.Default.Add,
            contentDescription = iconDescription,
            text = label,
            iconTextSpacing = spacing,
        )
      }
    }
    val iconCircle = composeTestRule.onNodeWithTag(BOX, useUnmergedTree = true)
    val text =
        composeTestRule.onNodeWithTag(DisplayBoxWithIconTextTestTags.TEXT, useUnmergedTree = true)
    fun gap() = text.getUnclippedBoundsInRoot().left - iconCircle.getUnclippedBoundsInRoot().right
    val smallGap = gap()

    composeTestRule.runOnIdle { spacing = CAREGIVER_PADDING_BIG }

    assertTrue(gap() > smallGap)
  }

  // ----- Default values (what the preview renders) -----

  private fun setPreviewBox() {
    composeTestRule.setContent { DisplayBoxWithIconTextPreview() }
  }

  @Test
  fun preview_elementAreDisplayed() {
    setPreviewBox()
    composeTestRule.onNodeWithTag(BOX, useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ICON, useUnmergedTree = true).assertIsDisplayed()
  }

  // ----- Click -----

  @Test
  fun container_hasClickAction() {
    setBox()
    composeTestRule.onNodeWithTag(containerTag).assertHasClickAction()
  }

  @Test
  fun onClick_isInvokedOnce_whenContainerIsPressed() {
    var callCount = 0
    setBox(onClick = { callCount++ })
    composeTestRule.onNodeWithTag(containerTag).performClick()
    assertEquals(1, callCount)
  }

  @Test
  fun onClick_isInvoked_whenIconIsPressed() {
    var clicked = false
    setBox(onClick = { clicked = true })
    composeTestRule.onNodeWithTag(ICON, useUnmergedTree = true).performClick()
    assertTrue(clicked)
  }

  @Test
  fun onClick_isInvoked_whenTextIsPressed() {
    var clicked = false
    setBox(onClick = { clicked = true })
    composeTestRule
        .onNodeWithTag(DisplayBoxWithIconTextTestTags.TEXT, useUnmergedTree = true)
        .performClick()
    assertTrue(clicked)
  }

  @Test
  fun onClick_isInvoked_whenEmptyAreaIsPressed() {
    val arbitraryOffsetX = 0.95f
    val arbitraryOffsetY = 0.5f
    var callCount = 0
    setBox(onClick = { callCount++ })

    composeTestRule.onNodeWithTag(containerTag).performTouchInput {
      click(percentOffset(arbitraryOffsetX, arbitraryOffsetY))
    }

    assertEquals(1, callCount)
  }
}
