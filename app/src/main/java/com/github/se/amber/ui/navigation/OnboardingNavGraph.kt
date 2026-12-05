// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.navigation

import androidx.credentials.CredentialManager
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.github.se.amber.model.user.Role
import com.github.se.amber.ui.authentication.roleLoading.RoleLoadingScreen
import com.github.se.amber.ui.authentication.signIn.EmailSignInScreen
import com.github.se.amber.ui.onboarding.choice.CaregiverChoiceScreen
import com.github.se.amber.ui.onboarding.createCareCircle.CreateCareCircleScreen
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileScreen
import com.github.se.amber.ui.onboarding.invitationRedemption.InvitationRedemptionScreen

/** Sign-in, the role loading, and the onboarding of a user without a profile or a circle yet. */
internal fun NavGraphBuilder.onboardingGraph(
    navigationActions: NavigationActions,
    credentialManager: CredentialManager,
) {
  // Authentication Graph
  navigation(
      startDestination = AuthScreen.Auth.route,
      route = NavGraphs.AUTH,
  ) {
    // SignInScreen
    composable(route = AuthScreen.Auth.route) {
      EmailSignInScreen(
          credentialManager = credentialManager,
          onGoogleSignIn = { navigationActions.navigateTo(TransitionScreen.RoleLoading) },
      )
    }
  }

  // Loading Screen
  composable(route = TransitionScreen.RoleLoading.route) {
    RoleLoadingScreen(
        onRoleLoaded = { role -> navigationActions.navigateToGraph(graphForRole(role)) },
        noProfile = { navigationActions.navigateToGraph(NavGraphs.ONBOARDING) },
        // A profile with no care circle is still a draft. Reopen the form so the role can be
        // changed; the circle step is reached from that form and Cancel can return to it.
        onNeedsCareCircle = { navigationActions.navigateToGraph(NavGraphs.ONBOARDING) },
        onSignedOut = { navigationActions.navigateToGraph(NavGraphs.AUTH) },
    )
  }

  // Onboarding Screen
  navigation(
      startDestination = OnboardingScreen.CreateProfile.route,
      route = NavGraphs.ONBOARDING,
  ) {
    composable(route = OnboardingScreen.CreateProfile.route) {
      CreateProfileScreen(
          onProfileCreated = { role ->
            when (role) {
              Role.PATIENT -> navigationActions.navigateTo(OnboardingScreen.EnterInvitation)
              Role.CAREGIVER -> navigationActions.navigateTo(OnboardingScreen.CaregiverChoice)
            }
          },
          onSignedOut = { navigationActions.navigateToGraph(NavGraphs.AUTH) },
      )
    }
    composable(route = OnboardingScreen.CaregiverChoice.route) {
      CaregiverChoiceScreen(
          onBack = { navigationActions.goBack() },
          onCreateCircle = { navigationActions.navigateTo(OnboardingScreen.CreateCareCircle) },
          onJoinCircle = { navigationActions.navigateTo(OnboardingScreen.EnterInvitation) },
      )
    }
    composable(route = OnboardingScreen.CreateCareCircle.route) {
      CreateCareCircleScreen(
          onCreated = { navigationActions.navigateToGraph(NavGraphs.CAREGIVER) },
          onBack = { navigationActions.goBack() },
      )
    }
    composable(route = OnboardingScreen.EnterInvitation.route) {
      InvitationRedemptionScreen(
          onRedeemSuccess = { result ->
            navigationActions.navigateToGraph(graphForRole(result.role))
          },
          onBack = { navigationActions.goBack() },
      )
    }
  }
}
