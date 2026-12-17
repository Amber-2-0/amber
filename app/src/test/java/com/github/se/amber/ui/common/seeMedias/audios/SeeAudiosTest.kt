// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.common.seeMedias.audios

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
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
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasUIState
import com.github.se.amber.ui.media.MediaCardTestTags
import com.github.se.amber.ui.media.MediaCardViewModel
import com.github.se.amber.ui.media.UnconfinedMainDispatcherRule
import com.github.se.amber.ui.media.audio.AudioPlaybackState
import com.github.se.amber.ui.media.audio.AudioPlaybackTestTags
import com.github.se.amber.ui.media.clickRelatedPerson
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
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
class SeeAudiosScreenTest {
  @get:Rule val mainDispatcherRule = UnconfinedMainDispatcherRule()
  @get:Rule val composeTestRule = createComposeRule()

  private val activeCircleRepository =
      mockk<ActiveCircleRepository> {
        every { activeCircleId(any(), any()) } returns flowOf("circle1")
      }
  private val profileRepository = mockk<ProfileRepository>()
  private val circleRepository = mockk<CareCircleRepository>()

  private val profile = UserProfile(uid = "patient", role = Role.PATIENT, person = Person())
  private val circle = CareCircle(id = "circle1")

  /** Text of [id] in the current test language, with [args] for its placeholders. */
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  /** An empty state, seen by a patient. */
  private fun empty(errorMsgRes: Int? = null) =
      SeeGeneralMediasUIState.Empty(profile, circle, isPatient = true, errorMsgRes = errorMsgRes)

  /** A content state with the given [items], seen by a patient. */
  private fun content(
      vararg items: MediaItem.Audio,
      circle: CareCircle = this.circle,
      errorMsgRes: Int? = null,
  ) =
      SeeGeneralMediasUIState.Content(
          profile,
          circle,
          isPatient = true,
          items = items.toList(),
          errorMsgRes = errorMsgRes,
      )

