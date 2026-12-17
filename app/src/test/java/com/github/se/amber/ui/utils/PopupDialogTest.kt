// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.utils

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Tests [PopupDialog] for both roles: its frame, title, close button, content and action button are
 * displayed, its buttons call the caller's callbacks, and its action button can be locked. Each
 * role is also checked on what really differs between them: the title text size, the close icon
 * size and the helper drawing the action button.
 *
 * Tests [PopupDialogForErrors] too: its title, message and close button are displayed with the
 * shared test tags, closing it calls the caller's callback, and the role changes the text sizes.
 */
@RunWith(RobolectricTestRunner::class)
class PopupDialogTest {

  @get:Rule val composeTestRule = createComposeRule()

  private var dismissCount = 0
  private var actionCount = 0

  // Read from the theme while the popup is shown, so the tests follow the typography of the app.
  private var patientTitleSize = TextUnit.Unspecified
  private var caregiverTitleSize = TextUnit.Unspecified
  private var patientErrorMessageSize = TextUnit.Unspecified
  private var caregiverErrorMessageSize = TextUnit.Unspecified

  @Before
  fun setUp() {
    dismissCount = 0
    actionCount = 0
  }

  /**
   * Shows the popup. The patient popup is shown through the default value of `isPatient`, so the
   * default is covered too.
   */
  private fun setPopup(
      isPatient: Boolean = true,
      actionEnabled: Boolean = true,
      title: String = TITLE_TEXT,
  ) {
    composeTestRule.setContent {
      AmberAppTheme {
        patientTitleSize = MaterialTheme.typography.headlineLarge.fontSize
        caregiverTitleSize = MaterialTheme.typography.headlineSmall.fontSize
        val content: @Composable () -> Unit = {
          Text(text = CONTENT_TEXT, modifier = Modifier.testTag(CONTENT_TAG))
        }
        if (isPatient) {
          PopupDialog(
              title = title,
              onDismiss = { dismissCount++ },
              actionText = ACTION_TEXT,
              onAction = { actionCount++ },
              actionEnabled = actionEnabled,
              dialogTestTag = DIALOG_TAG,
              titleTestTag = TITLE_TAG,
              dismissTestTag = DISMISS_TAG,
              actionTestTag = ACTION_TAG,
              content = content,
          )
        } else {
          PopupDialog(
              isPatient = false,
              title = title,
              onDismiss = { dismissCount++ },
              actionText = ACTION_TEXT,
              onAction = { actionCount++ },
              actionEnabled = actionEnabled,
              dialogTestTag = DIALOG_TAG,
              titleTestTag = TITLE_TAG,
              dismissTestTag = DISMISS_TAG,
              actionTestTag = ACTION_TAG,
              content = content,
          )
        }
      }
    }
  }

