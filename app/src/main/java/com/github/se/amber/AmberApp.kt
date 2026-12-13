// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.ui.common.boardOfPeople.BoardOfPeopleScreen
import com.github.se.amber.ui.common.seeMedias.audios.SeeAudiosScreen
import com.github.se.amber.ui.common.seeMedias.medias.specificPerson.SeeMediasSpecificPersonScreen
import com.github.se.amber.ui.common.seeMedias.pictures.SeePicturesScreen
import com.github.se.amber.ui.common.seeMedias.texts.SeeTextsScreen
import com.github.se.amber.ui.navigation.CommonScreen
import com.github.se.amber.ui.navigation.NavArgs
import com.github.se.amber.ui.navigation.NavigationActions
import com.github.se.amber.ui.navigation.caregiverGraph
import com.github.se.amber.ui.navigation.onboardingGraph
import com.github.se.amber.ui.navigation.patientGraph
import com.github.se.amber.ui.navigation.startDestinationForAuthState

/**
 * The app's screens and how to go from one to another, from sign-in to each role's home. Each group
 * of screens is in its own graph: [onboardingGraph], [caregiverGraph] and [patientGraph].
 *
 * @param startDestination Where the app opens: sign-in, or the role loading when signed in.
 */
@Composable
fun AmberApp(
    modifier: Modifier = Modifier,
    // Gives Google sign-in its account; tests pass a fake one
    credentialManager: CredentialManager = CredentialManager.create(LocalContext.current),
    navController: NavHostController = rememberNavController(),
    startDestination: String =
        startDestinationForAuthState(AuthRepositoryProvider.default.repository.currentUser),
) {

  val navigationActions = remember(navController) { NavigationActions(navController) }

  NavHost(
      navController = navController,
      startDestination = startDestination,
      modifier = modifier,
  ) {
    composable(route = CommonScreen.BoardOfPeople.route) {
      BoardOfPeopleScreen(
          onBack = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }

    composable(route = CommonScreen.SeePictures.route) {
      SeePicturesScreen(
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }
    composable(route = CommonScreen.SeeAudios.route) {
      SeeAudiosScreen(
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }
    composable(route = CommonScreen.SeeTexts.route) {
      SeeTextsScreen(
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }
    composable(
        route = CommonScreen.SeeMediasSpecificPerson.route,
        arguments = listOf(navArgument(NavArgs.PERSON_ID) { type = NavType.StringType }),
    ) { backStackEntry ->
      val personId = navigationActions.personIdFrom(backStackEntry.arguments)
      SeeMediasSpecificPersonScreen(
          personId = personId,
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = navigationActions::navigateToSeeMediasSpecificPerson,
      )
    }

    onboardingGraph(navigationActions, credentialManager)

    caregiverGraph(navigationActions, credentialManager)

    patientGraph(navigationActions, credentialManager)
  }
}
