// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.navigation

import androidx.credentials.CredentialManager
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.navigation
import com.github.se.amber.ui.authentication.accountDeletion.DeleteAccountScreen
import com.github.se.amber.ui.authentication.signOut.SignOutScreen
import com.github.se.amber.ui.map.MapScreen
import com.github.se.amber.ui.patient.PatientHomeScreen
import com.github.se.amber.ui.patient.guidance.GuidanceScreen
import com.github.se.amber.ui.patient.guidance.guidanceTabFor
import com.github.se.amber.ui.patient.parameters.PatientParameterScreen
import com.github.se.amber.ui.patient.seeMedias.SeeMediasScreen
import com.github.se.amber.ui.patient.seeMedias.audios.SeeAudiosScreen
import com.github.se.amber.ui.patient.seeMedias.medias.specificPerson.SeeMediasSpecificPersonScreen
import com.github.se.amber.ui.patient.seeMedias.pictures.SeePicturesScreen
import com.github.se.amber.ui.patient.seeMedias.texts.SeeTextsScreen

/** The patient's screens: home, the media, the map and guidance, and the parameters. */
internal fun NavGraphBuilder.patientGraph(
    navigationActions: NavigationActions,
    credentialManager: CredentialManager,
) {
  // Patient Graph
  navigation(
      startDestination = PatientScreen.Home.route,
      route = NavGraphs.PATIENT,
  ) {
    composable(route = PatientScreen.Home.route) {
      PatientHomeScreen(
          onBoardOfPeopleClick = { navigationActions.navigateTo(CommonScreen.BoardOfPeople) },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onGoSomewhere = { navigationActions.navigateTo(PatientScreen.Guidance) },
      )
    }
    composable(route = PatientScreen.SeeMedias.route) {
      SeeMediasScreen(
          onSeePictureClick = { navigationActions.navigateTo(PatientScreen.SeePictures) },
          onSeeAudioClick = { navigationActions.navigateTo(PatientScreen.SeeAudios) },
          onSeeTextClick = { navigationActions.navigateTo(PatientScreen.SeeTexts) },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
      )
    }
    composable(route = PatientScreen.Map.route) {
      MapScreen(
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onGoSomewhere = { navigationActions.navigateTo(PatientScreen.Guidance) },
      )
    }
    composable(route = PatientScreen.Guidance.route) {
      GuidanceScreen(
          selectedTab = guidanceTabFor(navigationActions.previousRoute()),
          onBack = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
      )
    }
    composable(route = PatientScreen.SeePictures.route) {
      SeePicturesScreen(
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }
    composable(route = PatientScreen.SeeAudios.route) {
      SeeAudiosScreen(
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }
    composable(route = PatientScreen.SeeTexts.route) {
      SeeTextsScreen(
          onBackClick = { navigationActions.goBack() },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onPersonClick = { id -> navigationActions.navigateToSeeMediasSpecificPerson(id) },
      )
    }
    composable(
        route = PatientScreen.SeeMediasSpecificPerson.route,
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
    composable(route = PatientScreen.Parameters.route) {
      PatientParameterScreen(
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onSignOutClick = { navigationActions.navigateTo(PatientScreen.SignOut) },
          onDeleteAccountClick = { navigationActions.navigateTo(PatientScreen.DeleteAccount) },
      )
    }
    composable(route = PatientScreen.SignOut.route) {
      SignOutScreen(
          isPatient = true,
          onSignedOut = { navigationActions.navigateToGraph(NavGraphs.AUTH) },
          onBack = { navigationActions.goBack() },
      )
    }
    composable(route = PatientScreen.DeleteAccount.route) {
      DeleteAccountScreen(
          isPatient = true,
          credentialManager = credentialManager,
          onBack = { navigationActions.goBack() },
      )
    }
  }
}
