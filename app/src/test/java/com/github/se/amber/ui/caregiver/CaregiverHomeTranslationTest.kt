// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.se.amber.R
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Checks that the caregiver home screen shows its text and errors in French. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr")
class CaregiverHomeTranslationTest {
  @get:Rule val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    // The calendar of the screen reads the signed-in user: without this, it would use Firebase.
    // A signed-out user makes it stop there, before it uses any other repository.
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.repository } returns
        mockk<AuthRepository> { every { currentUser } returns null }
  }

  @After
  fun tearDown() {
    unmockkObject(AuthRepositoryProvider)
  }

  private fun setScreen(state: CaregiverHomeUIState) {
    val viewModel = mockk<CaregiverHomeViewModel>(relaxed = true)
    every { viewModel.uiState } returns MutableStateFlow(state)
    composeTestRule.setContent { CaregiverHomeScreen(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  @Test
  fun titleAndWelcomeWithThePatientNameAreInFrench() {
    setScreen(
        CaregiverHomeUIState(
            patient =
                UserProfile(uid = "p1", role = Role.PATIENT, person = Person(firstName = "Arthur"))
        )
    )

    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.TITLE).assertTextEquals("Accueil")
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals("Bienvenue\u00A0! Vous êtes avec Arthur\u00A0!")
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals("Tous les événements")
    composeTestRule.onNodeWithText("Un jour entouré a un rendez-vous.").assertExists()
    composeTestRule
        .onNodeWithText("Cliquez sur un jour pour voir ses rendez-vous ou en ajouter un.")
        .assertExists()
  }

  @Test
  fun welcomeWithoutAPatientIsInFrench() {
    setScreen(CaregiverHomeUIState(careCircle = CareCircle(id = "circle1")))

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals("Bienvenue\u00A0! Aucun patient n'est encore lié à ce cercle de soins.")
  }

  @Test
  fun errorPopupIsInFrench() {
    setScreen(CaregiverHomeUIState(errorMsgRes = R.string.caregiverHomeErrorLoadCircle))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.TITLE).assertTextEquals("Erreur")
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals("Impossible de charger le cercle de soins.")
  }
}
