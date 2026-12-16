// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.fake

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.github.se.amber.R
import com.github.se.amber.ui.authentication.signIn.AuthenticationHighlights
import com.github.se.amber.ui.authentication.signIn.AuthenticationLayout
import com.github.se.amber.ui.authentication.signIn.AuthenticationText
import com.github.se.amber.ui.navigation.CaregiverScreen
import com.github.se.amber.ui.navigation.NavigationActions
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR

/** The route of [FakeSignInScreen]. */
const val FAKE_SIGN_IN_ROUTE = "fake_sign_in"

/** Test tag of [FakeSignInScreen]. */
const val FAKE_SIGN_IN_SCREEN_TAG = "fakeSignInScreen"

/**
 * Adds [FakeSignInScreen] to the graph. A tap on it goes to the caregiver home.
 *
 * @param navigationActions navigates to the caregiver home.
 */
fun NavGraphBuilder.fakeSignInDestination(navigationActions: NavigationActions) {
  composable(route = FAKE_SIGN_IN_ROUTE) {
    FakeSignInScreen(onClick = { navigationActions.navigateTo(CaregiverScreen.Home) })
  }
}

/**
 * Looks exactly like the sign-in screen, without its Google button and without any sign-in logic,
 * for the presentation. A tap anywhere on it calls [onClick], with no ripple. The links of the
 * terms still open their documents.
 *
 * @param onClick called on each tap.
 */
@Composable
fun FakeSignInScreen(onClick: () -> Unit = {}) {
  AuthenticationLayout(
      modifier =
          Modifier.testTag(FAKE_SIGN_IN_SCREEN_TAG)
              .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = onClick,
              ),
      spacing = CAREGIVER_PADDING_REGULAR,
  ) {
    // The same content as EmailSignInContent, without the button. The layout centers it on the
    // screen, so nothing is added below the description where the button was.
    AuthenticationText(
        text = stringResource(R.string.signInTagline),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary,
    )
    AuthenticationHighlights(
        modifier = Modifier.padding(top = CAREGIVER_PADDING_MEDIUM),
        icons = fakeSignInHighlights,
    )
    AuthenticationText(
        text = stringResource(R.string.signInDescription),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground,
    )
  }
}

/** Preview of [FakeSignInScreen], using the Amber application theme. */
@Preview(showBackground = true)
@Composable
internal fun FakeSignInScreenPreview() {
  AmberAppTheme { FakeSignInScreen() }
}

/** The same icons as the sign-in screen: photos, voices, places, appointments. */
private val fakeSignInHighlights =
    listOf(
        Icons.Outlined.Photo,
        Icons.Outlined.Mic,
        Icons.Outlined.Place,
        Icons.Outlined.Event,
    )
