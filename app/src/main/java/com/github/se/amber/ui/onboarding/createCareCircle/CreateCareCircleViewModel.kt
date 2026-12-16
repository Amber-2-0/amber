// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createCareCircle

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.circle.switchToCircle
import com.github.se.amber.data.media.picture.PendingPhotoUploadScope
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.media.picture.uploadPendingProfilePhoto
import com.github.se.amber.data.onboarding.OnboardingError
import com.github.se.amber.data.onboarding.OnboardingRepository
import com.github.se.amber.data.onboarding.OnboardingRepositoryProvider
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import com.github.se.amber.ui.utils.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The message shown under the name field for [name], or null when it is valid. */
private fun nameErrorOf(name: String): UiText? =
    InputValidation.SHORT_TEXT.errorText(name, blankRes = R.string.createCareCircleNameRequired)

/**
 * State displayed by [CreateCareCircleScreen].
 *
 * @param name Care circle name currently entered by the user.
 * @param nameError Validation message shown below the name field, or null when the name is valid.
 * @param isLoading Whether circle creation is currently running.
 * @param isCreated Whether the first care circle was created successfully.
 */
data class CreateCareCircleUIState(
    val name: String = "",
    val nameError: UiText? = null,
    val isLoading: Boolean = false,
    val isCreated: Boolean = false,
) {
  /** Whether Create can be pressed: not running, not done, and no error shown. */
  val canCreate: Boolean
    get() = !isLoading && !isCreated && nameError == null
}

/**
 * Owns the UI state and creation action of [CreateCareCircleScreen].
 *
 * The ViewModel validates the name and creates the first circle through [OnboardingRepository]. The
 * new circle then becomes the active one, and the ViewModel emits a success event; navigation
 * remains the responsibility of the caller displaying the screen.
 *
 * @param repository Repository used to create the first care circle.
 * @param photoRepository pending-photo store. A photo picked before this circle exists is sent once
 *   the circle has a bucket.
 * @param circleRepository where the new circle is read again until its bucket exists. Defaults to
 *   the app repository, and that repository is built only when a photo is sent.
 * @param uploadScope where the pending photo is sent. It outlives this ViewModel, because leaving
 *   the screen cancels [viewModelScope] while the circle may still have no bucket.
 * @param activeCircleRepository where the new circle is stored as the active one. Defaults to the
 *   app repository, built only once a circle is created.
 * @param authRepository source of the signed-in user whose active circle changes. Defaults to the
 *   app repository, built only once a circle is created.
 */
class CreateCareCircleViewModel(
    private val repository: OnboardingRepository = OnboardingRepositoryProvider.default.repository,
    private val photoRepository: PersonPhotoRepository =
        PersonPhotoRepositoryProvider.default.repository,
    circleRepository: CareCircleRepository? = null,
    private val uploadScope: CoroutineScope = PendingPhotoUploadScope.default,
    activeCircleRepository: ActiveCircleRepository? = null,
    authRepository: AuthRepository? = null,
) : ViewModel() {
  private val circles: CareCircleRepository by lazy {
    circleRepository ?: CareCircleRepositoryProvider.default.repository
  }
  private val activeCircles: ActiveCircleRepository by lazy {
    activeCircleRepository ?: ActiveCircleRepositoryProvider.default.repository
  }
  private val auth: AuthRepository by lazy {
    authRepository ?: AuthRepositoryProvider.default.repository
  }

  private val _uiState = MutableStateFlow(CreateCareCircleUIState())
  val uiState = _uiState.asStateFlow()

  /*
  Channel.BUFFERED gives the screen a reliable one-shot success signal even if the composition is
  recreated before the navigation callback finishes. The channel stays open because a successful
  create should only happen once while the form is locked by `isCreated`.
  */
  private val successChannel = Channel<Unit>(Channel.BUFFERED)

  // receiveAsFlow() lets the screen observe the channel without being able to send into it
  val successEvents = successChannel.receiveAsFlow() // Tells the screen to call isCreated() once

  // Errors are string resources; the screen resolves them in the app language
  private val errorChannel = Channel<Int>(Channel.BUFFERED)
  val errorEvents = errorChannel.receiveAsFlow()

  /**
   * Updates the name displayed by the screen and its validation message.
   *
   * Changes are ignored during submission and after creation. The name is cut at
   * [InputValidation.SHORT_TEXT_MAX_LENGTH] and loses any control character.
   *
   * @param name New care circle name entered by the user.
   */
  fun onNameChange(name: String) {
    if (_uiState.value.isLoading || _uiState.value.isCreated) return
    val cleaned = InputValidation.SHORT_TEXT.clean(name)
    // Updates the supporting error while the user edits
    _uiState.update { it.copy(name = cleaned, nameError = nameErrorOf(cleaned)) }
  }

  /**
   * Validates the trimmed name, then asks the repository to create the first care circle.
   *
   * A blank or invalid name sets a field error without contacting the repository. While creation is
   * running or after it succeeds, further submissions are ignored. Failures leave the form ready
   * for a retry. The pending photo is sent on [uploadScope], so a slow upload does not keep the
   * spinner and leaving the screen does not cancel it. The new circle becomes the active one before
   * the success event, so the screen that opens next shows it.
   */
  fun createCareCircle() {
    val state = _uiState.value
    if (state.isLoading || state.isCreated) return

    val name = state.name.trim()

    // Checks the name before calling the repository
    // Covers the case where the user presses Create without touching the text field before
    val nameError = nameErrorOf(name)
    if (nameError != null) {
      _uiState.update { it.copy(name = state.name, nameError = nameError) }
      return
    }

    _uiState.update { it.copy(isLoading = true, nameError = null) }
    viewModelScope.launch {
      try {
        repository
            .createInitialCareCircle(name)
            .fold(
                onSuccess = { circle ->
                  uploadScope.launch {
                    uploadPendingProfilePhoto(circles, photoRepository, circle.id)
                  }
                  switchToCircle(auth, activeCircles, circle.id)
                  _uiState.update { it.copy(name = name, isLoading = false, isCreated = true) }
                  successChannel.send(Unit)
                },
                onFailure = { error ->
                  _uiState.update { it.copy(isLoading = false) } // Creation stopped
                  errorChannel.send(error.errorMessage())
                  // Failure allows retries, so channel not closed here
                },
            )
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        _uiState.update { it.copy(isLoading = false) }
        errorChannel.send(error.errorMessage())
      }
    }
  }
}

/** Maps a repository failure to the string resource of the message shown to the user. */
@StringRes
private fun Throwable.errorMessage(): Int =
    when (this) {
      is OnboardingError.InvalidCircleName -> R.string.createCareCircleErrorInvalidName
      is OnboardingError.Network -> R.string.errorOffline
      is OnboardingError.NotAuthenticated -> R.string.createCareCircleErrorSessionExpired
      is OnboardingError.ProfileMissing,
      is OnboardingError.InvalidProfile -> R.string.createCareCircleErrorProfileMissing
      is OnboardingError.NotCaregiver -> R.string.createCareCircleErrorNotCaregiver
      is OnboardingError.CareCircleAlreadyExists -> R.string.createCareCircleErrorAlreadyExists
      is OnboardingError.PermissionDenied -> R.string.createCareCircleErrorPermissionDenied
      else -> R.string.createCareCircleErrorUnknown
    }
