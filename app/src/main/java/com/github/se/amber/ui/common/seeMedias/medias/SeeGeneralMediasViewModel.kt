// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common.seeMedias.medias

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

/**
 * UI state shared by every "See medias" screen (pictures, audios...). Errors are string resources,
 * which the screen resolves in the app language.
 *
 * @param T the kind of media displayed.
 */
sealed interface SeeGeneralMediasUIState<out T : MediaItem> {
  data object Loading : SeeGeneralMediasUIState<Nothing>

  /**
   * Nothing can be shown: [errorMsgRes] replaces the screen, with a Retry button. [isPatient] is
   * null when the profile itself failed, so the role is unknown.
   */
  data class BlockingError(
      @param:StringRes val errorMsgRes: Int,
      val isPatient: Boolean? = null,
  ) : SeeGeneralMediasUIState<Nothing>

  /** Everything was loaded but there is no media of this kind to display. */
  data class Empty(
      val userProfile: UserProfile,
      val careCircle: CareCircle,
      val isPatient: Boolean,
      @param:StringRes val errorMsgRes: Int? = null,
  ) : SeeGeneralMediasUIState<Nothing>

  data class Content<out T : MediaItem>(
      val userProfile: UserProfile,
      val careCircle: CareCircle,
      val isPatient: Boolean,
      val items: List<T>,
      @param:StringRes val errorMsgRes: Int? = null,
  ) : SeeGeneralMediasUIState<T>
}

/**
 * The blocking / non-blocking error messages of a "See medias" screen, as string resources. Every
 * kind of media shows the same messages, so each field defaults to the shared string.
 */
data class SeeGeneralMediasErrors(
    @param:StringRes val loadProfile: Int = R.string.seeMediasErrorLoadProfile,
    @param:StringRes val noProfile: Int = R.string.seeMediasErrorNoProfile,
    @param:StringRes val noCircle: Int = R.string.seeMediasErrorNoCircle,
    @param:StringRes val loadCircle: Int = R.string.seeMediasErrorLoadCircle,
    @param:StringRes val loadMedia: Int = R.string.seeMediasErrorLoadMedia,
)

/**
 * Loads the profile of the current user (patient or caregiver), follows their active care circle,
 * then observes the circle's approved media and keeps only the ones of type [T].
 *
 * A subclass supplies the filter ([filterMedia]) and may react to list changes ([onItemsChanged]).
 * It MUST call [load] at the end of its own `init` block: starting the load from this class's
 * `init` would run before the subclass' properties exist.
 *
 * @param T the kind of media displayed.
 * @param mediaRepository observes approved media (and downloads files for subclasses that need it).
 * @param circleRepository loads the active care circle of the user.
 * @param profileRepository loads the profile of the current user.
 * @param activeCircleRepository tells which care circle of the user is currently active.
 * @param errors the error messages of this kind of media, the shared ones by default
 */
