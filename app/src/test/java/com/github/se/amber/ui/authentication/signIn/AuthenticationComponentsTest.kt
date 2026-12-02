// Written by nehachak1, with assistance fromClaude Code
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.authentication

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.style.TextAlign
import com.github.se.amber.R
import com.github.se.amber.ui.authentication.signIn.AuthenticationButton
import com.github.se.amber.ui.authentication.signIn.AuthenticationComponentTestTags
import com.github.se.amber.ui.authentication.signIn.AuthenticationComponentsPreview
import com.github.se.amber.ui.authentication.signIn.AuthenticationHighlights
import com.github.se.amber.ui.authentication.signIn.AuthenticationLayout
import com.github.se.amber.ui.authentication.signIn.AuthenticationText
import com.github.se.amber.ui.authentication.signIn.ConsentDialog
import com.github.se.amber.ui.authentication.signIn.TermsFooter
import com.github.se.amber.ui.onboarding.AmberHeaderTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.PATIENT_ICON_SIZE
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Tests the components shared by the authentication screens in isolation.
 *
 * Each component is rendered both with its default arguments and with explicit ones, so that the
 * defaults stay usable on their own.
 */
@RunWith(RobolectricTestRunner::class)
class AuthenticationComponentsTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun layoutWithDefaultsShowsHeaderAndFooter() {
    composeTestRule.setContent { AuthenticationLayout() }

    composeTestRule.onNodeWithTag(AmberHeaderTestTags.HEADER).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER).assertIsDisplayed()
  }

  @Test
  fun layoutShowsScreenContent() {
    composeTestRule.setContent {
      AuthenticationLayout(modifier = Modifier.testTag(ROOT), spacing = CAREGIVER_PADDING_BIG) {
        Text("Screen content", modifier = Modifier.testTag(TEXT))
      }
    }

    composeTestRule.onNodeWithTag(ROOT).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TEXT).assertIsDisplayed()
  }

  @Test
  fun footerIsDisplayed() {
    composeTestRule.setContent { TermsFooter() }

    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.TERMS_FOOTER).assertIsDisplayed()
  }

  @Test
  fun buttonWithDefaultsIsEnabled() {
    composeTestRule.setContent { AuthenticationButton() }

    composeTestRule.onNode(hasClickAction()).assertIsEnabled()
  }

  @Test
  fun buttonShowsTextAndForwardsClicks() {
    var clicks = 0
    composeTestRule.setContent {
      AuthenticationButton(
          modifier = Modifier.testTag(BUTTON),
          text = "Continue",
          onClick = { clicks++ },
      )
    }

    composeTestRule.onNodeWithTag(BUTTON).assertTextEquals("Continue").performClick()

    assertEquals(1, clicks)
  }

  @Test
  fun disabledButtonIgnoresClicks() {
    var clicks = 0
    composeTestRule.setContent {
      AuthenticationButton(
          modifier = Modifier.testTag(BUTTON),
          onClick = { clicks++ },
          enabled = false,
      )
    }

    composeTestRule.onNodeWithTag(BUTTON).assertIsNotEnabled().performClick()

    assertEquals(0, clicks)
  }

  @Test
  fun buttonWithLeadingIconStillShowsText() {
    composeTestRule.setContent {
      AuthenticationButton(
          modifier = Modifier.testTag(BUTTON),
          text = "Sign in with Google",
          leadingIcon = painterResource(R.drawable.google_logo),
      )
    }

    composeTestRule.onNodeWithTag(BUTTON).assertTextEquals("Sign in with Google")
  }

  @Test
  fun textWithDefaultsRendersGivenText() {
    composeTestRule.setContent {
      AuthenticationText(modifier = Modifier.testTag(TEXT), text = "Hello")
    }

    composeTestRule.onNodeWithTag(TEXT).assertTextEquals("Hello")
  }

  @Test
  fun textWithExplicitArgumentsRenders() {
    composeTestRule.setContent {
      AuthenticationText(
          modifier = Modifier.testTag(TEXT),
          text = "Hello",
          textAlign = TextAlign.Center,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.primary,
      )
    }

    composeTestRule.onNodeWithTag(TEXT).assertIsDisplayed()
  }

  @Test
  fun previewShowsEveryComponent() {
    composeTestRule.setContent { AuthenticationComponentsPreview() }

    composeTestRule.onNodeWithTag(AmberHeaderTestTags.HEADER).assertIsDisplayed()
    composeTestRule.onNodeWithText("Screen heading").assertIsDisplayed()
    composeTestRule.onNodeWithText("Disabled").assertIsNotEnabled()
  }

  @Test
  fun closingTheConsentPopup_declines() {
    var declines = 0
    composeTestRule.setContent { AmberAppTheme { ConsentDialog(onDecline = { declines++ }) } }

    composeTestRule.onNodeWithTag(AuthenticationComponentTestTags.CONSENT_DECLINE).performClick()

    assertEquals(1, declines)
  }

  @Test
  fun highlights_showEachIconWithoutABox_spacedEvenly() {
    val icons = listOf(Icons.Outlined.Photo, Icons.Outlined.Mic, Icons.Outlined.Place)
    composeTestRule.setContent { AmberAppTheme { AuthenticationHighlights(icons = icons) } }

    composeTestRule
        .onNodeWithTag(AuthenticationComponentTestTags.HIGHLIGHTS)
        .assertWidthIsEqualTo(
            PATIENT_ICON_SIZE * icons.size + CAREGIVER_PADDING_MEDIUM * (icons.size - 1)
        )
  }

  private companion object {
    const val ROOT = "test_root"
    const val BUTTON = "test_button"
    const val TEXT = "test_text"
  }
}
