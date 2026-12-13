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
import com.github.se.amber.ui.calendar.AddAppointmentScreen
import com.github.se.amber.ui.caregiver.CaregiverHomeScreen
import com.github.se.amber.ui.caregiver.parameters.CaregiverParameterScreen
import com.github.se.amber.ui.caregiver.parameters.changeCareCircle.ChangeCareCircleScreen
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationScreen
import com.github.se.amber.ui.caregiver.parameters.savedPlaces.SavedPlacesScreen
import com.github.se.amber.ui.caregiver.upload.UploadScreen
import com.github.se.amber.ui.caregiver.upload.audios.UploadAudioScreen
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreen
import com.github.se.amber.ui.caregiver.upload.text.UploadTextScreen

/** The caregiver's screens: home, upload, and the parameters with what they open. */
internal fun NavGraphBuilder.caregiverGraph(
    navigationActions: NavigationActions,
    credentialManager: CredentialManager,
) {
  // Caregiver Graph
  navigation(
      startDestination = CaregiverScreen.Home.route,
      route = NavGraphs.CAREGIVER,
  ) {
    composable(route = CaregiverScreen.Home.route) {
      CaregiverHomeScreen(
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onAddAppointmentClick = navigationActions::navigateToAddAppointment,
          onCreateCareCircleClick = {
            navigationActions.navigateTo(OnboardingScreen.CreateCareCircle)
          },
          onEnterInvitationClick = {
            navigationActions.navigateTo(OnboardingScreen.EnterInvitation)
          },
      )
    }
    composable(
        route = CaregiverScreen.AddAppointment.route,
        arguments = listOf(navArgument(NavArgs.DATE) { type = NavType.StringType }),
    ) { backStackEntry ->
      AddAppointmentScreen(
          date = navigationActions.dateFrom(backStackEntry.arguments),
          goBack = navigationActions::goBack,
          onAddEvent = navigationActions::goBack,
      )
    }
    composable(route = CaregiverScreen.Upload.route) {
      UploadScreen(
          onUploadPictureClick = { navigationActions.navigateTo(CaregiverScreen.UploadPicture) },
          onUploadAudioClick = { navigationActions.navigateTo(CaregiverScreen.UploadAudio) },
          onUploadTextClick = { navigationActions.navigateTo(CaregiverScreen.UploadText) },
          onSeePictureClick = { navigationActions.navigateTo(CommonScreen.SeePictures) },
          onSeeAudioClick = { navigationActions.navigateTo(CommonScreen.SeeAudios) },
          onSeeTextClick = { navigationActions.navigateTo(CommonScreen.SeeTexts) },
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
      )
    }
    composable(route = CaregiverScreen.UploadPicture.route) {
      UploadPictureScreen(
          onUpload = { navigationActions.navigateToGraph(NavGraphs.CAREGIVER) },
          goBack = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.UploadAudio.route) {
      UploadAudioScreen(
          onUpload = { navigationActions.navigateToGraph(NavGraphs.CAREGIVER) },
          goBack = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.UploadText.route) {
      UploadTextScreen(
          onUpload = { navigationActions.navigateToGraph(NavGraphs.CAREGIVER) },
          goBack = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.Parameters.route) {
      CaregiverParameterScreen(
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          onBoardOfPeopleClick = { navigationActions.navigateTo(CommonScreen.BoardOfPeople) },
          onCreateCareCircleClick = {
            navigationActions.navigateTo(OnboardingScreen.CreateCareCircle)
          },
          onSwitchCareCircleClick = {
            navigationActions.navigateTo(CaregiverScreen.ChangeCareCircle)
          },
          onSavedPlacesClick = { navigationActions.navigateTo(CaregiverScreen.SavedPlaces) },
          onCreateInvitationClick = {
            navigationActions.navigateTo(CaregiverScreen.CreateInvitationCode)
          },
          onEnterInvitationClick = {
            navigationActions.navigateTo(OnboardingScreen.EnterInvitation)
          },
          onSignOutClick = { navigationActions.navigateTo(CaregiverScreen.SignOut) },
          onDeleteAccountClick = { navigationActions.navigateTo(CaregiverScreen.DeleteAccount) },
      )
    }
    composable(route = CaregiverScreen.SavedPlaces.route) {
      SavedPlacesScreen(
          onBackClick = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.SignOut.route) {
      SignOutScreen(
          isPatient = false,
          onSignedOut = { navigationActions.navigateToGraph(NavGraphs.AUTH) },
          onBack = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.DeleteAccount.route) {
      DeleteAccountScreen(
          isPatient = false,
          credentialManager = credentialManager,
          onBack = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.CreateInvitationCode.route) {
      CreateInvitationScreen(
          onTabSelected = { tab -> navigationActions.navigateToTab(tab) },
          checkout = { navigationActions.goBack() },
      )
    }
    composable(route = CaregiverScreen.ChangeCareCircle.route) {
      ChangeCareCircleScreen(
          onBackClick = { navigationActions.goBack() },
      )
    }
  }
}