abstract class SeeGeneralMediasViewModel<T : MediaItem>(
    protected val mediaRepository: MediaRepository,
    private val circleRepository: CareCircleRepository,
    private val profileRepository: ProfileRepository,
    private val activeCircleRepository: ActiveCircleRepository,
    private val errors: SeeGeneralMediasErrors = SeeGeneralMediasErrors(),
) : ViewModel() {

  private val _uiState =
      MutableStateFlow<SeeGeneralMediasUIState<T>>(SeeGeneralMediasUIState.Loading)
  val uiState: StateFlow<SeeGeneralMediasUIState<T>> = _uiState.asStateFlow()

  private var loadJob: Job? = null

  /** Keeps only the media of type [T], in the same order. */
  protected abstract fun filterMedia(media: List<MediaItem>): List<T>

  /**
   * Called with each new list of [T] before it is published in the UI state. Nothing by default.
   */
  protected open fun onItemsChanged(items: List<T>) {
    // Nothing to do by default
  }

  /** Reloads everything and shows the loading state. */
  fun retry() = load(showLoading = true)

  /** Reloads everything without flashing the loading screen. */
  fun refreshUIState() = load(showLoading = false)

  /** Clears the non-blocking error message in the UI state. */
  fun clearErrorMsg() {
    when (val state = _uiState.value) {
      is SeeGeneralMediasUIState.Empty -> _uiState.value = state.copy(errorMsgRes = null)
      is SeeGeneralMediasUIState.Content -> _uiState.value = state.copy(errorMsgRes = null)
      else -> Unit
    }
  }

  /** The non-blocking error of the current state, if it has one. */
  private fun currentErrorMsgRes(): Int? =
      when (val state = _uiState.value) {
        is SeeGeneralMediasUIState.Empty -> state.errorMsgRes
        is SeeGeneralMediasUIState.Content -> state.errorMsgRes
        else -> null
      }

  /**
   * Non-blocking error: if something is already displayed we keep it and add a message, otherwise
   * we fall back to a blocking error for a user whose role is [isPatient].
   */
  private fun setNonBlockingErrorMsg(@StringRes errorMsgRes: Int, isPatient: Boolean) {
    when (val state = _uiState.value) {
      is SeeGeneralMediasUIState.Empty -> _uiState.value = state.copy(errorMsgRes = errorMsgRes)
      is SeeGeneralMediasUIState.Content -> _uiState.value = state.copy(errorMsgRes = errorMsgRes)
      is SeeGeneralMediasUIState.Loading,
      is SeeGeneralMediasUIState.BlockingError -> setBlockingErrorMsg(errorMsgRes, isPatient)
    }
  }

  /**
   * Blocking error: replaces the whole screen with an error message and a Retry button. [isPatient]
   * stays null while the role of the user is unknown (the profile did not load).
   */
  private fun setBlockingErrorMsg(@StringRes errorMsgRes: Int, isPatient: Boolean? = null) {
    _uiState.value = SeeGeneralMediasUIState.BlockingError(errorMsgRes, isPatient)
  }

  /** Sequentially loads the profile, then follows the active care circle and observes its media. */
  protected fun load(showLoading: Boolean = true) {
    loadJob?.cancel()
    if (showLoading) _uiState.value = SeeGeneralMediasUIState.Loading

    loadJob = viewModelScope.launch {
      // 1. Profile
      val profile =
          profileRepository.getCurrentProfile().getOrElse { e ->
            Log.e(tag, "Error fetching profile", e)
            setBlockingErrorMsg(errors.loadProfile)
            return@launch
          }
              ?: run {
                setBlockingErrorMsg(errors.noProfile)
                return@launch
              }

      // 2. Active care circle id of the user: a new id cancels the work done for the previous
      // circle
      var previousCircleId: String? = null
      activeCircleRepository.activeCircleId(profile.uid, profile.circleIds).collectLatest { circleId
        ->
        // Do not keep showing the previous circle's medias while the new circle loads
        if (previousCircleId != null && previousCircleId != circleId) {
          _uiState.value = SeeGeneralMediasUIState.Loading
        }
        previousCircleId = circleId
        observeCircleMedia(profile, circleId)
      }
    }
  }

  /** Loads the care circle [circleId] and observes its media. Cancelled when the circle changes. */
  private suspend fun observeCircleMedia(profile: UserProfile, circleId: String?) {
    val isPatient = profile.role == Role.PATIENT
    if (circleId.isNullOrBlank()) {
      setBlockingErrorMsg(errors.noCircle, isPatient)
      return
    }

    // 3. Care circle
    val circle =
        circleRepository.getCircle(circleId).getOrElse { e ->
          Log.e(tag, "Error fetching care circle", e)
          setBlockingErrorMsg(errors.loadCircle, isPatient)
          return
        }

    // 4. Media (live flow, already ordered newest first)
    // True while the current failure was already shown, reset once media arrive again
    var failureShown = false
    mediaRepository
        .observeApprovedMedia(circleId)
        .onEach { failureShown = false }
        .retryWhen { e, _ ->
          Log.e(tag, "Error observing media", e)
          // Show the message once per failure, not on every retry
          if (!failureShown) {
            failureShown = true
            setNonBlockingErrorMsg(errors.loadMedia, isPatient)
          }
          // Retry the subscription; the current list stays visible while we wait.
          delay(mediaRetryDelay)
          true
        }
        .collect { media ->
          val items = filterMedia(media)
          onItemsChanged(items)
          // The error stays until the user closes the popup, even if the retry worked
          val errorMsgRes = currentErrorMsgRes()
          _uiState.value =
              if (items.isEmpty()) {
                SeeGeneralMediasUIState.Empty(profile, circle, isPatient, errorMsgRes)
              } else {
                SeeGeneralMediasUIState.Content(profile, circle, isPatient, items, errorMsgRes)
              }
        }
  }

  private val tag: String
    get() = javaClass.simpleName

  private companion object {
    /** How long to wait before re-subscribing to the media after an error. */
    val mediaRetryDelay = 3_000L.milliseconds
  }
}