  /** Checks everything the popup shows, then that its two buttons call the caller's callbacks. */
  private fun assertPopupIsDisplayedAndItsButtonsWork() {
    composeTestRule.onNodeWithTag(DIALOG_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TITLE_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DISMISS_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CONTENT_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsDisplayed()
    // The close icon shares the title row (vertically aligned), at the top end.
    val dismissBounds = composeTestRule.onNodeWithTag(DISMISS_TAG).getUnclippedBoundsInRoot()
    val titleBounds = composeTestRule.onNodeWithTag(TITLE_TAG).getUnclippedBoundsInRoot()
    assertTrue(
        "Close button must be vertically aligned with the title",
        dismissBounds.top < titleBounds.bottom && titleBounds.top < dismissBounds.bottom,
    )
    val contentBounds = composeTestRule.onNodeWithTag(CONTENT_TAG).getUnclippedBoundsInRoot()
    val actionBounds = composeTestRule.onNodeWithTag(ACTION_TAG).getUnclippedBoundsInRoot()

    assertTrue(
        "Content must remain below the title",
        contentBounds.top >= titleBounds.bottom,
    )

    assertTrue(
        "Spare space must be below the content",
        contentBounds.top - titleBounds.bottom < actionBounds.top - contentBounds.bottom,
    )

    composeTestRule.onNodeWithTag(DISMISS_TAG).performClick()
    assertEquals(1, dismissCount)

    composeTestRule.onNodeWithTag(ACTION_TAG).performClick()
    assertEquals(1, actionCount)
  }

  /**
   * Checks that the X is centered on the first line of the title. The caregiver title is tagged
   * before its top padding, so its text starts that padding lower than its node.
   *
   * @return the number of lines of the title.
   */
  private fun assertCloseIsOnTitleLine(isPatient: Boolean): Int =
      composeTestRule.assertCloseIsCenteredOnFirstTitleLine(
          closeTag = DISMISS_TAG,
          titleTag = TITLE_TAG,
          titleTextInset = if (isPatient) 0.dp else CAREGIVER_PADDING_SMALL,
      )

  /** Font size of the title, read from its text layout. */
  private fun titleFontSize(): TextUnit {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(TITLE_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(layouts)
    return layouts.first().layoutInput.style.fontSize
  }

  /** The close icon, inside the close button. */
  private fun closeIcon() =
      composeTestRule.onNode(hasParent(hasTestTag(DISMISS_TAG)), useUnmergedTree = true)

  /** Text drawn only by [com.github.se.amber.ui.caregiver.DisplayCaregiverButton]. */
  private fun caregiverButtonText() =
      composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.TEXT, useUnmergedTree = true)

  @Test
  fun patientPopupIsDisplayedAndItsButtonsWork() {
    setPopup(isPatient = true)
    assertPopupIsDisplayedAndItsButtonsWork()

    assertEquals(patientTitleSize, titleFontSize())
    closeIcon().assertWidthIsEqualTo(PATIENT_ICON_SIZE)
    caregiverButtonText().assertDoesNotExist()
  }

  @Test
  fun caregiverPopupIsDisplayedAndItsButtonsWork() {
    setPopup(isPatient = false)
    assertPopupIsDisplayedAndItsButtonsWork()

    assertEquals(caregiverTitleSize, titleFontSize())
    closeIcon().assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)
    caregiverButtonText().assertExists()
  }

  @Test
  fun patientTitleOfOneLineIsOnTheLineOfTheClose() {
    setPopup()
    assertEquals(1, assertCloseIsOnTitleLine(isPatient = true))
  }

  @Test
  fun caregiverTitleOfOneLineIsOnTheLineOfTheClose() {
    setPopup(isPatient = false)
    assertEquals(1, assertCloseIsOnTitleLine(isPatient = false))
  }

