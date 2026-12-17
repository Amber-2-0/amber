// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.common.seeMedias.medias

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.media.MediaCardTestTags
import com.github.se.amber.ui.media.MediaCardViewModel
import com.github.se.amber.ui.media.UnconfinedMainDispatcherRule
import com.github.se.amber.ui.media.clickRelatedPerson
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.CAREGIVER_ICON_SIZE
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SeeGeneralMediasTest {
  @get:Rule val mainDispatcherRule = UnconfinedMainDispatcherRule()
  @get:Rule val composeTestRule = createComposeRule()

  private object Tags {
    const val TITLE = "general_title"
    const val ERROR = "general_error"
    const val EMPTY = "general_empty"
    const val LOADING = "general_loading"

    fun card(id: String) = "general_card_$id"

    fun panel(id: String) = "general_card_${id}_panel"

    fun item(id: String) = "general_item_$id"
  }

  // Fixture copy from DisplayMediaMessagePreview (preview-only, not string resources).
  private companion object {
    const val PREVIEW_EMPTY_MESSAGE = "There are no pictures yet."
    const val PREVIEW_ERROR_MESSAGE = "Failed to load the media."
  }

  // Existing strings are reused: the shared screen does not care which ones it gets
  private val config =
      SeeGeneralMediasConfig(
          titleRes = R.string.seeAudiosTitle,
          retryRes = R.string.seeAudiosRetry,
          emptyRes = R.string.seeAudiosEmpty,
          titleTag = Tags.TITLE,
          errorTag = Tags.ERROR,
          emptyTag = Tags.EMPTY,
          loadingTag = Tags.LOADING,
          cardTag = { id -> Tags.card(id) },
      )

  private val profile = UserProfile(uid = "patient", role = Role.PATIENT, person = Person())
  private val circle = CareCircle(id = "circle1")
  private val first = MediaItem.Audio(id = "a1")
  private val second = MediaItem.Audio(id = "a2")

  private val circleRepository = mockk<CareCircleRepository>()
  private val profileRepository = mockk<ProfileRepository>()
  private val activeCircleRepository = mockk<ActiveCircleRepository>()

  private val uiState =
      mutableStateOf<SeeGeneralMediasUIState<MediaItem.Audio>>(SeeGeneralMediasUIState.Loading)
  private var receivedCircle: CareCircle? = null

  /** Text of [id] in the current test language, with [args] for its placeholders. */
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  /** An empty state, seen by a patient (default) or by a caregiver. */
  private fun empty(isPatient: Boolean = true, errorMsgRes: Int? = null) =
      SeeGeneralMediasUIState.Empty(profile, circle, isPatient, errorMsgRes)

  /** A content state with the given [items], seen by a patient (default) or by a caregiver. */
  private fun content(
      vararg items: MediaItem.Audio,
      isPatient: Boolean = true,
      circle: CareCircle = this.circle,
      errorMsgRes: Int? = null,
  ) = SeeGeneralMediasUIState.Content(profile, circle, isPatient, items.toList(), errorMsgRes)

  // MediaCard's ViewModel is provided without its Firebase defaults
  private val mediaCardOwner =
      object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory =
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T =
                  MediaCardViewModel(profileRepository, circleRepository, activeCircleRepository)
                      as T
            }
      }

  /**
   * Displays [SeeGeneralMedias] with a test configuration and a simple text for each item, so that
   * the tests only check what the general screen itself shows.
   *
   * @param state the state the screen starts with; a test can change [uiState] afterwards to check
   *   that the screen follows it.
   * @param onRetry called when the Retry button of the blocking error is pressed.
   * @param onErrorDismissed called when the user closes the popup of the non-blocking error.
   * @param onBackClick called when the top navigation action is selected.
   * @param onTabSelected called when a bottom navigation tab is selected.
   * @param onPersonClick called with the id of a related person when its button is clicked.
   * @param titleRes string resource of the title, to check a title with a placeholder.
   * @param titleArgs format arguments of the title string, empty for a plain title.
   */
  private fun setContent(
      state: SeeGeneralMediasUIState<MediaItem.Audio> = SeeGeneralMediasUIState.Loading,
      onRetry: () -> Unit = {},
      onErrorDismissed: () -> Unit = {},
      onBackClick: () -> Unit = {},
      onTabSelected: (Tab) -> Unit = {},
      onPersonClick: (String) -> Unit = {},
      titleRes: Int = R.string.seeAudiosTitle,
      titleArgs: List<Any> = emptyList(),
  ) {
    uiState.value = state
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides mediaCardOwner) {
        AmberAppTheme(dynamicColor = false) {
          SeeGeneralMedias(
              uiState = uiState.value,
              config = config.copy(titleRes = titleRes),
              onRetry = onRetry,
              onErrorDismissed = onErrorDismissed,
              onBackClick = onBackClick,
              onTabSelected = onTabSelected,
              onPersonClick = onPersonClick,
              titleArgs = titleArgs,
          ) { item, itemCircle, modifier ->
            receivedCircle = itemCircle
            Text(text = "item ${item.id}", modifier = modifier.testTag(Tags.item(item.id)))
          }
        }
      }
    }
  }

  // ---------------------------------------------------------------------------------------------
  // Static parts
  // ---------------------------------------------------------------------------------------------

  @Test
  fun title_and_navigation_menus_are_displayed() {
    // The title and the bottom bar wait for the role: start from a state where it is known
    setContent(empty())

    composeTestRule
        .onNodeWithTag(Tags.TITLE)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.seeAudiosTitle))
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun title_includes_the_supplied_name() {
    // The title waits for the role: start from a state where it is known
    setContent(
        empty(),
        titleRes = R.string.patientHomeGreeting,
        titleArgs = listOf("Alice"),
    )

    composeTestRule
        .onNodeWithTag(Tags.TITLE)
        .assertTextEquals(string(R.string.patientHomeGreeting, "Alice"))
  }

  @Test
  @Config(qualifiers = "fr")
  fun title_includes_the_supplied_name_in_french() {
    setContent(
        empty(),
        titleRes = R.string.patientHomeGreeting,
        titleArgs = listOf("Alice"),
    )

    composeTestRule.onNodeWithTag(Tags.TITLE).assertTextEquals("Bonjour Alice\u00A0!")
  }

  @Test
  fun back_button_calls_onBackClick() {
    var clicked = false
    setContent(onBackClick = { clicked = true })

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertTrue(clicked)
  }

  @Test
  fun clicking_a_bottom_tab_calls_onTabSelected() {
    var selected: Tab? = null
    setContent(empty(), onTabSelected = { selected = it })

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()

    assertEquals(PatientTab.Home, selected)
  }

  // ---------------------------------------------------------------------------------------------
  // Title and bottom bar (depend on the role of the user)
  // ---------------------------------------------------------------------------------------------

  @Test
  fun title_and_bottom_bar_are_shown_only_when_the_role_is_known() {
    setContent()

    // The role is known once the profile is loaded (Empty, Content and, when it has the profile,
    // BlockingError): until then, the title and the bottom bar wait for it
    val statesAndVisibility: List<Pair<SeeGeneralMediasUIState<MediaItem.Audio>, Boolean>> =
        listOf(
            SeeGeneralMediasUIState.Loading to false,
            SeeGeneralMediasUIState.BlockingError(R.string.seeAudiosErrorLoadMedia) to false,
            SeeGeneralMediasUIState.BlockingError(
                R.string.seeAudiosErrorLoadMedia,
                isPatient = true,
            ) to true,
            SeeGeneralMediasUIState.BlockingError(
                R.string.seeAudiosErrorLoadMedia,
                isPatient = false,
            ) to true,
            empty(isPatient = true) to true,
            empty(isPatient = false) to true,
            content(first, isPatient = true) to true,
            content(first, isPatient = false) to true,
        )
    for ((state, isShown) in statesAndVisibility) {
      composeTestRule.runOnIdle { uiState.value = state }

      val title = composeTestRule.onNodeWithTag(Tags.TITLE)
      val bottomBar =
          composeTestRule.onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
      if (isShown) {
        title.assertIsDisplayed()
        bottomBar.assertIsDisplayed()
      } else {
        title.assertDoesNotExist()
        bottomBar.assertDoesNotExist()
      }
    }
  }

  @Test
  fun bottom_bar_shows_the_tabs_of_the_role_and_calls_onTabSelected() {
    val selected = mutableListOf<Tab>()
    setContent(onTabSelected = { selected.add(it) })

    // Patient: the bar has a Map tab and no Upload tab
    composeTestRule.runOnIdle { uiState.value = empty(isPatient = true) }
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()

    // Caregiver: the bar has an Upload tab and no Map tab
    composeTestRule.runOnIdle { uiState.value = empty(isPatient = false) }
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertIsDisplayed()
        .performClick()

    // Same with a content state
    composeTestRule.runOnIdle { uiState.value = content(first, isPatient = false) }
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertDoesNotExist()

    assertEquals(listOf<Tab>(PatientTab.Home, CaregiverTab.Upload), selected)
  }

  @Test
  fun bottom_bar_highlights_the_medias_tab_of_the_role() {
    setContent(empty(isPatient = true))
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.SeeMedias))
        .assertIsSelected()

    composeTestRule.runOnIdle { uiState.value = empty(isPatient = false) }
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertIsSelected()
  }

  // ---------------------------------------------------------------------------------------------
  // Loading
  // ---------------------------------------------------------------------------------------------

  @Test
  fun loading_shows_the_loader_and_nothing_else() {
    setContent(SeeGeneralMediasUIState.Loading)

    composeTestRule.onNodeWithTag(Tags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.EMPTY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  // ---------------------------------------------------------------------------------------------
  // Blocking error
  // ---------------------------------------------------------------------------------------------

  @Test
  fun blocking_error_shows_the_message_and_the_retry_button() {
    var retries = 0
    setContent(
        SeeGeneralMediasUIState.BlockingError(R.string.seeAudiosErrorLoadMedia),
        onRetry = { retries++ },
    )

    composeTestRule
        .onNodeWithTag(Tags.ERROR)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.seeAudiosErrorLoadMedia))
    composeTestRule.onNodeWithText(string(R.string.seeAudiosRetry)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.LOADING).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.EMPTY).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun blocking_error_of_a_caregiver_shows_the_caregiver_bar_and_retry_still_works() {
    var retries = 0
    val selected = mutableListOf<Tab>()
    setContent(
        SeeGeneralMediasUIState.BlockingError(R.string.seeAudiosErrorLoadMedia, isPatient = false),
        onRetry = { retries++ },
        onTabSelected = { selected.add(it) },
    )

    composeTestRule.onNodeWithTag(Tags.ERROR).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
        .assertIsDisplayed()
        .performClick()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
        .assertDoesNotExist()
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()

    assertEquals(listOf<Tab>(CaregiverTab.Upload), selected)
    assertEquals(1, retries)
  }

  // ---------------------------------------------------------------------------------------------
  // Empty
  // ---------------------------------------------------------------------------------------------

  @Test
  fun empty_shows_the_empty_message() {
    setContent(empty())

    composeTestRule
        .onNodeWithTag(Tags.EMPTY)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.seeAudiosEmpty))
    composeTestRule.onNodeWithTag(Tags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.card("a1")).assertDoesNotExist()
  }

  // ---------------------------------------------------------------------------------------------
  // Content
  // ---------------------------------------------------------------------------------------------

  @Test
  fun content_shows_each_item_followed_by_its_card() {
    setContent(content(first, second))

    composeTestRule.onNodeWithTag(Tags.item("a1")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.card("a1")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.item("a2")).assertExists()
    composeTestRule.onNodeWithTag(Tags.card("a2")).assertExists()
    composeTestRule.onNodeWithTag(Tags.EMPTY).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.LOADING).assertDoesNotExist()
  }

  @Test
  fun content_memory_panel_uses_gray_surfaceContainer_not_red() {
    var expectedPanel: Color = Color.Unspecified
    var expectedBorder: Color = Color.Unspecified
    uiState.value = content(first)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides mediaCardOwner) {
        AmberAppTheme(dynamicColor = false) {
          expectedPanel = MaterialTheme.colorScheme.surfaceContainer
          expectedBorder = MaterialTheme.colorScheme.onSurface
          SeeGeneralMedias(uiState = uiState.value, config = config) { item, _, modifier ->
            Text(text = "item ${item.id}", modifier = modifier.testTag(Tags.item(item.id)))
          }
        }
      }
    }

    val pixels = composeTestRule.onNodeWithTag(Tags.panel("a1")).captureToImage().toPixelMap()
    // Inside the black edge, past the border and before the media content.
    assertEquals(expectedPanel, pixels[8, pixels.height / 2])
    assertEquals(expectedBorder, pixels[1, pixels.height / 2])
  }

  @Test
  fun item_content_receives_the_care_circle_of_the_state() {
    setContent(content(first))

    composeTestRule.waitForIdle()

    assertEquals(circle, receivedCircle)
  }

  @Test
  fun content_updates_when_the_state_changes() {
    setContent(content(first, second))
    composeTestRule.onNodeWithTag(Tags.item("a1")).assertIsDisplayed()

    composeTestRule.runOnIdle { uiState.value = content(second) }
    composeTestRule.onNodeWithTag(Tags.item("a1")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.item("a2")).assertIsDisplayed()

    composeTestRule.runOnIdle { uiState.value = empty() }
    composeTestRule.onNodeWithTag(Tags.item("a2")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(Tags.EMPTY).assertIsDisplayed()
  }

  @Test
  fun clicking_a_related_person_in_a_card_calls_onPersonClick_with_its_id() {
    val circleWithPerson =
        CareCircle(id = "circle1", people = mapOf("p1" to Person(id = "p1", firstName = "Eva")))
    val audio = MediaItem.Audio(id = "a1", shownIds = listOf("p1"))
    // MediaCard's ViewModel loads the author, the active circle and the circle of the card
    coEvery { profileRepository.getProfile(any()) } returns Result.success(profile)
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle1")
    coEvery { circleRepository.getCircle("circle1") } returns Result.success(circleWithPerson)
    var clickedId: String? = null
    setContent(
        content(audio, circle = circleWithPerson),
        onPersonClick = { clickedId = it },
    )

    composeTestRule.clickRelatedPerson("a1")
    assertEquals("p1", clickedId)
  }

  // ---------------------------------------------------------------------------------------------
  // Non-blocking errors
  // ---------------------------------------------------------------------------------------------

  @Test
  fun no_popup_without_an_error() {
    setContent(content(first))

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun error_on_empty_is_shown_in_a_popup_without_hiding_the_screen() {
    var dismissed = 0
    setContent(
        empty(errorMsgRes = R.string.seeAudiosErrorLoadMedia),
        onErrorDismissed = { dismissed++ },
    )

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadMedia))
    composeTestRule.onNodeWithTag(Tags.EMPTY).assertIsDisplayed()
    composeTestRule.onNodeWithTag(Tags.ERROR).assertDoesNotExist()
    // Showing the popup is not enough to clear the error
    assertEquals(0, dismissed)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    assertEquals(1, dismissed)
  }

  @Test
  fun error_on_content_of_a_caregiver_is_shown_in_a_popup_and_keeps_the_items() {
    var dismissed = 0
    setContent(
        content(first, isPatient = false, errorMsgRes = R.string.seeAudiosErrorLoadMedia),
        onErrorDismissed = { dismissed++ },
    )

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadMedia))
    composeTestRule.onNodeWithTag(Tags.item("a1")).assertIsDisplayed()
    // The popup uses the style of the caregiver
    composeTestRule
        .onNode(hasParent(hasTestTag(PopupDialogForErrorsTestTags.DISMISS)), useUnmergedTree = true)
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    assertEquals(1, dismissed)

    // The popup disappears once the state no longer has the error
    composeTestRule.runOnIdle { uiState.value = content(first, isPatient = false) }
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun errors_of_several_cards_are_shown_in_a_single_popup_with_the_style_of_the_role() {
    // Both cards load at the same time, as after a restore while offline
    val gate = CompletableDeferred<Unit>()
    coEvery { profileRepository.getProfile(any()) } coAnswers
        {
          gate.await()
          Result.success(null)
        }
    setContent(content(first, second, isPatient = false))
    composeTestRule.onNodeWithTag(MediaCardTestTags.toggleButtonTextShow("a1")).performClick()
    composeTestRule.onNodeWithTag(MediaCardTestTags.toggleButtonTextShow("a2")).performClick()

    gate.complete(Unit)
    composeTestRule.waitForIdle()

    composeTestRule.onAllNodesWithTag(PopupDialogForErrorsTestTags.DIALOG).assertCountEquals(1)
    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.mediaCardErrorAuthorNotFound))
    composeTestRule
        .onNode(hasParent(hasTestTag(PopupDialogForErrorsTestTags.DISMISS)), useUnmergedTree = true)
        .assertWidthIsEqualTo(CAREGIVER_ICON_SIZE)

    // The second error was dropped: closing the popup leaves none
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  // ---------------------------------------------------------------------------------------------
  // Language
  // ---------------------------------------------------------------------------------------------

  @Test
  @Config(qualifiers = "fr")
  fun screen_is_shown_in_french() {
    setContent(empty())

    composeTestRule.onNodeWithTag(Tags.TITLE).assertTextEquals(string(R.string.seeAudiosTitle))
    composeTestRule.onNodeWithTag(Tags.EMPTY).assertTextEquals(string(R.string.seeAudiosEmpty))
  }

  @Test
  fun media_message_preview_shows_empty_and_error_messages() {
    // Renders DisplayMediaMessagePreview so Sonar covers the preview lines on new code.
    composeTestRule.setContent { DisplayMediaMessagePreview() }

    composeTestRule.onNodeWithText(PREVIEW_EMPTY_MESSAGE).assertIsDisplayed()
    composeTestRule.onNodeWithText(PREVIEW_ERROR_MESSAGE).assertIsDisplayed()
  }

  @Test
  fun default_callbacks_do_nothing_and_keep_the_screen_displayed() {
    uiState.value = content(first, errorMsgRes = R.string.seeAudiosErrorLoadMedia)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides mediaCardOwner) {
        AmberAppTheme(dynamicColor = false) {
          // Only the required parameters: every callback keeps its default value
          SeeGeneralMedias(uiState = uiState.value, config = config) { item, _, modifier ->
            Text(text = "item ${item.id}", modifier = modifier.testTag(Tags.item(item.id)))
          }
        }
      }
    }
    // Closing the popup calls the default onErrorDismissed
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    // The default callback does not clear the error, so the test does it to close the popup
    composeTestRule.runOnIdle { uiState.value = content(first) }

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()
    composeTestRule.runOnIdle {
      uiState.value =
          SeeGeneralMediasUIState.BlockingError(R.string.seeAudiosErrorLoadMedia, isPatient = true)
    }
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performClick()

    composeTestRule.onNodeWithTag(Tags.ERROR).assertIsDisplayed()
  }
}
