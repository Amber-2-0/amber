// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_BUTTON_HEIGHT_SMALL
import com.github.se.amber.ui.theme.PATIENT_BUTTON_PADDING_BETWEEN
import com.github.se.amber.ui.utils.assertCloseIsCenteredOnFirstTitleLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PatientUtilsTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  private lateinit var iconButtonColors: ColorScheme

  // ---------- DisplayPatientTitle ----------

  @Test
  fun title_isDisplayed() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientTitle(title = "My Stories", testTag = "custom_title") }
    }

    composeTestRule.onNodeWithTag("custom_title").assertIsDisplayed().assertTextEquals("My Stories")
    composeTestRule.onNodeWithText("My Stories").assertIsDisplayed()
  }

  @Test
  fun title_wrapsItsContent() {
    composeTestRule.setContent {
      AmberAppTheme { Box(Modifier.width(300.dp)) { DisplayPatientTitle(title = "Width") } }
    }

    // CenterAlignedTopAppBar needs wrap-content titles; callers pass fillMaxWidth when needed.
    assertTrue(
        composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).getUnclippedBoundsInRoot().width <
            300.dp
    )
  }

  @Test
  fun title_updatesWhenTextChanges() {
    val title = mutableStateOf("First")

    composeTestRule.setContent { AmberAppTheme { DisplayPatientTitle(title = title.value) } }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertTextEquals("First")

    title.value = "Second"
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertTextEquals("Second")
  }

  @Test
  fun title_withAllDefaults_exists() {
    // Empty wrap-content titles can have zero size, so they may not assert as "displayed".
    composeTestRule.setContent { AmberAppTheme { DisplayPatientTitle() } }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertExists()
  }

  @Test
  fun title_appliesCustomModifier() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientTitle(title = "Width", modifier = Modifier.width(100.dp)) }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).assertWidthIsEqualTo(100.dp)
  }

  @Test
  fun title_usesCustomStyle() {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTitle(title = "Style", titleStyle = TextStyle(fontSize = 40.sp))
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TITLE).performSemanticsAction(
        SemanticsActions.GetTextLayoutResult
    ) {
      it(results)
    }

    assertEquals(40.sp, results.first().layoutInput.style.fontSize)
  }

  // ---------- DisplayPatientButton (with and without icon) ----------

  @Test
  fun buttons_areDisplayedWithGivenText_andUseTheirDefaultTestTag() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Go")
          DisplayPatientButton(text = "Add", icon = Icons.Default.Add)
        }
      }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON)
        .assertIsDisplayed()
        .assertTextEquals("Go")
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON)
        .assertIsDisplayed()
        .assertTextEquals("Add")
    composeTestRule.onAllNodesWithTag(PatientUtilsTestTags.BUTTON).assertCountEquals(1)
    composeTestRule.onAllNodesWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertCountEquals(1)
  }

  @Test
  fun buttons_useCustomTestTags_andAreClickedIndependently() {
    var plainClicks = 0
    var iconClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Go", testTag = "plain", onClick = { plainClicks++ })
          DisplayPatientButton(
              text = "Add",
              icon = Icons.Default.Add,
              testTag = "with_icon",
              iconTestTag = "custom_icon",
              onClick = { iconClicks++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("plain").assertIsDisplayed()
    composeTestRule.onNodeWithTag("with_icon").assertIsDisplayed()
    composeTestRule.onNodeWithTag("custom_icon", useUnmergedTree = true).assertIsDisplayed()
    // The custom tags replace the default ones.
    composeTestRule.onAllNodesWithTag(PatientUtilsTestTags.BUTTON).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertCountEquals(0)

    composeTestRule.onNodeWithTag("with_icon").performClick()
    assertEquals(0, plainClicks)
    assertEquals(1, iconClicks)

    composeTestRule.onNodeWithTag("plain").performClick()
    assertEquals(1, plainClicks)
    assertEquals(1, iconClicks)
  }

  @Test
  fun button_showsIconWithDescription_onlyWhenAnIconIsGiven() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Go", iconTestTag = "plain_icon")
          DisplayPatientButton(
              text = "Add",
              icon = Icons.Default.Add,
              description = "add icon",
          )
        }
      }
    }

    composeTestRule.onAllNodesWithTag("plain_icon", useUnmergedTree = true).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_ICON, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertContentDescriptionEquals("add icon")
  }

  @Test
  fun button_iconWithoutDescription_isDecorative() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientButton(text = "Add", icon = Icons.Default.Add) }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_ICON, useUnmergedTree = true)
        .assertIsDisplayed()
        .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
  }

  @Test
  fun button_showChevron_drawsNavigationRow_andHidesItWhenOff() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(
              text = "Go",
              icon = Icons.Default.Add,
              showChevron = true,
              testTag = "nav",
          )
          DisplayPatientButton(
              text = "Stay",
              icon = Icons.Default.Add,
              showChevron = false,
              testTag = "plain_icon",
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("nav").assertIsDisplayed().assertTextEquals("Go")
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_ICON_BOX, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_CHEVRON, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag("plain_icon").assertIsDisplayed().assertTextEquals("Stay")
    // Only the navigation row draws a chevron and an icon circle.
    composeTestRule
        .onAllNodesWithTag(PatientUtilsTestTags.BUTTON_CHEVRON, useUnmergedTree = true)
        .assertCountEquals(1)
    composeTestRule
        .onAllNodesWithTag(PatientUtilsTestTags.BUTTON_ICON_BOX, useUnmergedTree = true)
        .assertCountEquals(1)
  }

  @Test
  fun buttons_withAllDefaults_clickDoesNothing() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton()
          DisplayPatientButton(icon = Icons.Default.Add)
        }
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performClick().assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON)
        .performClick()
        .assertIsDisplayed()
  }

  // The custom modifier defines the space available to the button:
  // the button then takes PATIENT_BUTTON_WIDTH (0.7f) of it, i.e. 140.dp out of 200.dp.
  @Test
  fun buttons_applyCustomModifier() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Go", testTag = "plain", modifier = Modifier.width(200.dp))
          DisplayPatientButton(
              text = "Add",
              icon = Icons.Default.Add,
              testTag = "with_icon",
              modifier = Modifier.width(200.dp),
          )
        }
      }
    }

    composeTestRule.onNodeWithTag("plain").assertWidthIsEqualTo(140.dp)
    composeTestRule.onNodeWithTag("with_icon").assertWidthIsEqualTo(140.dp)
  }

  @Test
  fun buttons_updateWhenTextChanges() {
    val text = mutableStateOf("First")
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = text.value)
          DisplayPatientButton(text = text.value, icon = Icons.Default.Add)
        }
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertTextEquals("First")
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertTextEquals("First")

    text.value = "Second"
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertTextEquals("Second")
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertTextEquals("Second")
  }

  // ---------- Button width and centering (fillWidth = true) ----------

  @Test
  fun buttons_takeGivenFractionOfParentWidth_andAreCentered() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(text = "Go", buttonWidth = 0.5f, testTag = "half")
          }
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(
                text = "Add",
                icon = Icons.Default.Add,
                buttonWidth = 0.5f,
                testTag = "half_icon",
            )
          }
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(text = "Go", buttonWidth = 1f, testTag = "full")
          }
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(
                text = "Add",
                icon = Icons.Default.Add,
                buttonWidth = 1f,
                testTag = "full_icon",
            )
          }
        }
      }
    }

    composeTestRule
        .onNodeWithTag("half")
        .assertWidthIsEqualTo(150.dp)
        .assertLeftPositionInRootIsEqualTo(75.dp)
    composeTestRule
        .onNodeWithTag("half_icon")
        .assertWidthIsEqualTo(150.dp)
        .assertLeftPositionInRootIsEqualTo(75.dp)
    composeTestRule
        .onNodeWithTag("full")
        .assertWidthIsEqualTo(300.dp)
        .assertLeftPositionInRootIsEqualTo(0.dp)
    composeTestRule
        .onNodeWithTag("full_icon")
        .assertWidthIsEqualTo(300.dp)
        .assertLeftPositionInRootIsEqualTo(0.dp)
  }

  // ---------- Button wrapping its content (fillWidth = false) ----------

  @Test
  fun buttons_withoutFillWidth_wrapTheirContent_ignoreButtonWidth_andRespectExplicitWidth() {
    var clickCount = 0
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(
                text = "Go",
                buttonWidth = 0.3f,
                fillWidth = false,
                testTag = "plain",
            )
          }
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(
                text = "Add",
                icon = Icons.Default.Add,
                description = "add icon",
                fillWidth = false,
                testTag = "with_icon",
            )
          }
          Box(Modifier.width(300.dp)) {
            DisplayPatientButton(
                text = "Go",
                buttonWidth = 1f,
                fillWidth = false,
                testTag = "ignored_width",
            )
          }
          DisplayPatientButton(
              text = "Go",
              fillWidth = false,
              modifier = Modifier.width(200.dp),
              testTag = "explicit",
              onClick = { clickCount++ },
          )
        }
      }
    }

    val plain = composeTestRule.onNodeWithTag("plain")
    assertTrue(plain.getUnclippedBoundsInRoot().width < 300.dp)
    plain.assertLeftPositionInRootIsEqualTo(0.dp)

    val withIcon = composeTestRule.onNodeWithTag("with_icon")
    assertTrue(withIcon.getUnclippedBoundsInRoot().width < 300.dp)
    withIcon.assertLeftPositionInRootIsEqualTo(0.dp).assertTextEquals("Add")
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_ICON, useUnmergedTree = true)
        .assertContentDescriptionEquals("add icon")

    // buttonWidth (0.3f vs 1f) must have no effect when fillWidth = false.
    val plainWidth = plain.getUnclippedBoundsInRoot().width
    val ignoredWidth =
        composeTestRule.onNodeWithTag("ignored_width").getUnclippedBoundsInRoot().width
    assertEquals(plainWidth, ignoredWidth)

    composeTestRule.onNodeWithTag("explicit").assertWidthIsEqualTo(200.dp).performClick()
    assertEquals(1, clickCount)
  }

  // ---------- Custom height (fixed by default, minimum with growWithText) ----------

  @Composable
  private fun WrappingButton(tag: String, text: String, growWithText: Boolean) {
    DisplayPatientButton(
        text = text,
        fillWidth = false,
        growWithText = growWithText,
        buttonHeight = 80.dp,
        modifier = Modifier.width(100.dp),
        testTag = tag,
    )
  }

  @Test
  fun buttons_customHeight_isFixedByDefault_andAMinimumWithGrowWithText() {
    val longText = "Alexandro Esmeralda Donna"
    composeTestRule.setContent {
      AmberAppTheme {
        // Scrollable so that the screen height does not squeeze the last buttons
        Column(Modifier.verticalScroll(rememberScrollState())) {
          DisplayPatientButton(text = "Go", buttonHeight = 80.dp)
          DisplayPatientButton(text = "Add", icon = Icons.Default.Add, buttonHeight = 80.dp)
          WrappingButton("fixed_long", longText, growWithText = false)
          WrappingButton("grow_short", "Go", growWithText = true)
          WrappingButton("grow_long", longText, growWithText = true)
        }
      }
    }

    // Fixed (default): the button keeps buttonHeight, with or without an icon.
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON)
        .assertIsDisplayed()
        .assertTextEquals("Go")
        .assertHeightIsEqualTo(80.dp)
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON)
        .assertIsDisplayed()
        .assertTextEquals("Add")
        .assertHeightIsEqualTo(80.dp)
    // Fixed (default): the height doesn't change, even when the label wraps.
    composeTestRule.onNodeWithTag("fixed_long").assertHeightIsEqualTo(80.dp)
    // growWithText: a short label keeps buttonHeight, a wrapped label makes the button taller.
    composeTestRule.onNodeWithTag("grow_short").assertHeightIsEqualTo(80.dp)
    assertTrue(composeTestRule.onNodeWithTag("grow_long").getUnclippedBoundsInRoot().height > 80.dp)
  }

  // ---------- Padding between the text and the border (textCloseToButton) ----------

  @Test
  fun buttons_withTextCloseToButton_areNarrowerThanWithTheDefaultPadding() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Hello", fillWidth = false, testTag = "default_padding")
          DisplayPatientButton(
              text = "Hello",
              fillWidth = false,
              textCloseToButton = true,
              testTag = "small_padding",
          )
          DisplayPatientButton(
              text = "Hello",
              icon = Icons.Default.Add,
              fillWidth = false,
              testTag = "default_padding_icon",
          )
          DisplayPatientButton(
              text = "Hello",
              icon = Icons.Default.Add,
              fillWidth = false,
              textCloseToButton = true,
              testTag = "small_padding_icon",
          )
        }
      }
    }

    fun width(tag: String) = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot().width

    // The padding is applied on both sides of the content, so the difference is counted twice
    val defaultPadding = ButtonDefaults.ContentPadding.calculateLeftPadding(LayoutDirection.Ltr)
    val expectedDifference = (defaultPadding - PATIENT_BUTTON_PADDING_BETWEEN) * 2

    assertEquals(
        expectedDifference.value,
        (width("default_padding") - width("small_padding")).value,
        0.5f,
    )
    assertEquals(
        expectedDifference.value,
        (width("default_padding_icon") - width("small_padding_icon")).value,
        0.5f,
    )
  }

  @Test
  fun button_textCloseToButtonIsFalseByDefault() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Hello", fillWidth = false, testTag = "implicit")
          DisplayPatientButton(
              text = "Hello",
              fillWidth = false,
              textCloseToButton = false,
              testTag = "explicit",
          )
        }
      }
    }

    assertEquals(
        composeTestRule.onNodeWithTag("implicit").getUnclippedBoundsInRoot().width,
        composeTestRule.onNodeWithTag("explicit").getUnclippedBoundsInRoot().width,
    )
  }

  @Test
  fun button_withTextCloseToButton_stillShowsItsTextAndIsClickable() {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientButton(
            text = "Hello",
            textCloseToButton = true,
            testTag = "small_padding",
            onClick = { clicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag("small_padding")
        .assertIsDisplayed()
        .assertTextEquals("Hello")
        .performClick()
    assertEquals(1, clicks)
  }

  // ---------- Enabled ----------

  @Test
  fun buttons_areEnabledByDefault() {
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(text = "Go")
          DisplayPatientButton(text = "Add", icon = Icons.Default.Add)
        }
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsEnabled()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertIsEnabled()
  }

  @Test
  fun buttons_enabledStateFollowsParameter() {
    val enabled = mutableStateOf(false)
    var plainClicks = 0
    var iconClicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        Column {
          DisplayPatientButton(
              text = "Go",
              enabled = enabled.value,
              onClick = { plainClicks++ },
          )
          DisplayPatientButton(
              text = "Add",
              icon = Icons.Default.Add,
              enabled = enabled.value,
              onClick = { iconClicks++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsNotEnabled().performClick()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON)
        .assertIsNotEnabled()
        .performClick()
    assertEquals(0, plainClicks)
    assertEquals(0, iconClicks)

    enabled.value = true

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsEnabled().performClick()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON)
        .assertIsEnabled()
        .performClick()
    assertEquals(1, plainClicks)
    assertEquals(1, iconClicks)
  }

  // ---------- Outlined button ----------

  private fun assertOutlinedButtonWorks(dark: Boolean) {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme(darkTheme = dark) {
        DisplayPatientButton(
            text = "Go",
            buttonStyle = PatientButtonStyle.OUTLINED,
            onClick = { clicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON)
        .assertIsDisplayed()
        .assertTextEquals("Go")
        .performClick()
    assertEquals(1, clicks)
  }

  @Test fun outlinedButton_light_isDisplayedAndClickable() = assertOutlinedButtonWorks(dark = false)

  @Test fun outlinedButton_dark_isDisplayedAndClickable() = assertOutlinedButtonWorks(dark = true)

  // ---------- DisplayPatientBoxWithIconText ----------

  @Test
  fun boxWithIconText_showsIconLabelAndChevron_andClickInvokesCallback() {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientBoxWithIconText(
            modifier = Modifier.testTag("patient_box_row"),
            text = "Sign out",
            onClick = { clicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_BOX, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_ICON, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_TEXT, useUnmergedTree = true)
        .assertTextEquals("Sign out")
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_CHEVRON, useUnmergedTree = true)
        .assertIsDisplayed()

    composeTestRule.onNodeWithTag("patient_box_row").performClick()
    assertEquals(1, clicks)
  }

  @Test
  fun boxWithIconText_hidesChevronWhenAsked() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientBoxWithIconText(text = "Sign out", showChevron = false) }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_CHEVRON, useUnmergedTree = true)
        .assertDoesNotExist()
  }

  @Test
  fun boxWithIconText_eachStyleUsesItsContainerColor() {
    lateinit var colors: ColorScheme
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        colors = MaterialTheme.colorScheme
        Column {
          PatientBoxWithIconTextStyle.entries.forEach {
            DisplayPatientBoxWithIconText(
                modifier = Modifier.testTag(it.name),
                text = "Go",
                rowStyle = it,
            )
          }
        }
      }
    }

    fun containerColor(style: PatientBoxWithIconTextStyle): Color {
      val pixels = composeTestRule.onNodeWithTag(style.name).captureToImage().toPixelMap()
      return pixels[2, pixels.height / 2]
    }

    assertEquals(colors.tertiaryContainer, containerColor(PatientBoxWithIconTextStyle.MAIN))
    assertEquals(colors.surfaceContainer, containerColor(PatientBoxWithIconTextStyle.ATTENTION))
  }

  // Only for the coverage gate: Compose default-parameter branches need a no-arg call and a call
  // that sets every parameter, including a non-empty contentDescription.
  @Test
  fun boxWithIconText_givenNothing_stillRenders() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientBoxWithIconText() } }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_BOX, useUnmergedTree = true)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_CHEVRON, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun boxWithIconText_withEveryParameter_usesIconDescriptionAndInvokesClick() {
    var clicks = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientBoxWithIconText(
            modifier = Modifier.testTag("patient_box_all_params"),
            icon = Icons.Default.Add,
            contentDescription = "add action",
            text = "Go",
            style = MaterialTheme.typography.titleLarge,
            rowStyle = PatientBoxWithIconTextStyle.MAIN,
            iconContainerColor = MaterialTheme.colorScheme.surface,
            iconColor = MaterialTheme.colorScheme.primary,
            iconTextSpacing = PATIENT_BUTTON_PADDING_BETWEEN,
            iconBoxSize = PATIENT_BUTTON_HEIGHT_SMALL,
            contentPadding = PATIENT_BUTTON_PADDING_BETWEEN,
            showChevron = true,
            onClick = { clicks++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_ICON, useUnmergedTree = true)
        .assertContentDescriptionEquals("add action")
    composeTestRule.onNodeWithTag("patient_box_all_params").performClick()
    assertEquals(1, clicks)
  }

  // Forces the Compose restart/skip branches on DisplayPatientBoxWithIconText that Sonar still
  // counts as uncovered after the no-arg and all-params calls above.
  @Test
  fun boxWithIconText_recomposesWhenLabelAndStyleChange() {
    var label by mutableStateOf("Sign out")
    var rowStyle by mutableStateOf(PatientBoxWithIconTextStyle.MAIN)
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientBoxWithIconText(
            modifier = Modifier.testTag("patient_box_recompose"),
            text = label,
            rowStyle = rowStyle,
            showChevron = rowStyle == PatientBoxWithIconTextStyle.MAIN,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_TEXT, useUnmergedTree = true)
        .assertTextEquals("Sign out")
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_CHEVRON, useUnmergedTree = true)
        .assertIsDisplayed()

    label = "Delete account"
    rowStyle = PatientBoxWithIconTextStyle.ATTENTION
    composeTestRule.waitForIdle()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_TEXT, useUnmergedTree = true)
        .assertTextEquals("Delete account")
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_CHEVRON, useUnmergedTree = true)
        .assertDoesNotExist()

    // Identical values again so the next frame can take the Compose skip path.
    label = "Delete account"
    rowStyle = PatientBoxWithIconTextStyle.ATTENTION
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("patient_box_recompose").assertIsDisplayed()
  }

  // ---------- DisplayPatientIconButton ----------

  @Test
  fun iconButton_defaults_areEnabledSquareAndHaveNoSpinner() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientIconButton() } }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON)
        .assertIsDisplayed()
        .assertIsEnabled()
        .assertWidthIsEqualTo(PATIENT_BUTTON_HEIGHT_SMALL)
        .assertHeightIsEqualTo(PATIENT_BUTTON_HEIGHT_SMALL)
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).performClick()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).assertIsEnabled()
  }

  @Test
  fun iconButton_exposesTheDescriptionOnTheButton() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientIconButton(description = "Play") } }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON)
        .assertContentDescriptionEquals("Play")
  }

  @Test
  fun iconButton_click_invokesCallbackOnce() {
    var clickCount = 0
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientIconButton(onClick = { clickCount++ }) }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).performClick()

    assertEquals(1, clickCount)
  }

  @Test
  fun iconButton_disabled_isNotEnabledAndIgnoresClicks() {
    var clickCount = 0
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientIconButton(enabled = false, onClick = { clickCount++ }) }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).assertIsNotEnabled()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).performClick()

    assertEquals(0, clickCount)
  }

  @Test
  fun iconButton_withSpinner_showsTheTaggedSpinner() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientIconButton(showSpinner = true, spinnerTestTag = "spinner") }
    }

    composeTestRule.onNodeWithTag("spinner", useUnmergedTree = true).assertIsDisplayed()
  }

  @Test
  fun iconButton_withSpinnerAndNoSpinnerTag_stillShowsTheButton() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientIconButton(showSpinner = true) } }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).assertIsDisplayed()
  }

  @Test
  fun iconButton_withoutSpinner_hasNoSpinner() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientIconButton(spinnerTestTag = "spinner") }
    }

    composeTestRule.onAllNodesWithTag("spinner", useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun iconButton_usesCustomTestTag() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientIconButton(testTag = "custom_icon_button") }
    }

    composeTestRule.onNodeWithTag("custom_icon_button").assertIsDisplayed()
  }

  @Test
  fun iconButton_eachStyleHasItsColors() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        iconButtonColors = MaterialTheme.colorScheme
        Column {
          PatientIconButtonStyle.entries.forEach {
            DisplayPatientIconButton(testTag = it.name, buttonStyle = it)
          }
        }
      }
    }

    assertEquals(iconButtonColors.primary, iconButtonColorAt(PatientIconButtonStyle.PRIMARY))
    assertEquals(iconButtonColors.tertiary, iconButtonColorAt(PatientIconButtonStyle.MAIN))
  }

  private fun iconButtonColorAt(style: PatientIconButtonStyle): Color {
    val pixels = composeTestRule.onNodeWithTag(style.name).captureToImage().toPixelMap()
    return pixels[ICON_BUTTON_CONTAINER_X, pixels.height / 2]
  }

  // ---------- DisplayPatientTextField ----------

  @Test
  fun textField_displaysControlledValueAndPassesEditsToCaller() {
    val value = mutableStateOf("")
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTextField(
            value = value.value,
            onValueChange = { value.value = it },
            placeholder = context.getString(R.string.patientMapSearchHint),
        )
      }
    }

    val field = composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD)
    field.assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.patientMapSearchHint))
        .assertIsDisplayed()

    field.performTextInput("Ada")
    assertEquals("Ada", value.value)
    field.assertTextEquals("Ada")

    value.value = "Grace"
    field.assertTextEquals("Grace")
  }

  @Test
  fun textField_displaysOptionalLabelAndCustomTag() {
    val label = context.getString(R.string.patientMapYourPosition)
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTextField(value = "Ada", label = label, testTag = "labelled_text_field")
      }
    }

    composeTestRule.onNodeWithTag("labelled_text_field").assertIsDisplayed()
    composeTestRule.onNodeWithText(label).assertIsDisplayed()
  }

  @Test
  fun textField_emptyErrorAppearsAfterFocusAndClearsWhenFilled() {
    val value = mutableStateOf("")
    val emptyMessage = context.getString(R.string.patientMapPermissionNeeded)
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTextField(
            value = value.value,
            onValueChange = { value.value = it },
            emptyErrorMessage = emptyMessage,
        )
      }
    }

    val error = composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD_ERROR)
    error.assertDoesNotExist()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).performClick()
    error.assertIsDisplayed().assertTextEquals(emptyMessage)

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).performTextInput("Ada")
    error.assertDoesNotExist()

    value.value = ""
    error.assertIsDisplayed().assertTextEquals(emptyMessage)
  }

  @Test
  fun textField_explicitErrorTakesPriorityWithoutFocus() {
    val emptyMessage = context.getString(R.string.patientMapPermissionNeeded)
    val explicitMessage = context.getString(R.string.patientMapLocationOff)
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTextField(
            emptyErrorMessage = emptyMessage,
            error = explicitMessage,
        )
      }
    }

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD_ERROR)
        .assertIsDisplayed()
        .assertTextEquals(explicitMessage)
    composeTestRule.onNodeWithText(emptyMessage).assertDoesNotExist()
  }

  @Test
  fun textField_explicitErrorUpdatesAndClearsWithCallerState() {
    val firstMessage = context.getString(R.string.patientMapPermissionNeeded)
    val secondMessage = context.getString(R.string.patientMapLocationOff)
    val errorMessage = mutableStateOf<String?>(firstMessage)
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientTextField(error = errorMessage.value) }
    }

    val error = composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD_ERROR)
    error.assertIsDisplayed().assertTextEquals(firstMessage)

    errorMessage.value = secondMessage
    error.assertIsDisplayed().assertTextEquals(secondMessage)

    errorMessage.value = null
    error.assertDoesNotExist()
  }

  @Test
  fun textField_characterGuidanceAppearsAtThresholdAfterFocus() {
    val value = mutableStateOf("Ada")
    val guidance = context.resources.getQuantityString(R.plurals.textFieldMaxCharReached, 3, 3)
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientTextField(value = value.value, maxChar = 3) }
    }

    composeTestRule.onNodeWithText(guidance).assertDoesNotExist()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).performClick()
    composeTestRule.onNodeWithText(guidance).assertIsDisplayed()

    value.value = "Ad"
    composeTestRule.onNodeWithText(guidance).assertDoesNotExist()
  }

  @Test
  fun textField_lineGuidanceIsOnlyShownInMultilineMode() {
    val singleLine = mutableStateOf(false)
    val guidance = context.resources.getQuantityString(R.plurals.textFieldMaxLinesReached, 2, 2)
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTextField(
            value = "first\nsecond",
            maxLines = 2,
            singleLine = singleLine.value,
        )
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).performClick()
    composeTestRule.onNodeWithText(guidance).assertIsDisplayed()

    singleLine.value = true
    composeTestRule.onNodeWithText(guidance).assertDoesNotExist()
  }

  @Test
  fun textField_forwardsImeAction() {
    var searches = 0
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayPatientTextField(
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { searches++ }),
        )
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).performImeAction()
    assertEquals(1, searches)
  }

  @Test
  fun textField_rejectsNonPositiveCharacterLimit() {
    assertThrows(IllegalArgumentException::class.java) {
      composeTestRule.setContent { AmberAppTheme { DisplayPatientTextField(maxChar = 0) } }
      composeTestRule.waitForIdle()
    }
  }

  @Test
  fun textField_rejectsNonPositiveMinimumLines() {
    assertThrows(IllegalArgumentException::class.java) {
      composeTestRule.setContent { AmberAppTheme { DisplayPatientTextField(minLines = 0) } }
      composeTestRule.waitForIdle()
    }
  }

  @Test
  fun textField_rejectsMinimumLinesAboveMaximumForMultilineInput() {
    assertThrows(IllegalArgumentException::class.java) {
      composeTestRule.setContent {
        AmberAppTheme { DisplayPatientTextField(minLines = 3, maxLines = 2) }
      }
      composeTestRule.waitForIdle()
    }
  }

  @Test
  fun textField_singleLineAllowsMinimumLinesAboveMultilineMaximum() {
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientTextField(singleLine = true, minLines = 3, maxLines = 2) }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).assertIsDisplayed()
  }

  // ---------- Previews ----------

  @Test
  fun previews_showTheTextFieldHintAndPatientButtons() {
    composeTestRule.setContent {
      Column {
        DisplayPatientTextFieldPreview()
        DisplayPatientButtonsPreview()
        DisplayPatientBoxWithIconTextPreview()
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.TEXT_FIELD).assertIsDisplayed()
    composeTestRule
        .onNodeWithText(context.getString(R.string.patientMapSearchHint))
        .assertIsDisplayed()

    // The labeled button takes a width fraction inside a weighted row, so it is composed but has
    // no size in this unbounded test. Existence still runs the preview.
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertExists()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertExists()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).assertExists()
    composeTestRule
        .onAllNodesWithTag(PatientUtilsTestTags.BOX_WITH_ICON_TEXT_TEXT, useUnmergedTree = true)
        .assertCountEquals(2)
  }

  @Test
  fun darkPreview_showsThePatientButtons() {
    composeTestRule.setContent { DisplayPatientButtonsDarkPreview() }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertExists()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON_WITH_ICON).assertExists()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.ICON_BUTTON).assertExists()
  }

  // ---------- DisplayPatientDialog ----------

  @Test
  fun dialog_showsItsTexts_andEachButtonCallsItsOwnCallback_andLeavesOutAMissingMessage() {
    var confirms = 0
    var dismisses = 0
    var isQuestionOnly by mutableStateOf(false)
    composeTestRule.setContent {
      AmberAppTheme {
        if (isQuestionOnly) {
          // As the guidance asks "Stop the guidance?": no message nor detail given
          DisplayPatientDialog(
              title = DIALOG_TITLE,
              confirmText = DIALOG_CONFIRM_TEXT,
              dismissText = DIALOG_DISMISS_TEXT,
              onConfirm = { confirms++ },
              onDismiss = { dismisses++ },
          )
        } else {
          DisplayPatientDialog(
              title = DIALOG_TITLE,
              message = DIALOG_MESSAGE,
              detail = DIALOG_DETAIL,
              confirmText = DIALOG_CONFIRM_TEXT,
              dismissText = DIALOG_DISMISS_TEXT,
              onConfirm = { confirms++ },
              onDismiss = { dismisses++ },
          )
        }
      }
    }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithText(DIALOG_TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithText(DIALOG_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText(DIALOG_DETAIL).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.DIALOG_CONFIRM)
        .assertTextEquals(DIALOG_CONFIRM_TEXT)
        .performClick()
    assertEquals(1 to 0, confirms to dismisses)
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.DIALOG_DISMISS)
        .assertTextEquals(DIALOG_DISMISS_TEXT)
        .performClick()
    assertEquals(1 to 1, confirms to dismisses)

    // Like "Stop the guidance?": only the title and the buttons
    isQuestionOnly = true
    composeTestRule.onNodeWithText(DIALOG_MESSAGE).assertDoesNotExist()
    composeTestRule.onNodeWithText(DIALOG_DETAIL).assertDoesNotExist()
    // No empty line left in their place
    composeTestRule.onAllNodes(hasText("")).assertCountEquals(0)
    composeTestRule.onNodeWithText(DIALOG_TITLE).assertIsDisplayed()
  }

  @Test
  fun dialogClose_showsOnlyTheX_readAsClose_keeps48Dp_andDismisses() {
    var dismisses = 0
    composeTestRule.setContent {
      AmberAppTheme { DisplayPatientDialog(title = DIALOG_TITLE, onDismiss = { dismisses++ }) }
    }
    val close = context.getString(R.string.popupDialogClose)

    // No visible "Close" word: only the X, which TalkBack reads as "Close"
    composeTestRule.onAllNodes(hasText(close), useUnmergedTree = true).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.DIALOG_CLOSE)
        .assertContentDescriptionEquals(close)
        // The X is drawn at 40 dp, but it can be pressed on 48 dp
        .assertTouchWidthIsEqualTo(DIALOG_CLOSE_MIN_SIZE)
        .assertTouchHeightIsEqualTo(DIALOG_CLOSE_MIN_SIZE)
        .performClick()
    assertEquals(1, dismisses)
  }

  @Test
  fun dialogTitle_ofOneLine_isOnTheLineOfTheClose() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientDialog(title = DIALOG_TITLE) } }

    val lines =
        composeTestRule.assertCloseIsCenteredOnFirstTitleLine(
            closeTag = PatientUtilsTestTags.DIALOG_CLOSE,
            titleTag = PatientUtilsTestTags.TITLE,
        )
    assertEquals(1, lines)
  }

  @Test
  fun dialogTitle_thatWraps_keepsTheCloseNextToItsFirstLine() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientDialog(title = DIALOG_LONG_TITLE) } }

    val lines =
        composeTestRule.assertCloseIsCenteredOnFirstTitleLine(
            closeTag = PatientUtilsTestTags.DIALOG_CLOSE,
            titleTag = PatientUtilsTestTags.TITLE,
        )
    assertTrue(lines > 1)
  }

  // Only for the 95% coverage gate: every parameter must have a default (UI conventions), and only
  // a call that leaves them out reaches the branches Compose generates for those defaults
  @Test
  fun dialog_givenNothing_stillShowsItsTwoButtons() {
    composeTestRule.setContent { AmberAppTheme { DisplayPatientDialog() } }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.DIALOG_CONFIRM).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.DIALOG_DISMISS).performClick()
  }

  @Test
  fun dialogPreview_asksTheStopQuestion_withItsTwoButtons() {
    composeTestRule.setContent { DisplayPatientDialogPreview() }
    composeTestRule
        .onNodeWithText(context.getString(R.string.guidanceStopTitle))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.DIALOG_CONFIRM)
        .assertTextEquals(context.getString(R.string.guidanceStop))
    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.DIALOG_DISMISS)
        .assertTextEquals(context.getString(R.string.guidanceKeepGoing))
  }

  private companion object {
    // What the dialog test shows: a question, a message, a detail line and its two buttons
    const val DIALOG_TITLE = "Stop?"
    // Long enough to wrap beside the close X
    const val DIALOG_LONG_TITLE = "Do you really want to stop the guidance right now?"
    val DIALOG_CLOSE_MIN_SIZE = 48.dp
    const val DIALOG_MESSAGE = "Really"
    const val DIALOG_DETAIL = "Details"
    const val DIALOG_CONFIRM_TEXT = "Stop"
    const val DIALOG_DISMISS_TEXT = "Keep going"

    /** Inside the icon button fill, away from the edge. */
    const val ICON_BUTTON_CONTAINER_X = 8
  }
}
