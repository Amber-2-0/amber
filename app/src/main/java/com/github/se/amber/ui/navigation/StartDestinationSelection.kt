// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.navigation

import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.model.user.Role

/**
 * Navigation to the sign in screen if not connected, or to the loading screen the time to get the
 * role of the user
 */
fun startDestinationForAuthState(user: AuthUser?): String =
    if (user == null) NavGraphs.AUTH else TransitionScreen.RoleLoading.route

/** Navigation to the Graph once we know the role */
fun graphForRole(role: Role): String =
    when (role) {
      Role.CAREGIVER -> NavGraphs.CAREGIVER
      Role.PATIENT -> NavGraphs.PATIENT
    }
