// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Lou-Anne Maier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.calendar.CalendarTestTags
import com.github.se.amber.ui.caregiver.CaregiverHomeTestTags.WELCOME_TEXT
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CaregiverHomeScreenTest {

  /**
   * Max allowed distance in dp between the title’s horizontal midpoint and the screen midpoint.
   * Layout can land a fraction of a dp off true center because of rounding.
   */
  private companion object {
    const val TITLE_CENTER_TOLERANCE_DP = 8f
  }

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private lateinit var viewModel: CaregiverHomeViewModel
  private lateinit var uiStateFlow: MutableStateFlow<CaregiverHomeUIState>

  private val caregiver =
      UserProfile(uid = "cg1", role = Role.CAREGIVER, circleIds = listOf("circle1"))
  private val patient =
      UserProfile(uid = "p1", role = Role.PATIENT, person = Person(firstName = "Arthur"))
  private val circle = CareCircle(id = "circle1", patientId = "p1")

  @Before
  fun setUp() {
    uiStateFlow =
        MutableStateFlow(
            CaregiverHomeUIState(
                caregiver = caregiver,
                careCircle = circle,
                patient = patient,
            )
        )

    viewModel = mockk(relaxed = true)

    every { viewModel.uiState } returns uiStateFlow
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

  private fun setScreen() {
    composeTestRule.setContent { CaregiverHomeScreen(viewModel = viewModel) }
    composeTestRule.waitForIdle()
  }

  @Test
  fun title_isDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun title_isHorizontallyCentered() {
    setScreen()
    val titleBounds =
        composeTestRule.onNodeWithTag(CaregiverHomeTestTags.TITLE).getUnclippedBoundsInRoot()
    val rootMid = composeTestRule.onRoot().getUnclippedBoundsInRoot().width / 2f
    val titleMid = (titleBounds.left + titleBounds.right) / 2f
    assertTrue(abs(titleMid.value - rootMid.value) < TITLE_CENTER_TOLERANCE_DP)
  }

  @Test
  fun welcomeText_isDisplayed() {
    setScreen()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT).assertIsDisplayed()
  }

  @Test
  fun welcomeText_showsNoPatientMessage_whenPatientUidIsBlank() {
    uiStateFlow.value = uiStateFlow.value.copy(patient = UserProfile())
    setScreen()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomeNoPatient))
  }

  @Test
  fun welcomeText_showsPatientFirstName() {
    setScreen()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT)
        .assertTextEquals(context.getString(R.string.caregiverHomeWelcomePatient, "Arthur"))
  }

  @Test
  fun bottomNavigationMenu_isDisplayed() {
    setScreen()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun launchedEffect_whenErrorMsgIsSet_clearErrorMsgIsCalled() {
    uiStateFlow.value = uiStateFlow.value.copy(errorMsgRes = R.string.caregiverHomeErrorNoProfile)
    setScreen()

    verify { viewModel.clearErrorMsg() }
  }

  /** Font size of the month title of the calendar, as it is drawn. */
  private fun monthTitleFontSize(): TextUnit {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(CalendarTestTags.MONTH_TITLE)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style.fontSize
  }

  // The screen is launched once: the calendar is displayed, and it has the sizes of the caregiver.
  @Test
  fun displaysTheCalendar() {
    setScreen()
    composeTestRule.onNodeWithTag(CalendarTestTags.CALENDAR).assertIsDisplayed()
    assertEquals(Typography().titleLarge.fontSize, monthTitleFontSize())
  }
}