  // Without the native graphics, Robolectric does not wrap the text.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun patientTitleThatWrapsKeepsTheCloseNextToItsFirstLine() {
    setPopup(title = LONG_TITLE_TEXT)
    assertTrue(assertCloseIsOnTitleLine(isPatient = true) > 1)
  }

  // Without the native graphics, Robolectric does not wrap the text.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun caregiverTitleThatWrapsKeepsTheCloseNextToItsFirstLine() {
    setPopup(isPatient = false, title = LONG_TITLE_TEXT)
    assertTrue(assertCloseIsOnTitleLine(isPatient = false) > 1)
  }

  @Test
  fun closeShowsNoLabelAndKeepsATouchTargetOf48Dp() {
    setPopup()
    composeTestRule
        .onAllNodes(hasText(string(R.string.popupDialogClose)), useUnmergedTree = true)
        .assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(DISMISS_TAG)
        .assertContentDescriptionEquals(string(R.string.popupDialogClose))
        // The X is drawn at 40 dp, but it can be pressed on 48 dp
        .assertTouchWidthIsEqualTo(MIN_TOUCH_TARGET)
        .assertTouchHeightIsEqualTo(MIN_TOUCH_TARGET)
  }

  /** Shows a popup whose custom header is [headerHeight] high. */
  private fun setPopupWithHeader(headerHeight: Dp) {
    composeTestRule.setContent {
      AmberAppTheme {
        PopupDialog(
            dismissTestTag = DISMISS_TAG,
            header = {
              Column(modifier = Modifier.height(headerHeight).testTag(HEADER_TAG)) {
                Text(text = TITLE_TEXT)
                Text(text = CONTENT_TEXT)
              }
            },
        )
      }
    }
  }

  /** Checks that the middle of the close X is the middle of the custom header. */
  private fun assertCloseIsCenteredOnTheHeader() {
    val header = composeTestRule.onNodeWithTag(HEADER_TAG).getUnclippedBoundsInRoot()
    val close = composeTestRule.onNodeWithTag(DISMISS_TAG).getUnclippedBoundsInRoot()
    assertEquals(
        ((header.top + header.bottom) / 2).value,
        ((close.top + close.bottom) / 2).value,
        0.5f,
    )
  }

  @Test
  fun closeIsCenteredOnACustomHeaderTallerThanIt() {
    setPopupWithHeader(TALL_HEADER_HEIGHT)
    assertCloseIsCenteredOnTheHeader()
  }

  @Test
  fun closeIsCenteredOnACustomHeaderShorterThanIt() {
    setPopupWithHeader(SHORT_HEADER_HEIGHT)
    assertCloseIsCenteredOnTheHeader()
  }

  // ---------------------------------------------------------------------------------------------
  // PopupCloseButton
  // ---------------------------------------------------------------------------------------------

  /**
   * Shows a title tagged [TITLE_TAG], with [CLOSE_TEST_PADDING] above it, and the close X beside
   * it. The style of the title is made from the typography of the app by [style].
   */
  private fun setTitleAndClose(style: Typography.() -> TextStyle) {
    composeTestRule.setContent {
      AmberAppTheme {
        val titleStyle = MaterialTheme.typography.style()
        Box(modifier = Modifier.fillMaxWidth()) {
          Text(
              text = TITLE_TEXT,
              style = titleStyle,
              modifier = Modifier.padding(top = CLOSE_TEST_PADDING).testTag(TITLE_TAG),
          )
          PopupCloseButton(
              onClick = { dismissCount++ },
              iconSize = CAREGIVER_ICON_SIZE,
              modifier = Modifier.align(Alignment.TopEnd),
              testTag = DISMISS_TAG,
              titleStyle = titleStyle,
              titleTopPadding = CLOSE_TEST_PADDING,
          )
        }
      }
    }
  }

  /** Checks that the X stays at the top, where the top padding of the title starts. */
  private fun assertCloseIsAtTheTopOfTheTitle() {
    assertEquals(
        composeTestRule.onNodeWithTag(TITLE_TAG).getUnclippedBoundsInRoot().top.value -
            CLOSE_TEST_PADDING.value + CLOSE_TOUCH_MARGIN.value,
        composeTestRule.onNodeWithTag(DISMISS_TAG).getUnclippedBoundsInRoot().top.value,
        0.5f,
    )
  }

  // Only for the 95% coverage gate: the popups pass every parameter of the close button, and only
  // a call that leaves them out reaches the branches Compose generates for their defaults.
  @Test
  fun closeWithItsDefaultsStaysAtTheTopAndCloses() {
    composeTestRule.setContent {
      AmberAppTheme {
        Box(modifier = Modifier.testTag(HEADER_TAG)) {
          PopupCloseButton(onClick = { dismissCount++ }, iconSize = CAREGIVER_ICON_SIZE)
        }
      }
    }

    val close = composeTestRule.onNodeWithContentDescription(string(R.string.popupDialogClose))
    // The 40 dp X sits in the middle of its 48 dp touch area, which starts at the top.
    assertEquals(
        composeTestRule.onNodeWithTag(HEADER_TAG).getUnclippedBoundsInRoot().top.value +
            CLOSE_TOUCH_MARGIN.value,
        close.getUnclippedBoundsInRoot().top.value,
        0.5f,
    )
    close.performClick()
    assertEquals(1, dismissCount)
  }

  // Without the native graphics, Robolectric ignores the line height of the text.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun closeIsCenteredOnATitleWithALineHeightInEm() {
    setTitleAndClose { headlineSmall.copy(lineHeight = 1.5.em) }
    composeTestRule.assertCloseIsCenteredOnFirstTitleLine(DISMISS_TAG, TITLE_TAG)
  }

  @Test
  fun closeStaysAtTheTopOfATitleWithoutALineHeight() {
    setTitleAndClose { headlineSmall.copy(lineHeight = TextUnit.Unspecified) }
    assertCloseIsAtTheTopOfTheTitle()
  }

  // An em line height of an em font size gives no height the X can use.
  @Test
  fun closeStaysAtTheTopOfATitleWithAFontSizeInEm() {
    setTitleAndClose { headlineSmall.copy(fontSize = 1.em, lineHeight = 1.5.em) }
    assertCloseIsAtTheTopOfTheTitle()
  }

  // A small system font makes the caregiver title line shorter than the 48 dp button. Without the
  // native graphics, Robolectric ignores the line height of the text.
  @Test
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  fun caregiverCloseStaysOnTheTitleLineWithASmallFont() {
    RuntimeEnvironment.setFontScale(SMALL_FONT_SCALE)
    setPopup(isPatient = false)

    // The small font reaches the popup: the title line is shorter than at the full font size.
    val title =
        composeTestRule.onNodeWithTag(TITLE_TAG, useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    title.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    val lineHeight = layouts.first().getLineBottom(0) - layouts.first().getLineTop(0)
    val fullLineHeight =
        with(Density(title.layoutInfo.density.density)) { FULL_CAREGIVER_LINE_HEIGHT.toPx() }
    assertTrue(lineHeight < fullLineHeight)
    assertEquals(1, assertCloseIsOnTitleLine(isPatient = false))
  }

  @Test
  fun patientActionIsLockedWhenNotEnabled() {
    setPopup(isPatient = true, actionEnabled = false)
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsNotEnabled()
  }

  @Test
  fun caregiverActionIsLockedWhenNotEnabled() {
    setPopup(isPatient = false, actionEnabled = false)
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsNotEnabled()
  }

  @Test
  fun popupWithDefaultParametersIsDisplayedWithoutActionAndCloseDoesNothing() {
    // Only the tags are given: title, content, action, callbacks, role... use their default value
    composeTestRule.setContent {
      AmberAppTheme { PopupDialog(dialogTestTag = DIALOG_TAG, dismissTestTag = DISMISS_TAG) }
    }

    composeTestRule.onNodeWithTag(DIALOG_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DISMISS_TAG).assertIsDisplayed()
    // Default actionText is blank: the only clickable thing is the close button
    composeTestRule
        .onAllNodes(
            hasClickAction() and hasAnyAncestor(hasTestTag(DIALOG_TAG)) and !hasTestTag(DISMISS_TAG)
        )
        .assertCountEquals(0)

    // The default onDismiss is a no-op: closing must not crash
    composeTestRule.onNodeWithTag(DISMISS_TAG).performClick()
    assertEquals(0, dismissCount)
  }

  @Test
  fun popupWithCustomPropertiesAndDefaultActionIsDisplayed() {
    // properties and minHeightFraction are given, onAction keeps its default no-op
    composeTestRule.setContent {
      AmberAppTheme {
        PopupDialog(
            title = TITLE_TEXT,
            actionText = ACTION_TEXT,
            minHeightFraction = 0.2f,
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnClickOutside = false,
                ),
            dialogTestTag = DIALOG_TAG,
            actionTestTag = ACTION_TAG,
        )
      }
    }

    composeTestRule.onNodeWithTag(DIALOG_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsDisplayed().performClick()
    assertEquals(0, actionCount)
  }

  /** Long content scrolls to its last item while the header and the action remain usable. */
  private fun assertHeaderStaysVisibleAfterScrolling(isPatient: Boolean) {
    composeTestRule.setContent {
      AmberAppTheme {
        patientTitleSize = MaterialTheme.typography.headlineLarge.fontSize
        caregiverTitleSize = MaterialTheme.typography.headlineSmall.fontSize
        PopupDialog(
            isPatient = isPatient,
            title = TITLE_TEXT,
            onDismiss = { dismissCount++ },
            actionText = ACTION_TEXT,
            onAction = { actionCount++ },
            titleTestTag = TITLE_TAG,
            dismissTestTag = DISMISS_TAG,
            actionTestTag = ACTION_TAG,
        ) {
          Column {
            repeat(100) { index ->
              Text(
                  text = CONTENT_TEXT,
                  modifier = Modifier.testTag("$CONTENT_TAG$index"),
              )
            }
          }
        }
      }
    }
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsDisplayed()
    val initialActionBounds = composeTestRule.onNodeWithTag(ACTION_TAG).getUnclippedBoundsInRoot()

    composeTestRule.onNodeWithTag("${CONTENT_TAG}99").performScrollTo().assertIsDisplayed()
    // The action is outside the scroll area, so scrolling the content does not move it.
    assertEquals(
        initialActionBounds,
        composeTestRule.onNodeWithTag(ACTION_TAG).getUnclippedBoundsInRoot(),
    )
    composeTestRule.onNodeWithTag(TITLE_TAG).assertIsDisplayed()
    assertEquals(if (isPatient) patientTitleSize else caregiverTitleSize, titleFontSize())
    composeTestRule.onNodeWithTag(DISMISS_TAG).assertIsDisplayed()

    // The action stays below the scroll area, so it is visible without scrolling to it.
    composeTestRule.onNodeWithTag(ACTION_TAG).assertIsDisplayed().performClick()
    assertEquals(1, actionCount)
    composeTestRule.onNodeWithTag(TITLE_TAG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(DISMISS_TAG).performClick()
    assertEquals(1, dismissCount)
  }

  @Test
  fun patientPopupHeaderStaysVisibleWhileLongBodyScrolls() {
    assertHeaderStaysVisibleAfterScrolling(isPatient = true)
  }

  @Test
  fun caregiverPopupHeaderStaysVisibleWhileLongBodyScrolls() {
    assertHeaderStaysVisibleAfterScrolling(isPatient = false)
  }

  // ---------------------------------------------------------------------------------------------
  // PopupDialogForErrors
  // ---------------------------------------------------------------------------------------------

  /** Text of a string resource, read with the same configuration as the popup. */
  private fun string(resId: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(resId)

  /**
   * Shows the error popup with a message distinct from its title, and reads from the theme the text
   * sizes expected for each role.
   */
  private fun setErrorPopup(isPatient: Boolean) {
    composeTestRule.setContent {
      AmberAppTheme {
        patientTitleSize = MaterialTheme.typography.headlineLarge.fontSize
        caregiverTitleSize = MaterialTheme.typography.headlineSmall.fontSize
        patientErrorMessageSize = MaterialTheme.typography.titleLarge.fontSize
        caregiverErrorMessageSize = MaterialTheme.typography.titleMedium.fontSize
        PopupDialogForErrors(
            errorMsgRes = ERROR_MESSAGE_RES,
            onDismiss = { dismissCount++ },
            isPatient = isPatient,
        )
      }
    }
  }

  /**
   * Checks everything the error popup shows with the shared test tags (the title and the message
   * texts included), that no action button is drawn, then that its close button calls the caller's
   * callback.
   */
  private fun assertErrorPopupIsDisplayedAndItCanBeClosed() {
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.popupDialogErrorTitle))
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(string(ERROR_MESSAGE_RES))
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).assertIsDisplayed()
    // The only clickable thing in the popup is the close button: no action button, whatever its tag
    composeTestRule
        .onAllNodes(
            hasClickAction() and
                hasAnyAncestor(hasTestTag(PopupDialogForErrorsTestTags.DIALOG)) and
                !hasTestTag(PopupDialogForErrorsTestTags.DISMISS)
        )
        .assertCountEquals(0)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    assertEquals(1, dismissCount)
  }

  /** Font size of the text carrying [tag], read from its text layout. */
  private fun fontSizeOf(tag: String): TextUnit {
    val layouts = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(layouts)
    return layouts.first().layoutInput.style.fontSize
  }

  @Test
  fun patientErrorPopupIsDisplayedAndCanBeClosed() {
    setErrorPopup(isPatient = true)
    assertErrorPopupIsDisplayedAndItCanBeClosed()

    assertEquals(patientTitleSize, fontSizeOf(PopupDialogForErrorsTestTags.TITLE))
    assertEquals(patientErrorMessageSize, fontSizeOf(PopupDialogForErrorsTestTags.MESSAGE))
  }

  @Test
  fun caregiverErrorPopupIsDisplayedAndCanBeClosed() {
    setErrorPopup(isPatient = false)
    assertErrorPopupIsDisplayedAndItCanBeClosed()

    assertEquals(caregiverTitleSize, fontSizeOf(PopupDialogForErrorsTestTags.TITLE))
    assertEquals(caregiverErrorMessageSize, fontSizeOf(PopupDialogForErrorsTestTags.MESSAGE))
  }

  @Test
  @Config(qualifiers = "fr")
  fun errorPopupIsShownInFrench() {
    setErrorPopup(isPatient = true)

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.TITLE)
        .assertTextEquals(string(R.string.popupDialogErrorTitle))
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(ERROR_MESSAGE_RES))
  }

  @Test
  fun errorPopupWithDefaultParametersIsDisplayedAsPatientAndCloseDoesNothing() {
    var patientMessageSize = TextUnit.Unspecified
    composeTestRule.setContent {
      AmberAppTheme {
        patientMessageSize = MaterialTheme.typography.titleLarge.fontSize
        PopupDialogForErrors()
      }
    }

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.popupDialogErrorTitle))
    assertEquals(patientMessageSize, fontSizeOf(PopupDialogForErrorsTestTags.MESSAGE))

    // The default onDismiss is a no-op: closing must neither crash nor reach another callback.
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    assertEquals(0, dismissCount)
  }

  private companion object {
    const val DIALOG_TAG = "popup_dialog_test_dialog"
    const val TITLE_TAG = "popup_dialog_test_title"
    const val DISMISS_TAG = "popup_dialog_test_dismiss"
    const val CONTENT_TAG = "popup_dialog_test_content"
    const val ACTION_TAG = "popup_dialog_test_action"
    const val TITLE_TEXT = "Title"
    const val CONTENT_TEXT = "Content"
    const val ACTION_TEXT = "Action"
    const val HEADER_TAG = "popup_test_header"
    // Long enough to wrap in the popup, for both roles.
    const val LONG_TITLE_TEXT = "A popup title long enough to wrap on more than one line"
    val MIN_TOUCH_TARGET = 48.dp
    // Taller and shorter than the 48 dp of the close button
    val TALL_HEADER_HEIGHT = 80.dp
    val SHORT_HEADER_HEIGHT = 24.dp
    // Space above the title in the PopupCloseButton tests
    val CLOSE_TEST_PADDING = 8.dp
    // Space between the edge of the touch area of the X and the 40 dp X drawn inside it
    val CLOSE_TOUCH_MARGIN = 4.dp
    // A small system font, as set in the settings of some phones
    const val SMALL_FONT_SCALE = 0.85f
    // Line height of the caregiver title at the full font size
    val FULL_CAREGIVER_LINE_HEIGHT = 32.sp

    // Any string resource different from the error title, to tell the title and the message apart.
    val ERROR_MESSAGE_RES = R.string.popupDialogClose
  }
}