  // Like SeePicturesTest, provide MediaCard's ViewModel without its Firebase defaults.
  private fun testOwner(audioViewModel: SeeAudiosViewModel): ViewModelStoreOwner =
      object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory =
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T =
                  when (modelClass) {
                    SeeAudiosViewModel::class.java -> audioViewModel as T
                    MediaCardViewModel::class.java ->
                        MediaCardViewModel(
                            profileRepository,
                            circleRepository,
                            activeCircleRepository,
                        )
                            as T
                    else -> error("Unexpected ViewModel: $modelClass")
                  }
            }
      }

  private fun setContent(
      onBackClick: () -> Unit = {},
      onTabSelected: (Tab) -> Unit = {},
      onPersonClick: (String) -> Unit = {},
      state: SeeGeneralMediasUIState<MediaItem.Audio> = empty(),
      uiState: MutableStateFlow<SeeGeneralMediasUIState<MediaItem.Audio>> = MutableStateFlow(state),
      playbackStates: MutableStateFlow<Map<String, AudioPlaybackState>> =
          MutableStateFlow(emptyMap()),
      container: @Composable (screen: @Composable () -> Unit) -> Unit = { it() },
  ): SeeAudiosViewModel {
    val viewModel = mockk<SeeAudiosViewModel>(relaxed = true)
    every { viewModel.uiState } returns uiState
    every { viewModel.playbackStates } returns playbackStates
    composeTestRule.setContent {
      container {
        CompositionLocalProvider(LocalViewModelStoreOwner provides testOwner(viewModel)) {
          AmberAppTheme(dynamicColor = false) {
            SeeAudiosScreen(
                audioViewModel = viewModel,
                onBackClick = onBackClick,
                onTabSelected = onTabSelected,
                onPersonClick = onPersonClick,
            )
          }
        }
      }
    }
    return viewModel
  }

  @Test
  fun playback_state_updates_the_card_and_retry_calls_view_model() {
    val audio = MediaItem.Audio(id = "a1")
    val playbackStates =
        MutableStateFlow<Map<String, AudioPlaybackState>>(
            mapOf(audio.id to AudioPlaybackState.Playing(2_000L, 5_000L))
        )
    val viewModel = setContent(state = content(audio), playbackStates = playbackStates)

    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.TIME).assertTextEquals("0:02 / 0:05")
    composeTestRule.runOnIdle {
      playbackStates.value = mapOf(audio.id to AudioPlaybackState.Error())
    }
    composeTestRule
        .onNodeWithTag(AudioPlaybackTestTags.ERROR)
        .assertTextEquals(string(R.string.audioPlaybackError))
    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.RETRY).performClick()
    verify { viewModel.onPlayPause(audio) }
  }

  @Test
  fun content_shows_audio_and_card_and_calls_controls() {
    val audio = MediaItem.Audio(id = "a1")
    val viewModel = setContent(state = content(audio))

    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("a1")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audioCard("a1")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.PLAY_PAUSE).performClick()
    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.RESTART).performClick()
    verify(exactly = 1) { viewModel.onPlayPause(audio) }
    verify(exactly = 1) { viewModel.onRestart(audio) }
  }

  @Test
  fun content_updates_when_audios_are_removed() {
    val audio = MediaItem.Audio(id = "a1")
    val secondAudio = MediaItem.Audio(id = "a2")
    val uiState =
        MutableStateFlow<SeeGeneralMediasUIState<MediaItem.Audio>>(content(audio, secondAudio))
    setContent(uiState = uiState)
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("a1")).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("a2")).assertIsDisplayed()

    composeTestRule.runOnIdle { uiState.value = content(secondAudio) }
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("a1")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("a2")).assertIsDisplayed()

    composeTestRule.runOnIdle { uiState.value = empty() }
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("a2")).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS).assertIsDisplayed()
  }

  @Test
  fun opening_another_screen_calls_onScreenHidden_once() {
    lateinit var navController: NavHostController
    val viewModel =
        setContent(
            container = { screen ->
              navController = rememberNavController()
              NavHost(navController, startDestination = "screen") {
                composable("screen") { screen() }
                composable("other") {}
              }
            }
        )
    verify(exactly = 0) { viewModel.onScreenHidden() }

    // The activity stays resumed: only the back stack entry of this screen stops
    composeTestRule.runOnIdle { navController.navigate("other") }
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.onScreenHidden() }

    composeTestRule.runOnIdle { navController.popBackStack() }
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.onScreenHidden() }
  }

  @Test
  fun empty_state_shows_the_audio_message() {
    setContent()

    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.seeAudiosEmpty))
  }

  @Test
  fun loading_hides_messages_and_audio_controls() {
    setContent(state = SeeGeneralMediasUIState.Loading)

    composeTestRule.onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.CARD).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.LOADING).assertIsDisplayed()
    // The title and the bottom bar wait for the role of the user
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.TITLE).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertDoesNotExist()
  }

  @Test
  fun blocking_error_shows_message_and_retry_calls_view_model() {
    val viewModel =
        setContent(state = SeeGeneralMediasUIState.BlockingError(R.string.seeAudiosErrorLoadMedia))

    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.ERROR)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadMedia))
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS).assertDoesNotExist()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performClick()
    verify(exactly = 1) { viewModel.retry() }
  }

  @Test
  fun empty_and_content_errors_show_popup_without_hiding_the_screen_and_closing_it_clears_the_error() {
    val uiState =
        MutableStateFlow<SeeGeneralMediasUIState<MediaItem.Audio>>(
            empty(errorMsgRes = R.string.seeAudiosErrorLoadMedia)
        )
    val viewModel = setContent(uiState = uiState)

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadMedia))
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    verify(exactly = 1) { viewModel.clearErrorMsg() }

    // The mock does not clear the error: do it here, then check the content state
    val audio = MediaItem.Audio(id = "a1")
    composeTestRule.runOnIdle { uiState.value = empty() }
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    composeTestRule.runOnIdle {
      uiState.value = content(audio, errorMsgRes = R.string.seeAudiosErrorLoadMedia)
    }

    composeTestRule
        .onNodeWithTag(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadMedia))
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio(audio.id)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()
    verify(exactly = 2) { viewModel.clearErrorMsg() }
  }

  @Test
  fun title_and_navigation_menus_are_displayed() {
    setContent()

    composeTestRule.onNodeWithTag(SeeAudiosTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.TOP_NAVIGATION_MENU).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.BOTTOM_NAVIGATION_MENU)
        .assertIsDisplayed()
  }

  @Test
  fun back_button_calls_onBackClick() {
    var clicked = false
    setContent(onBackClick = { clicked = true })

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()

    assertTrue(clicked)
  }

  @Test
  fun bottom_tab_calls_onTabSelected() {
    var selected: Tab? = null
    setContent(onTabSelected = { selected = it })

    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()

    assertEquals(PatientTab.Home, selected)
  }

  @Test
  fun clicking_a_related_person_calls_onPersonClick_with_its_id() {
    val circleWithPerson =
        CareCircle(id = "circle1", people = mapOf("p1" to Person(id = "p1", firstName = "Eva")))
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    coEvery { profileRepository.getProfile(any()) } returns Result.success(profile)
    coEvery { circleRepository.getCircle("circle1") } returns Result.success(circleWithPerson)
    val audio = MediaItem.Audio(id = "a1", shownIds = listOf("p1"))
    var clickedId: String? = null
    setContent(
        state = content(audio, circle = circleWithPerson),
        onPersonClick = { clickedId = it },
    )

    composeTestRule.clickRelatedPerson("a1")

    assertEquals("p1", clickedId)
  }

  @Test
  fun preview_displays_the_empty_message() {
    val viewModel = mockk<SeeAudiosViewModel>(relaxed = true)
    every { viewModel.uiState } returns MutableStateFlow(empty())
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides testOwner(viewModel)) {
        SeeAudiosScreenPreview()
      }
    }

    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.seeAudiosEmpty))
    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.CARD).assertDoesNotExist()
  }

  @Test
  fun loading_error_and_content_previews_show_their_states() {
    var preview by mutableIntStateOf(0)
    composeTestRule.setContent {
      when (preview) {
        0 -> SeeAudiosLoadingPreview()
        1 -> SeeAudiosErrorPreview()
        else -> SeeAudiosContentPreview()
      }
    }

    // The title waits for the role of the user, so it is not there while loading
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.TITLE).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.LOADING).assertIsDisplayed()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("sample1")).assertDoesNotExist()

    composeTestRule.runOnIdle { preview = 1 }
    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.ERROR)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadProfile))
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.LOADING).assertDoesNotExist()

    composeTestRule.runOnIdle { preview = 2 }
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("sample1")).assertExists()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audio("sample2")).assertExists()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audioCard("sample1")).assertExists()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.audioCard("sample2")).assertExists()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeAudiosTestTags.TITLE).assertIsDisplayed()
  }

  @Test
  fun content_preview_expands_sample_card_with_people() {
    composeTestRule.setContent { SeeAudiosContentPreview() }

    composeTestRule.onNodeWithTag(MediaCardTestTags.toggleButtonTextShow("sample1")).performClick()

    composeTestRule
        .onNodeWithTag(MediaCardTestTags.description("sample1"))
        .assertTextEquals("I have the best gossip...")
    composeTestRule
        .onNodeWithTag(MediaCardTestTags.relatedItem("sample1", 0))
        .assertTextEquals("Evangeline")
  }

  @Test
  fun content_preview_resolves_second_cards_author_and_related_person() {
    composeTestRule.setContent { SeeAudiosContentPreview() }

    // The second memory starts below the first one's card: it is scrolled to before the click
    composeTestRule
        .onNodeWithTag(MediaCardTestTags.toggleButtonTextShow("sample2"))
        .performScrollTo()
        .performClick()

    composeTestRule
        .onNodeWithTag(MediaCardTestTags.addedBy("sample2"))
        .assertTextEquals(string(R.string.mediaCardAddedBy, "Circee"))
    composeTestRule
        .onNodeWithTag(MediaCardTestTags.relatedItem("sample2", 0))
        .assertTextEquals("Evangeline")
  }

  @Test
  fun content_preview_play_failure_shows_a_recoverable_error() {
    composeTestRule.setContent { SeeAudiosContentPreview() }

    composeTestRule.onAllNodesWithTag(AudioPlaybackTestTags.PLAY_PAUSE)[0].performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(AudioPlaybackTestTags.ERROR)
        .assertTextEquals(string(R.string.audioPlaybackError))
    composeTestRule.onNodeWithTag(AudioPlaybackTestTags.RETRY).assertIsDisplayed()
  }

  @Test
  fun error_preview_retry_keeps_blocking_error_visible() {
    composeTestRule.setContent { SeeAudiosErrorPreview() }

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performClick()

    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.ERROR)
        .assertTextEquals(string(R.string.seeAudiosErrorLoadProfile))
  }

  @Test
  fun content_preview_second_card_can_expand_and_collapse() {
    composeTestRule.setContent { SeeAudiosContentPreview() }

    composeTestRule
        .onNodeWithTag(MediaCardTestTags.toggleButtonTextShow("sample2"))
        .performScrollTo()
        .performClick()
    composeTestRule
        .onNodeWithTag(MediaCardTestTags.description("sample2"))
        .assertTextEquals("I saw otters at the zoo today!")

    composeTestRule
        .onNodeWithTag(MediaCardTestTags.toggleButtonTextHide("sample2"))
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(MediaCardTestTags.description("sample2")).assertDoesNotExist()
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench() {
    setContent()

    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.TITLE)
        .assertTextEquals(string(R.string.seeAudiosTitle))
    composeTestRule
        .onNodeWithTag(SeeAudiosTestTags.NO_AUDIOS)
        .assertTextEquals(string(R.string.seeAudiosEmpty))
  }
}
