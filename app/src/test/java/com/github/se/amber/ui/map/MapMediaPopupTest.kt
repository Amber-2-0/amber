// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex.

package com.github.se.amber.ui.map

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.image.FakePictureRepository
import com.github.se.amber.data.media.image.MediaPictureFetcher
import com.github.se.amber.data.media.image.MediaPictureKeyer
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.MediaMarker
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.media.TextStoryTestTags
import com.github.se.amber.ui.media.audio.AudioPlaybackState
import com.github.se.amber.ui.media.audio.AudioPlaybackTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Exercises the map popup with local media and card dependencies, never live storage. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MapMediaPopupTest {
  @get:Rule val composeRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val circle = CareCircle(id = "circle", storageBucket = "bucket")
  private val cardOwner =
      object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory =
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T =
                  mediaCardViewModelForTest() as T
            }
      }

  /** Builds each card with local repository mocks instead of the app's Firebase providers. */
  private fun mediaCardViewModelForTest() =
      com.github.se.amber.ui.media.MediaCardViewModel(
          mockk<ProfileRepository>(relaxed = true),
          mockk<CareCircleRepository>(relaxed = true),
          mockk<ActiveCircleRepository>(relaxed = true),
      )

  /**
   * Composes one popup with local card dependencies.
   *
   * @param marker place and media shown in the popup.
   * @param playbackStates audio state to render, keyed by media ID.
   * @param onPlayPause records a play, pause, or retry tap in tests that supply it.
   * @param onRestart records a restart tap in tests that supply it.
   * @param onDismiss records popup dismissal in tests that supply it.
   */
  private fun show(
      marker: MediaMarker,
      playbackStates: Map<String, AudioPlaybackState> = emptyMap(),
      onPlayPause: (MediaItem.Audio) -> Unit = {},
      onRestart: (MediaItem.Audio) -> Unit = {},
      onDismiss: () -> Unit = {},
  ) {
    composeRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides cardOwner) {
        AmberAppTheme(dynamicColor = false) {
          MapMediaPopup(marker, circle, playbackStates, onPlayPause, onRestart, onDismiss)
        }
      }
    }
  }

  @After
  fun tearDown() {
    SingletonImageLoader.reset()
    cardOwner.viewModelStore.clear()
  }

  @Test
  fun mixedMediaKeepTheirCardsAndTallPictureScrollsToLastMemory() {
    val fakePictures = FakePictureRepository()
    SingletonImageLoader.setUnsafe(
        ImageLoader.Builder(context)
            .components {
              add(MediaPictureKeyer())
              add(MediaPictureFetcher.Factory { fakePictures })
            }
            .build()
    )
    val picture = MediaItem.Picture(id = "photo", width = 100, height = 1000)
    val audio = MediaItem.Audio(id = "voice", durationMs = 1000)
    val text = MediaItem.Text(id = "story", title = "A memory", text = "The story body")
    var dismissed = false
    show(
        MediaMarker("place", 46.52, 6.63, "Lausanne", listOf(picture, audio, text)),
        onDismiss = { dismissed = true },
    )

    composeRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertTextEquals("Lausanne")
    listOf(picture.id, audio.id, text.id).forEach { id ->
      composeRule.onNodeWithTag(MapMediaPopupTestTags.media(id)).assertExists()
      composeRule.onNodeWithTag(MapMediaPopupTestTags.card(id)).assertExists()
    }
    composeRule
        .onNodeWithTag(MapMediaPopupTestTags.card(text.id))
        .performScrollTo()
        .assertIsDisplayed()
    composeRule.onNodeWithTag(TextStoryTestTags.title(text.id)).assertTextEquals(text.title)
    composeRule
        .onNodeWithTag(TextStoryTestTags.body(text.id))
        .assertTextEquals(text.text)
        .assertIsDisplayed()
    composeRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertIsDisplayed()
    composeRule
        .onNodeWithContentDescription(context.getString(R.string.popupDialogClose))
        .assertIsDisplayed()
        .performClick()
    assertEquals(true, dismissed)
  }

  @Test
  fun unnamedPlaceUsesCoordinatesAndAudioActionsReachTheSelectedItem() {
    val audio = MediaItem.Audio(id = "voice", durationMs = 1000)
    val paused = mutableStateOf(false)
    var played: MediaItem.Audio? = null
    var restarted: MediaItem.Audio? = null
    var dismissed = false
    composeRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides cardOwner) {
        AmberAppTheme(dynamicColor = false) {
          MapMediaPopup(
              marker = MediaMarker("place", 46.52, 6.63, "", listOf(audio)),
              circle = circle,
              playbackStates =
                  if (paused.value)
                      mapOf(audio.id to AudioPlaybackState.Paused(0, audio.durationMs))
                  else emptyMap(),
              onPlayPause = { played = it },
              onRestart = { restarted = it },
              onDismiss = { dismissed = true },
          )
        }
      }
    }

    composeRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertTextEquals("46.5200, 6.6300")
    composeRule.onNodeWithTag(AudioPlaybackTestTags.PLAY_PAUSE).performClick()
    assertEquals(audio, played)
    paused.value = true
    composeRule.onNodeWithTag(AudioPlaybackTestTags.RESTART).performClick()
    assertEquals(audio, restarted)
    composeRule
        .onNodeWithContentDescription(context.getString(R.string.popupDialogClose))
        .performClick()
    assertEquals(true, dismissed)
  }

  @Test
  fun textWithoutTitleStillShowsItsBody() {
    val text = MediaItem.Text(id = "story", text = "Body only")
    show(MediaMarker("place", 46.52, 6.63, null, listOf(text)))
    composeRule.onNodeWithTag(TextStoryTestTags.title(text.id)).assertDoesNotExist()
    composeRule.onNodeWithTag(TextStoryTestTags.body(text.id)).assertTextEquals(text.text)
    composeRule.onNodeWithTag(MapMediaPopupTestTags.card(text.id)).assertExists()
  }

  @Test
  fun defaultArgumentsShowAnEmptyPopupWithCoordinateFallback() {
    composeRule.setContent { AmberAppTheme(dynamicColor = false) { MapMediaPopup() } }

    composeRule.onNodeWithTag(MapMediaPopupTestTags.DIALOG).assertIsDisplayed()
    composeRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertTextEquals("0.0000, 0.0000")
  }
}
