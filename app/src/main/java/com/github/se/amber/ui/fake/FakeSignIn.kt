// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.fake

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.github.se.amber.R
import com.github.se.amber.ui.authentication.signIn.AuthenticationHighlights
import com.github.se.amber.ui.authentication.signIn.AuthenticationText
import com.github.se.amber.ui.navigation.CaregiverScreen
import com.github.se.amber.ui.navigation.NavigationActions
import com.github.se.amber.ui.navigation.Screen
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_BIG
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_ENORMOUS
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_MEDIUM
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_REGULAR
import com.github.se.amber.ui.theme.CAREGIVER_PADDING_SMALL

/** The route of [FakeSignInScreen] opened from the caregiver parameters. */
const val FAKE_SIGN_IN_ROUTE = "fake_sign_in"

/** The route of [FakeSignInScreen] opened from the patient parameters. */
const val PATIENT_FAKE_SIGN_IN_ROUTE = "patient_fake_sign_in"

/** Test tag of [FakeSignInScreen]. */
const val FAKE_SIGN_IN_SCREEN_TAG = "fakeSignInScreen"

/** Size of the logo of [FakeSignInScreen], a bit bigger than on the real sign-in screen. */
private val FAKE_SIGN_IN_LOGO_SIZE = 112.dp

/**
 * Adds [FakeSignInScreen] to the graph. A tap on it goes to [home].
 *
 * @param navigationActions navigates to [home].
 * @param route route of the screen.
 * @param home screen opened by a tap.
 */
fun NavGraphBuilder.fakeSignInDestination(
    navigationActions: NavigationActions,
    route: String = FAKE_SIGN_IN_ROUTE,
    home: Screen = CaregiverScreen.Home,
) {
  composable(route = route) { FakeSignInScreen(onClick = { navigationActions.navigateTo(home) }) }
}

/**
 * Looks like the sign-in screen, for the presentation, without any sign-in logic. It has a bigger
 * logo, and no Google button and no terms at the bottom. A tap anywhere on it calls [onClick], with
 * no ripple.
 *
 * It has its own layout, so that the real sign-in screen stays unchanged.
 *
 * @param onClick called on each tap.
 */
@Composable
fun FakeSignInScreen(onClick: () -> Unit = {}) {
  val density = LocalDensity.current
  var headerHeight by remember { mutableStateOf(0.dp) }
  Surface(
      modifier =
          Modifier.fillMaxSize()
              .testTag(FAKE_SIGN_IN_SCREEN_TAG)
              .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = onClick,
              ),
      color = MaterialTheme.colorScheme.background,
      contentColor = MaterialTheme.colorScheme.onBackground,
  ) {
    Box(
        modifier =
            Modifier.fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = CAREGIVER_PADDING_BIG),
    ) {
      FakeSignInHeader(
          modifier =
              Modifier.align(Alignment.TopCenter)
                  .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                  .padding(top = CAREGIVER_PADDING_ENORMOUS)
      )
      // The same space as the header is kept below the content, which centers it on the screen.
      Box(
          modifier = Modifier.fillMaxSize().padding(vertical = headerHeight),
          contentAlignment = Alignment.Center,
      ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = CAREGIVER_PADDING_MEDIUM),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_REGULAR),
        ) {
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
    }
  }
}

/**
 * The Amber logo with the brand name under it, bigger than the header of the real screens.
 *
 * @param modifier the modifier applied to the header.
 */
@Composable
private fun FakeSignInHeader(modifier: Modifier = Modifier) {
  Column(
      modifier = modifier,
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(CAREGIVER_PADDING_SMALL),
  ) {
    Image(
        painter = painterResource(R.drawable.amber_icon),
        contentDescription = stringResource(R.string.amberHeaderLogo),
        modifier = Modifier.size(FAKE_SIGN_IN_LOGO_SIZE),
    )
    Text(
        // The brand name is the same in every language
        text = stringResource(R.string.title_activity_main),
        modifier = Modifier.width(FAKE_SIGN_IN_LOGO_SIZE),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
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
