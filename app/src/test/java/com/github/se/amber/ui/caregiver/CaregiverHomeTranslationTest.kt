// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.utils.FrenchTranslationAssertions
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertNotEquals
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
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val translations = FrenchTranslationAssertions(context)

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
            isLoadingCircle = false,
            patient =
                UserProfile(uid = "p1", role = Role.PATIENT, person = Person(firstName = "Arthur")),
        )
    )

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.caregiverHomeTitle))
    translations.assertTranslated(R.string.caregiverHomeTitle)
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomePatient, "Arthur"))
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals(context.getString(R.string.calendarTitle))
    translations.assertTranslated(R.string.calendarTitle)
    composeTestRule.onNodeWithText(context.getString(R.string.calendarHintCircle)).assertExists()
    translations.assertTranslated(R.string.calendarHintCircle)
    composeTestRule
        .onNodeWithText(context.getString(R.string.calendarHintClickCaregiver))
        .assertExists()
    translations.assertTranslated(R.string.calendarHintClickCaregiver)
    translations.assertTranslated(R.string.caregiverHomeWelcomePatient, "Arthur")
  }

  @Test
  fun calendarHeadingNamesTheCareCircleInFrench() {
    setScreen(
        CaregiverHomeUIState(
            careCircle = CareCircle(id = "circle1", name = "Famille Dupont"),
            isLoadingCircle = false,
        )
    )

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals(context.getString(R.string.caregiverHomeCalendarTitle, "Famille Dupont"))
    translations.assertTranslated(R.string.caregiverHomeCalendarTitle, "Famille Dupont")
  }

  @Test
  fun welcomeWithoutAPatientIsInFrench() {
    setScreen(
        CaregiverHomeUIState(careCircle = CareCircle(id = "circle1"), isLoadingCircle = false)
    )

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomeNoPatient))
    translations.assertTranslated(R.string.caregiverHomeWelcomeNoPatient)
  }

  @Test
  fun welcomeWithoutACareCircleIsInFrench() {
    setScreen(CaregiverHomeUIState(hasNoCircle = true, isLoadingCircle = false))

    val context: Context = ApplicationProvider.getApplicationContext()
    val french = context.getString(R.string.caregiverHomeWelcomeNoCareCircle)
    val englishConfiguration =
        Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
    val english =
        context
            .createConfigurationContext(englishConfiguration)
            .getString(R.string.caregiverHomeWelcomeNoCareCircle)

    // The screen shows the French resource, and it is really translated (not the English fallback).
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT).assertTextEquals(french)
    assertNotEquals(english, french)
  }

  @Test
  fun errorPopupIsInFrench() {
    setScreen(CaregiverHomeUIState(errorMsgRes = R.string.caregiverHomeErrorLoadCircle))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.popupDialogErrorTitle))
    translations.assertTranslated(R.string.popupDialogErrorTitle)
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(context.getString(R.string.caregiverHomeErrorLoadCircle))
    translations.assertTranslated(R.string.caregiverHomeErrorLoadCircle)
  }
}
