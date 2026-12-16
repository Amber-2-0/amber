// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.common.seeMedias.medias.specificPerson

import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.media.audio.AudioPlayer
import com.github.se.amber.data.media.audio.AudioPlayerProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.common.seeMedias.audios.AudioPlaybackController
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasErrors
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasUIState
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasViewModel
import com.github.se.amber.ui.media.audio.AudioPlaybackState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** The name of the person in the title: still being looked up, or looked up. */
sealed interface PersonNameState {
  data object Loading : PersonNameState

  /** The lookup is over: [name] is null when the person could not be found. */
  data class Loaded(val name: String?) : PersonNameState
}

private val specificPersonErrors =
    SeeGeneralMediasErrors(
        loadProfile = R.string.seeMediasSpecificPersonErrorLoadProfile,
        noProfile = R.string.seeMediasSpecificPersonErrorNoProfile,
        noCircle = R.string.seeMediasSpecificPersonErrorNoCircle,
        loadCircle = R.string.seeMediasSpecificPersonErrorLoadCircle,
        loadMedia = R.string.seeMediasSpecificPersonErrorLoadMedia,
    )

/**
 * Loads the approved medias (pictures, audios...) in which the person [personId] is credited.
 *
 * @param personId id of the person whose medias are displayed.
 * @param mediaRepository observes approved media and downloads audio files.
 * @param circleRepository loads the patient's care circle.
 * @param profileRepository loads the current patient profile and the profile of a member.
 * @param activeCircleRepository tells which care circle of the user is currently active.
 * @param audioPlayer plays audio and reports playback progress.
 */
class SeeMediasSpecificPersonViewModel(
    private val personId: String = "",
    mediaRepository: MediaRepository = MediaRepositoryProvider.default.repository,
    circleRepository: CareCircleRepository = CareCircleRepositoryProvider.default.repository,
    private val profileRepository: ProfileRepository = ProfileRepositoryProvider.default.repository,
    activeCircleRepository: ActiveCircleRepository =
        ActiveCircleRepositoryProvider.default.repository,
    audioPlayer: AudioPlayer = AudioPlayerProvider.default.player,
) :
    SeeGeneralMediasViewModel<MediaItem>(
        mediaRepository = mediaRepository,
        circleRepository = circleRepository,
        profileRepository = profileRepository,
        activeCircleRepository = activeCircleRepository,
        errors = specificPersonErrors,
    ) {

  // Declared before the init block: the load started there may call onItemsChanged
  private val playback =
      AudioPlaybackController(audioPlayer, mediaRepository, viewModelScope) {
        (uiState.value as? SeeGeneralMediasUIState.Content<*>)?.careCircle
      }

  /** Playback state of each audio card, by media ID. */
  val playbackStates: StateFlow<Map<String, AudioPlaybackState>> = playback.playbackStates

  /**
   * Name of the person shown in the title. [PersonNameState.Loading] until the circle is loaded and
   * the name looked up in it, and again while the name of a new circle is looked up.
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  val personName: StateFlow<PersonNameState> =
      uiState
          .map { state ->
            when (state) {
              is SeeGeneralMediasUIState.Content -> state.careCircle
              is SeeGeneralMediasUIState.Empty -> state.careCircle
              else -> null
            }
          }
          .filterNotNull()
          // The circle is republished at each media update: look the name up once per circle
          .distinctUntilChangedBy { it.id }
          .transformLatest { circle ->
            emit(PersonNameState.Loading)
            emit(PersonNameState.Loaded(loadPersonName(circle)))
          }
          .stateIn(viewModelScope, SharingStarted.Eagerly, PersonNameState.Loading)

  init {
    load()
  }

  override fun filterMedia(media: List<MediaItem>): List<MediaItem> = media.filter {
    personId in it.shownIds
  }

  /** Stops the playback if the active audio is no longer in the list. */
  override fun onItemsChanged(items: List<MediaItem>) =
      playback.onItemsChanged(items.filterIsInstance<MediaItem.Audio>())

  /**
   * Downloads [audio] on first play, then pauses or resumes it.
   *
   * @param audio the memory whose playback button was pressed.
   */
  fun onPlayPause(audio: MediaItem.Audio) = playback.onPlayPause(audio)

  /**
   * Seeks the loaded [audio] to the start.
   *
   * @param audio the memory whose restart button was pressed.
   */
  fun onRestart(audio: MediaItem.Audio) = playback.onRestart(audio)

  /** Pauses the audio and cancels the pending download when the screen is no longer shown. */
  fun onScreenHidden() = playback.onScreenHidden()

  /**
   * Nickname of the person if there is one, otherwise their first name. A person without an account
   * is in the circle; the Person of a member is in their profile.
   */
  private suspend fun loadPersonName(circle: CareCircle): String? {
    val person =
        circle.people[personId] ?: profileRepository.getProfile(personId).getOrNull()?.person
    return person?.let {
      it.nickname?.takeIf(String::isNotBlank) ?: it.firstName.takeIf(String::isNotBlank)
    }
  }

  override fun onCleared() {
    playback.release()
    super.onCleared() // NOSONAR: the parent may add cleanup here later
  }
}
