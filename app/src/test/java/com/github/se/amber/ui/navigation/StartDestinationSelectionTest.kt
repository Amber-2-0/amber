// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.navigation

import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.model.user.Role
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests for the destination selection functions: [startDestinationForAuthState] (signed-out
 * user goes to the auth graph, signed-in user goes to the role loading screen) and [graphForRole]
 * (each [Role] goes to its own navigation graph).
 */
class StartDestinationSelectionTest {
  @Test fun noUser_goesToAuth() = assertEquals(NavGraphs.AUTH, startDestinationForAuthState(null))

  @Test
  fun signedInUser_goesToRoleLoading() =
      assertEquals(
          TransitionScreen.RoleLoading.route,
          startDestinationForAuthState(AuthUser("some-uid")),
      )

  @Test
  fun patient_goesToPatientGraph() = assertEquals(NavGraphs.PATIENT, graphForRole(Role.PATIENT))

  @Test
  fun caregiver_goesToCaregiverGraph() =
      assertEquals(NavGraphs.CAREGIVER, graphForRole(Role.CAREGIVER))
}
