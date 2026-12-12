// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.seeMedias.audios

import com.github.se.amber.R
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.audio.AudioPlayer
import com.github.se.amber.data.media.audio.AudioState
import com.github.se.amber.data.media.audio.FakeAudioPlayer
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.media.audio.AudioPlaybackState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.File
import java.io.IOException
import java.net.ConnectException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioPlaybackControllerTest {
  private val mediaRepository = mockk<MediaRepository>()
  private val circle = CareCircle(id = "circle1")
  private val audio = MediaItem.Audio(id = "a1")
  private val secondAudio = MediaItem.Audio(id = "a2")
  private lateinit var audioPlayer: FakeAudioPlayer
  private lateinit var scope: CoroutineScope

  @Before
  fun setUp() {
    audioPlayer = FakeAudioPlayer()
    // Unconfined: coroutines run eagerly, so no need to advance a scheduler
    scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    scope.cancel()
  }

  private fun createController(
      player: AudioPlayer = audioPlayer,
      circleProvider: () -> CareCircle? = { circle },
  ) = AudioPlaybackController(player, mediaRepository, scope, circleProvider)

  @Test
  fun play_without_circle_does_nothing() {
    val controller = createController { null }

    controller.onPlayPause(audio)

    assertTrue(controller.playbackStates.value.isEmpty())
    assertTrue(audioPlayer.played.isEmpty())
    coVerify(exactly = 0) { mediaRepository.getFile(any(), any()) }
  }

  @Test
  fun first_play_downloads_and_plays_the_file() {
    val file = File("audio.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(file)
    val controller = createController()

    controller.onPlayPause(audio)

    assertEquals(listOf(file), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun play_pause_resume_and_restart_loaded_audio() {
    val file = File("audio.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(file)
    val controller = createController()

    controller.onPlayPause(audio)
    controller.onPlayPause(audio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Paused)
    controller.onPlayPause(audio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
    coVerify(exactly = 1) { mediaRepository.getFile(circle, audio) }

    audioPlayer.seekTo(2_000L)
    assertEquals(2_000L, controller.playbackStates.value[audio.id]?.positionMs)
    controller.onRestart(audio)
    assertEquals(0L, audioPlayer.state.value.positionMs)
    assertEquals(0L, controller.playbackStates.value[audio.id]?.positionMs)
  }

  @Test
  fun restart_does_nothing_when_audio_is_not_loaded() {
    val controller = createController()

    controller.onRestart(audio)

    assertTrue(controller.playbackStates.value.isEmpty())
    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun restarting_an_audio_that_is_not_the_active_one_does_nothing() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)
    audioPlayer.seekTo(2_000L)

    controller.onRestart(secondAudio)

    assertEquals(2_000L, audioPlayer.state.value.positionMs)
  }

  @Test
  fun card_stays_loading_until_file_arrives() {
    val pendingFile = CompletableDeferred<File>()
    val file = File("delayed.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()

    controller.onPlayPause(audio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Loading)
    assertTrue(audioPlayer.played.isEmpty())

    pendingFile.complete(file)
    assertEquals(listOf(file), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun download_failure_shows_error_and_can_be_retried() {
    val file = File("recovered.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } throws IOException("offline")
    val controller = createController()

    controller.onPlayPause(audio)
    // not a connection error, so it doesn't say the phone is offline
    assertEquals(
        AudioPlaybackState.Error(R.string.audioPlaybackError, durationMs = audio.durationMs),
        controller.playbackStates.value[audio.id],
    )
    assertTrue(audioPlayer.played.isEmpty())

    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(file)
    controller.onPlayPause(audio)
    assertEquals(listOf(file), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun download_failing_offline_says_the_phone_is_offline() {
    // what the file storage throws offline for a file that isn't on the phone
    coEvery { mediaRepository.getFile(circle, audio) } throws ConnectException("offline")
    val controller = createController()

    controller.onPlayPause(audio)
    assertEquals(
        AudioPlaybackState.Error(R.string.errorOffline, durationMs = audio.durationMs),
        controller.playbackStates.value[audio.id],
    )
    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun player_failure_shows_error_on_the_card() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("broken.m4a"))
    audioPlayer.playError = IOException("broken")
    val controller = createController()

    controller.onPlayPause(audio)

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Error)
  }

  @Test
  fun player_update_does_not_clear_playback_error() {
    val file = File("broken.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(file)
    audioPlayer.playError = IOException("broken")
    val controller = createController()
    controller.onPlayPause(audio)

    audioPlayer.state.value = AudioState(file = file)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Error)
    audioPlayer.state.value = AudioState()
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Error)
  }

  @Test
  fun switching_audio_plays_the_selected_file_and_resets_the_previous_card() {
    val firstFile = File("first.m4a")
    val secondFile = File("second.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(firstFile)
    coEvery { mediaRepository.getFile(circle, secondAudio) } returns Result.success(secondFile)
    val controller = createController()

    controller.onPlayPause(audio)
    controller.onPlayPause(secondAudio)

    assertEquals(listOf(firstFile, secondFile), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun failed_download_leaves_previous_audio_paused() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("first.m4a"))
    coEvery { mediaRepository.getFile(circle, secondAudio) } throws IOException("offline")
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onPlayPause(secondAudio)

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Paused)
    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Error)
  }

  @Test
  fun selecting_another_audio_cancels_the_pending_download() {
    val pendingFile = CompletableDeferred<File>()
    val secondFile = File("second.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    coEvery { mediaRepository.getFile(circle, secondAudio) } returns Result.success(secondFile)
    val controller = createController()

    controller.onPlayPause(audio)
    controller.onPlayPause(secondAudio)
    pendingFile.complete(File("stale.m4a"))

    assertEquals(listOf(secondFile), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun tapping_the_playing_audio_cancels_the_new_download() {
    val firstFile = File("first.m4a")
    val pendingFile = CompletableDeferred<File>()
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(firstFile)
    coEvery { mediaRepository.getFile(circle, secondAudio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)
    controller.onPlayPause(secondAudio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Paused)
    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Loading)

    controller.onPlayPause(audio)
    pendingFile.complete(File("second.m4a"))

    assertTrue(audioPlayer.state.value.isPlaying)
    assertEquals(firstFile, audioPlayer.state.value.file)
    assertEquals(listOf(firstFile), audioPlayer.played)
    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Idle)
  }

  @Test
  fun tapping_same_audio_during_download_uses_latest_request() {
    val firstDownload = CompletableDeferred<File>()
    val latestFile = File("latest.m4a")
    var downloads = 0
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(if (++downloads == 1) firstDownload.await() else latestFile)
        }
    val controller = createController()

    controller.onPlayPause(audio)
    controller.onPlayPause(audio)
    firstDownload.complete(File("stale.m4a"))

    assertEquals(2, downloads)
    assertEquals(listOf(latestFile), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun another_player_file_resets_active_card_and_restart_does_nothing() {
    val otherFile = File("other-screen.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    runBlocking { audioPlayer.play(File("other-screen.m4a")) }
    audioPlayer.seekTo(2_000L)

    controller.onRestart(audio)

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
    assertEquals(otherFile, audioPlayer.state.value.file)
    assertEquals(2_000L, audioPlayer.state.value.positionMs)
  }

  @Test
  fun player_unloading_file_while_playing_shows_error() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    audioPlayer.state.value = AudioState()

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Error)
  }

  @Test
  fun player_unloading_file_after_pause_returns_card_to_idle() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)
    controller.onPlayPause(audio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Paused)

    audioPlayer.state.value = AudioState()

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
  }

  @Test
  fun finished_audio_is_paused_at_the_start_and_can_resume() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)
    audioPlayer.seekTo(2_000L)

    audioPlayer.finish()

    assertEquals(
        AudioPlaybackState.Paused(positionMs = 0L, durationMs = audioPlayer.durationMs),
        controller.playbackStates.value[audio.id],
    )
    controller.onPlayPause(audio)
    assertTrue(audioPlayer.state.value.isPlaying)
    coVerify(exactly = 1) { mediaRepository.getFile(circle, audio) }
  }

  @Test
  fun removing_the_active_audio_stops_its_file() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(emptyList())

    assertNull(audioPlayer.state.value.file)
  }

  @Test
  fun removing_another_audio_keeps_the_active_file_playing() {
    val file = File("audio.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(file)
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(listOf(audio))

    assertEquals(file, audioPlayer.state.value.file)
    assertTrue(audioPlayer.state.value.isPlaying)
  }

  @Test
  fun removing_the_downloading_audio_cancels_its_download() {
    val pendingFile = CompletableDeferred<File>()
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(emptyList())
    pendingFile.complete(File("late.m4a"))

    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun release_stops_the_loaded_audio() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    controller.release()

    assertNull(audioPlayer.state.value.file)
  }

  @Test
  fun release_cancels_pending_download() {
    val pendingFile = CompletableDeferred<File>()
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)

    controller.release()
    pendingFile.complete(File("late.m4a"))

    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun release_before_playback_keeps_other_audio_playing() {
    val otherFile = File("other-screen.m4a")
    runBlocking { audioPlayer.play(otherFile) }
    val controller = createController()

    controller.release()

    assertEquals(otherFile, audioPlayer.state.value.file)
    assertTrue(audioPlayer.state.value.isPlaying)
  }

  @Test
  fun list_still_containing_the_downloading_audio_keeps_its_download() {
    val pendingFile = CompletableDeferred<File>()
    val file = File("audio.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(listOf(audio))
    pendingFile.complete(file)

    assertEquals(listOf(file), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun list_without_the_downloading_audio_cancels_its_download() {
    val pendingFile = CompletableDeferred<File>()
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(listOf(secondAudio))
    pendingFile.complete(File("late.m4a"))

    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun list_without_the_active_audio_stops_its_file() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(listOf(secondAudio))

    assertNull(audioPlayer.state.value.file)
  }

  @Test
  fun list_change_without_any_playback_does_nothing() {
    val controller = createController()

    controller.onItemsChanged(listOf(audio))

    assertTrue(controller.playbackStates.value.isEmpty())
    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun tapping_an_audio_after_another_screen_took_the_player_loads_it_again() {
    val file = File("audio.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(file)
    val controller = createController()
    controller.onPlayPause(audio)
    runBlocking { audioPlayer.play(File("other-screen.m4a")) }

    controller.onPlayPause(audio)

    coVerify(exactly = 2) { mediaRepository.getFile(circle, audio) }
    assertEquals(file, audioPlayer.state.value.file)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun switching_from_a_paused_audio_plays_the_new_one() {
    val firstFile = File("first.m4a")
    val secondFile = File("second.m4a")
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(firstFile)
    coEvery { mediaRepository.getFile(circle, secondAudio) } returns Result.success(secondFile)
    val controller = createController()
    controller.onPlayPause(audio)
    controller.onPlayPause(audio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Paused)

    controller.onPlayPause(secondAudio)

    assertEquals(listOf(firstFile, secondFile), audioPlayer.played)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun playback_error_is_cleared_when_another_file_takes_the_player() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("broken.m4a"))
    audioPlayer.playError = IOException("broken")
    val controller = createController()
    controller.onPlayPause(audio)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Error)

    audioPlayer.state.value = AudioState(file = File("other.m4a"))

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
  }

  // ---------------------------------------------------------------------------------------------
  // Audios removed from the list
  // ---------------------------------------------------------------------------------------------

  /** The download of [item] never finishes. */
  private fun downloadNeverEnds(item: MediaItem.Audio) {
    coEvery { mediaRepository.getFile(circle, item) } coAnswers
        {
          Result.success(awaitCancellation())
        }
  }

  /** [audio] is playing, then [secondAudio] downloads until [pendingFile] completes. */
  private fun playFirstThenDownloadSecond(
      pendingFile: CompletableDeferred<File>
  ): AudioPlaybackController {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("first.m4a"))
    coEvery { mediaRepository.getFile(circle, secondAudio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)
    controller.onPlayPause(secondAudio)
    return controller
  }

  @Test
  fun removing_the_downloading_audio_sets_its_card_back_to_idle() {
    downloadNeverEnds(audio)
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(emptyList())

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
  }

  @Test
  fun removing_the_downloading_audio_keeps_its_duration() {
    val longAudio = MediaItem.Audio(id = "a3", durationMs = 3_000L)
    downloadNeverEnds(longAudio)
    val controller = createController()
    controller.onPlayPause(longAudio)

    controller.onItemsChanged(emptyList())

    assertEquals(3_000L, controller.playbackStates.value[longAudio.id]?.durationMs)
  }

  @Test
  fun removing_the_paused_audio_keeps_the_download_of_another_audio() {
    val pendingFile = CompletableDeferred<File>()
    val secondFile = File("second.m4a")
    val controller = playFirstThenDownloadSecond(pendingFile)

    controller.onItemsChanged(listOf(secondAudio))
    pendingFile.complete(secondFile)

    assertEquals(secondFile, audioPlayer.state.value.file)
  }

  @Test
  fun audio_downloaded_after_the_paused_one_is_removed_shows_as_playing() {
    val pendingFile = CompletableDeferred<File>()
    val controller = playFirstThenDownloadSecond(pendingFile)

    controller.onItemsChanged(listOf(secondAudio))
    pendingFile.complete(File("second.m4a"))

    assertTrue(controller.playbackStates.value[secondAudio.id] is AudioPlaybackState.Playing)
  }

  @Test
  fun download_finishing_after_the_paused_audio_is_removed_does_not_bring_its_card_back() {
    val pendingFile = CompletableDeferred<File>()
    val controller = playFirstThenDownloadSecond(pendingFile)

    controller.onItemsChanged(listOf(secondAudio))
    pendingFile.complete(File("second.m4a"))

    assertNull(controller.playbackStates.value[audio.id])
  }

  @Test
  fun removing_the_playing_audio_removes_its_card_state() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onItemsChanged(emptyList())

    assertNull(controller.playbackStates.value[audio.id])
  }

  @Test
  fun removed_audio_is_downloaded_again_when_it_comes_back() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)
    controller.onItemsChanged(emptyList())

    controller.onItemsChanged(listOf(audio))
    controller.onPlayPause(audio)

    coVerify(exactly = 2) { mediaRepository.getFile(circle, audio) }
  }

  // ---------------------------------------------------------------------------------------------
  // Screen hidden
  // ---------------------------------------------------------------------------------------------

  @Test
  fun hiding_the_screen_pauses_the_playing_audio() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onScreenHidden()

    assertFalse(audioPlayer.state.value.isPlaying)
  }

  @Test
  fun hiding_the_screen_shows_the_audio_as_paused() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onScreenHidden()

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Paused)
  }

  @Test
  fun audio_paused_by_hiding_the_screen_resumes_without_a_new_download() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)
    controller.onScreenHidden()

    controller.onPlayPause(audio)

    coVerify(exactly = 1) { mediaRepository.getFile(circle, audio) }
  }

  @Test
  fun hiding_the_screen_cancels_the_pending_download() {
    val pendingFile = CompletableDeferred<File>()
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(pendingFile.await())
        }
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onScreenHidden()
    pendingFile.complete(File("late.m4a"))

    assertTrue(audioPlayer.played.isEmpty())
  }

  @Test
  fun hiding_the_screen_sets_the_downloading_card_back_to_idle() {
    downloadNeverEnds(audio)
    val controller = createController()
    controller.onPlayPause(audio)

    controller.onScreenHidden()

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
  }

  @Test
  fun hiding_the_screen_before_playback_keeps_other_audio_playing() {
    runBlocking { audioPlayer.play(File("other-screen.m4a")) }
    val controller = createController()

    controller.onScreenHidden()

    assertTrue(audioPlayer.state.value.isPlaying)
  }

  @Test
  fun hiding_the_screen_after_another_screen_took_the_player_keeps_it_playing() {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController()
    controller.onPlayPause(audio)
    runBlocking { audioPlayer.play(File("other-screen.m4a")) }

    controller.onScreenHidden()

    assertTrue(audioPlayer.state.value.isPlaying)
  }

  // ---------------------------------------------------------------------------------------------
  // Cancelled while the player starts the file
  // ---------------------------------------------------------------------------------------------

  /** Lets [playerStartingLate] start the file. */
  private val started = CompletableDeferred<Unit>()

  /**
   * A player that starts the file once [started] completes, even if the job was cancelled
   * meanwhile, and only then notices the cancel, as the real player can. The controller sees the
   * file playing before the cancel is noticed.
   */
  private fun playerStartingLate(): AudioPlayer =
      object : AudioPlayer by audioPlayer {
        override suspend fun play(file: File) {
          withContext(NonCancellable) {
            started.await()
            audioPlayer.play(file)
            // Lets the controller read the new state first, so the card shows Playing
            yield()
          }
          currentCoroutineContext().ensureActive()
        }
      }

  /** [audio] is downloaded, and [playerStartingLate] has not started its file yet. */
  private fun controllerStartingTheAudio(): AudioPlaybackController {
    coEvery { mediaRepository.getFile(circle, audio) } returns Result.success(File("audio.m4a"))
    val controller = createController(playerStartingLate())
    controller.onPlayPause(audio)
    return controller
  }

  @Test
  fun hiding_screen_while_player_starts_the_file_stops_it_and_shows_the_card_as_idle() {
    val controller = controllerStartingTheAudio()

    controller.onScreenHidden()
    started.complete(Unit)

    assertNull(audioPlayer.state.value.file)
    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Idle)
  }

  @Test
  fun removing_audio_while_player_starts_its_file_stops_it_and_does_not_bring_its_card_back() {
    val controller = controllerStartingTheAudio()

    controller.onItemsChanged(emptyList())
    started.complete(Unit)

    assertNull(audioPlayer.state.value.file)
    assertNull(controller.playbackStates.value[audio.id])
  }

  @Test
  fun tapping_the_audio_again_while_the_player_starts_it_keeps_the_new_download_loading() {
    var downloads = 0
    coEvery { mediaRepository.getFile(circle, audio) } coAnswers
        {
          Result.success(if (++downloads == 1) File("audio.m4a") else awaitCancellation())
        }
    val controller = createController(playerStartingLate())
    controller.onPlayPause(audio)

    controller.onPlayPause(audio)
    started.complete(Unit)

    assertTrue(controller.playbackStates.value[audio.id] is AudioPlaybackState.Loading)
  }
}
