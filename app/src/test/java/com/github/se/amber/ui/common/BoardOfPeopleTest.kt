// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import io.mockk.every
import io.mockk.mockk
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class BoardOfPeopleScreenTest {

  @get:Rule val composeTestRule = createComposeRule()

  // ---------------------------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------------------------

  /** Owner whose default `viewModel()` returns [viewModel], so screens can use their defaults. */
  private class FakeViewModelStoreOwner(private val viewModel: BoardOfPeopleViewModel) :
      ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    override val viewModelStore = ViewModelStore()
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory = viewModelFactory {
      initializer { viewModel }
    }
    override val defaultViewModelCreationExtras: CreationExtras = CreationExtras.Empty
  }

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun englishString(id: Int): String {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val englishConfig =
        Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
    return context.createConfigurationContext(englishConfig).getString(id)
  }

  private fun mockedViewModel(
      stateFlow: MutableStateFlow<BoardOfPeopleUIState>
  ): BoardOfPeopleViewModel {
    val mocked = mockk<BoardOfPeopleViewModel>(relaxed = true)
    every { mocked.uiState } returns stateFlow
    return mocked
  }

  /** A mocked view model that stays in the empty state. */
  private fun emptyStateViewModel() =
      mockedViewModel(MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty))

  // ---------------------------------------------------------------------------------------------
  // Tests
  // ---------------------------------------------------------------------------------------------

  @Test
  fun screen_showsEmptyMessageThenTheCareCircleName_whenTheStateChanges() {
    val circleName = "Family circle"
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleEmpty))
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertDoesNotExist()

    stateFlow.value = BoardOfPeopleUIState.Content(careCircleName = circleName)
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
        .assertIsDisplayed()
        .assertTextEquals(circleName)
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertDoesNotExist()

    // And back to the empty state
    stateFlow.value = BoardOfPeopleUIState.Empty
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME).assertDoesNotExist()
  }

  @Test
  fun screen_showsTheCareCircleName_whenTheStateIsContentFromTheStart() {
    val circleName = "Arthur's family"
    val stateFlow =
        MutableStateFlow<BoardOfPeopleUIState>(
            BoardOfPeopleUIState.Content(careCircleName = circleName)
        )
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
        .assertIsDisplayed()
        .assertTextEquals(circleName)
    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.EMPTY).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
  }

  @Test
  fun screen_callsGoBack_inBothStates() {
    var goBackClicks = 0
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty)
    composeTestRule.setContent {
      BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow), onBack = { goBackClicks++ })
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, goBackClicks)

    stateFlow.value = BoardOfPeopleUIState.Content(careCircleName = "Family circle")
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(2, goBackClicks)
  }

  @Test
  fun screen_withDefaultParameters_doesNotCrashOnBack() {
    // Default goBack is a no-op. The default viewModel() is provided by this owner, with a fake.
    val owner = FakeViewModelStoreOwner(emptyStateViewModel())

    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { BoardOfPeopleScreen() }
    }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    composeTestRule.onNodeWithTag(BoardOfPeopleTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun screen_recomposesWithSameThenNewParameters() {
    var goBackClicks = 0
    var recompositionTrigger by mutableIntStateOf(0)
    val firstGoBack: () -> Unit = {}
    val secondGoBack: () -> Unit = { goBackClicks++ }
    // Created once, outside the composition, so the screen sees the same instance each time
    val screenViewModel = emptyStateViewModel()

    composeTestRule.setContent {
      // Reading the trigger recomposes this lambda each time it changes
      val goBack = if (recompositionTrigger < 2) firstGoBack else secondGoBack
      BoardOfPeopleScreen(viewModel = screenViewModel, onBack = goBack)
    }

    // Same parameters: Compose skips the screen
    composeTestRule.runOnIdle { recompositionTrigger = 1 }
    // New goBack: the screen runs again with the new callback
    composeTestRule.runOnIdle { recompositionTrigger = 2 }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertEquals(1, goBackClicks)
  }

  @Test
  fun previewRendersWithoutCrashing() {
    // The preview uses the default viewModel(): give it a mocked one.
    val owner = FakeViewModelStoreOwner(emptyStateViewModel())

    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        BoardOfPeopleScreenPreview()
      }
    }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench_whenEmpty() {
    val stateFlow = MutableStateFlow<BoardOfPeopleUIState>(BoardOfPeopleUIState.Empty)
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.boardOfPeopleEmpty))
    assertNotEquals(englishString(R.string.boardOfPeopleTitle), string(R.string.boardOfPeopleTitle))
    assertNotEquals(englishString(R.string.boardOfPeopleEmpty), string(R.string.boardOfPeopleEmpty))
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench_whenContent_andTheCircleNameIsNotTranslated() {
    val circleName = "Famille d'Arthur"
    val stateFlow =
        MutableStateFlow<BoardOfPeopleUIState>(
            BoardOfPeopleUIState.Content(careCircleName = circleName)
        )
    composeTestRule.setContent { BoardOfPeopleScreen(viewModel = mockedViewModel(stateFlow)) }

    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.TITLE)
        .assertTextEquals(string(R.string.boardOfPeopleTitle))
    // The care circle name is user data: shown exactly as typed
    composeTestRule
        .onNodeWithTag(BoardOfPeopleTestTags.CARE_CIRCLE_NAME)
        .assertIsDisplayed()
        .assertTextEquals(circleName)
  }
}
