// Written by MeiliV, with assistance from OpenAI Codex.
// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.seeMedias.audios

import android.util.Log
import com.github.se.amber.R
import com.github.se.amber.data.connectivity.causedByConnection
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.audio.AudioPlayer
import com.github.se.amber.data.media.audio.AudioState
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.media.audio.AudioPlaybackState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Audio playback logic shared by every screen that displays audios. Downloads an audio on first
 * play, pauses or resumes it, and exposes the [AudioPlaybackState] of each audio card, without
 * touching the state of the list.
 *
 * Only one audio is active at a time: starting another one pauses the previous one. An audio that
 * can't be downloaded because the phone is offline says so, rather than only that it couldn't play.
 *
 * @param audioPlayer plays audio and reports playback progress.
 * @param mediaRepository downloads the audio files.
 * @param scope scope of the owner (the `viewModelScope` of the ViewModel), used for the download
 *   and for observing the player.
 * @param circleProvider the care circle currently displayed, or null if it is not loaded yet.
 *   Evaluated at each play, so the owner can read it from its own UI state.
 */
class AudioPlaybackController(
    private val audioPlayer: AudioPlayer,
    private val mediaRepository: MediaRepository,
    private val scope: CoroutineScope,
    private val circleProvider: () -> CareCircle?,
) {
  private val _playbackStates = MutableStateFlow<Map<String, AudioPlaybackState>>(emptyMap())

  /** Playback state of each audio, by media ID. An audio absent from the map is idle. */
  val playbackStates: StateFlow<Map<String, AudioPlaybackState>> = _playbackStates.asStateFlow()

  // An empty job until the first download, so there is always one to cancel
  private var playbackJob: Job = Job()
  private var active: ActiveAudio? = null
  private var loadingAudioId: String? = null

  /**
   * The audio whose file this controller loaded last. The ID and the file are set and cleared
   * together.
   *
   * @property id media ID of the audio.
   * @property file the downloaded file given to the player.
   */
  private class ActiveAudio(val id: String, val file: File)

  init {
    scope.launch { audioPlayer.state.collect(::updatePlaybackState) }
  }

  /**
   * Forgets the audios that are no longer in the list:
   * - the download of an audio that left the list is canceled, and its card goes back to Idle,
   *   keeping its duration;
   * - the active audio that left the list is stopped (only if the player still has its file loaded)
   *   and its card state is removed. The download of another audio keeps going.
   *
   * @param items the new list of audios displayed.
   */
  fun onItemsChanged(items: List<MediaItem.Audio>) {
    if (loadingAudioId != null && items.none { it.id == loadingAudioId }) {
      cancelDownload()
    }
    val removed = active
    if (removed != null && items.none { it.id == removed.id }) {
      // Cleared before stopping, so the player update is not applied to the removed card
      active = null
      _playbackStates.value -= removed.id
      audioPlayer.stop(removed.file)
    }
  }

  /**
   * Downloads [audio] on first play, then pauses or resumes its loaded file. Download and play
   * failures show an error on that audio card. Does nothing if the care circle is not loaded.
   *
   * @param audio the memory whose playback button was pressed.
   */
  fun onPlayPause(audio: MediaItem.Audio) {
    val circle = circleProvider() ?: return
    val playerState = audioPlayer.state.value
    val current = active

    // Audio already loaded
    if (current != null && current.id == audio.id && playerState.file == current.file) {
      // If an audio is downloading when this method is called, the download is canceled
      loadingAudioId
          ?.takeIf { it != audio.id }
          ?.let { id ->
            playbackJob.cancel()
            // Audio that was downloading is set to Idle
            setPlaybackState(
                id,
                AudioPlaybackState.Idle(durationMs = _playbackStates.value[id]?.durationMs ?: 0L),
            )
            loadingAudioId = null
          }
      if (playerState.isPlaying) audioPlayer.pause() else audioPlayer.resume()
      return
    }

    // Currently played audio is paused when another one is downloaded
    playbackJob.cancel()
    if (current != null && playerState.file == current.file && playerState.isPlaying) {
      audioPlayer.pause()
    }
    loadingAudioId
        ?.takeIf { it != audio.id }
        ?.let { id ->
          setPlaybackState(
              id,
              AudioPlaybackState.Idle(durationMs = _playbackStates.value[id]?.durationMs ?: 0L),
          )
        }
    loadingAudioId = audio.id
    setPlaybackState(audio.id, AudioPlaybackState.Loading(durationMs = audio.durationMs))
    playbackJob = scope.launch {
      try {
        val file = mediaRepository.getFile(circle, audio).getOrThrow()
        active
            ?.takeIf { it.id != audio.id }
            ?.let { previous ->
              setPlaybackState(
                  previous.id,
                  AudioPlaybackState.Idle(
                      durationMs = _playbackStates.value[previous.id]?.durationMs ?: 0L
                  ),
              )
            }
        active = ActiveAudio(audio.id, file)
        playOrStopIfCancelled(audio, file)
        loadingAudioId = null
        updatePlaybackState(audioPlayer.state.value)
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Log.e(TAG, "Error playing audio", error)
        loadingAudioId = null
        // a memo never played online isn't on the phone, so offline it can't be downloaded
        val errorMsgRes =
            if (error.causedByConnection()) R.string.errorOffline else R.string.audioPlaybackError
        setPlaybackState(
            audio.id,
            AudioPlaybackState.Error(errorMsgRes = errorMsgRes, durationMs = audio.durationMs),
        )
      }
    }
  }

  /**
   * Plays [file]. If the job is cancelled meanwhile, the player may still have started it just
   * before the cancel was seen: the file is stopped, and the card goes back to Idle, unless the
   * audio left the list or downloads again.
   *
   * @param audio the memory whose file is played.
   * @param file the downloaded file of [audio].
   */
  private suspend fun playOrStopIfCancelled(audio: MediaItem.Audio, file: File) {
    try {
      audioPlayer.play(file)
    } catch (cancelled: CancellationException) {
      if (
          active?.id == audio.id && _playbackStates.value[audio.id] !is AudioPlaybackState.Loading
      ) {
        setPlaybackState(audio.id, AudioPlaybackState.Idle(durationMs = audio.durationMs))
      }
      audioPlayer.stop(file)
      throw cancelled
    }
  }

  /**
   * Seeks the loaded [audio] to the start. Does nothing if this audio is not the loaded one.
   *
   * @param audio the memory whose restart button was pressed.
   */
  fun onRestart(audio: MediaItem.Audio) {
    val current = active
    if (current != null && current.id == audio.id && audioPlayer.state.value.file == current.file) {
      audioPlayer.seekTo(0L)
    }
  }

  /**
   * To call when the screen is no longer shown: cancels the pending download (its card goes back to
   * Idle) and pauses this controller's audio. The audio stays loaded, so it resumes from the same
   * position when the screen is shown again. An audio started by another screen is not paused.
   *
   * The owner is not cleared while its screen is in the back stack, so [release] alone would let
   * the audio play with no controls on screen.
   */
  fun onScreenHidden() {
    cancelDownload()
    val current = active
    if (current != null && audioPlayer.state.value.file == current.file) audioPlayer.pause()
  }

  /**
   * Cancels the pending download and stops this controller's audio file if the player still has it
   * loaded: an audio started by another screen keeps playing. The playback states are not changed.
   * To call from the owner's `onCleared`, which only runs once the screen leaves the back stack.
   */
  fun release() {
    playbackJob.cancel()
    active?.let { audioPlayer.stop(it.file) }
  }

  /** Cancels the pending download, if any, and sets its card back to Idle, keeping its duration. */
  private fun cancelDownload() {
    val id = loadingAudioId ?: return
    playbackJob.cancel()
    setPlaybackState(
        id,
        AudioPlaybackState.Idle(durationMs = _playbackStates.value[id]?.durationMs ?: 0L),
    )
    loadingAudioId = null
  }

  /**
   * Updates the playback state of one audio card while preserving the states of other cards.
   *
   * @param id ID of the audio card to update.
   * @param state new playback state to expose for that card.
   */
  private fun setPlaybackState(id: String, state: AudioPlaybackState) {
    _playbackStates.value += (id to state)
  }

  /** Applies player progress only when its file matches the active audio. */
  private fun updatePlaybackState(playerState: AudioState) {
    val current = active ?: return
    val id = current.id
    if (loadingAudioId == id) return
    val previousState = _playbackStates.value[id]
    if (
        previousState is AudioPlaybackState.Error &&
            (playerState.file == null || playerState.file == current.file)
    )
        return
    val durationMs = previousState?.durationMs ?: 0L
    val state =
        if (playerState.file == current.file) {
          if (playerState.isPlaying) {
            AudioPlaybackState.Playing(playerState.positionMs, playerState.durationMs)
          } else {
            AudioPlaybackState.Paused(playerState.positionMs, playerState.durationMs)
          }
        } else if (playerState.file == null && previousState is AudioPlaybackState.Playing) {
          AudioPlaybackState.Error(durationMs = durationMs)
        } else {
          // Idle if the current file is not the file for the active audio.
          // Only setting the state to Idle without the above "else if" was hiding player failures
          // that would clear the current file to null, therefore entering this else condition and
          // setting the state to Idle instead of showing an error.
          AudioPlaybackState.Idle(durationMs = durationMs)
        }
    setPlaybackState(id, state)
  }

  private companion object {
    const val TAG = "AudioPlaybackController"
  }
}
