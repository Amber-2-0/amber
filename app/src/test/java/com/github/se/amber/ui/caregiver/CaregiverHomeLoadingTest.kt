// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Checks that the caregiver home screen shows nothing that changes while its circle loads. */
@RunWith(RobolectricTestRunner::class)
class CaregiverHomeLoadingTest {
  @get:Rule val composeTestRule = createComposeRule()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val uiState = MutableStateFlow(CaregiverHomeUIState())

  @Before
  fun setUp() {
    // The calendar reads the signed-in user: a signed-out one keeps it away from Firebase
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.repository } returns
        mockk<AuthRepository> { every { currentUser } returns null }
    val viewModel = mockk<CaregiverHomeViewModel>(relaxed = true)
    every { viewModel.uiState } returns uiState
    composeTestRule.setContent { CaregiverHomeScreen(viewModel = viewModel) }
  }

  @After
  fun tearDown() {
    unmockkObject(AuthRepositoryProvider)
  }

  private val loadedCircle = CareCircle(id = "circle1", name = "Family")

  private fun assertNoCircleContent() {
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.WELCOME_TEXT).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.CALENDAR_HINT).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON)
        .assertDoesNotExist()
  }

  @Test
  fun whileTheCircleLoads_onlyTheTitleTheTabsAndTheIndicatorShow() {
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.TITLE)
        .assertTextEquals(context.getString(R.string.caregiverHomeTitle))
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
    assertNoCircleContent()
  }

  @Test
  fun onceTheCircleLoaded_theCalendarShowsWithTheCircleName() {
    composeTestRule.runOnIdle {
      uiState.value =
          CaregiverHomeUIState(
              careCircle = loadedCircle,
              isLoadingCircle = false,
          )
    }

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals(
            context.getString(R.string.caregiverHomeCalendarTitle, loadedCircle.name),
        )
    assertEquals(TextAlign.Center, textAlignOf(CaregiverHomeTestTags.CALENDAR_TITLE))
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertDoesNotExist()
  }

  /** Text alignment of the text tagged [tag], as it is drawn. */
  private fun textAlignOf(tag: String): TextAlign? {
    val results = mutableListOf<TextLayoutResult>()
    composeTestRule
        .onNodeWithTag(tag)
        .fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult]
        .action
        ?.invoke(results)
    return results.first().layoutInput.style.textAlign
  }

  @Test
  fun withoutACircle_theButtonsShowInsteadOfTheCalendarAndNeverBeforeTheLoadEnds() {
    // Known to have no circle, but still loading: nothing yet
    composeTestRule.runOnIdle { uiState.value = CaregiverHomeUIState(hasNoCircle = true) }
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertIsDisplayed()
    assertNoCircleContent()

    composeTestRule.runOnIdle {
      uiState.value = CaregiverHomeUIState(hasNoCircle = true, isLoadingCircle = false)
    }

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON).assertIsDisplayed()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertDoesNotExist()
  }

  @Test
  fun whenTheCircleFailedToLoad_theCalendarFallsBackOnTheTitleWithoutName() {
    composeTestRule.runOnIdle {
      uiState.value =
          CaregiverHomeUIState(
              isLoadingCircle = false,
              errorMsgRes = R.string.caregiverHomeErrorLoadCircle,
          )
    }

    composeTestRule
        .onNodeWithTag(CaregiverHomeTestTags.CALENDAR_TITLE)
        .assertTextEquals(context.getString(R.string.calendarTitle))
    composeTestRule.onNodeWithTag(CaregiverHomeTestTags.LOADING).assertDoesNotExist()
  }
}
