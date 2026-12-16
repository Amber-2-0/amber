// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import android.util.Log
import androidx.annotation.StringRes
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The care circle an upload screen adds its media to, and the names of its members, loaded from the
 * signed-in user's active circle. People added with the add-person dialog while it loads are kept
 * and added to it once it arrives.
 *
 * @param scope Where the circle is loaded and followed: the ViewModel's.
 * @param onLoadFailed Shows why the circle won't load, as a string resource.
 */
internal class UploadCircle(
    private val authRepo: AuthRepository,
    private val profileRepo: ProfileRepository,
    private val activeCircleRepo: ActiveCircleRepository,
    private val circleRepo: CareCircleRepository,
    private val scope: CoroutineScope,
    private val onLoadFailed: (Int) -> Unit,
) {
  private val _circle = MutableStateFlow<CareCircle?>(null)
  val circle: StateFlow<CareCircle?> = _circle.asStateFlow()
  private val _members = MutableStateFlow<Map<String, Person>?>(null)
  /** people saved by the add-person dialog before the circle arrived, keyed by id */
  private val pendingPeople = mutableMapOf<String, Person>()
  /** true once loading the circle has failed for good: nothing will apply pendingPeople */
  private var loadFailed = false
  /** uid -> Person of each circle member whose profile was read; null while the profiles load */
  val members: StateFlow<Map<String, Person>?> = _members.asStateFlow()
  private val _isLoading = MutableStateFlow(true)
  /** true until the circle and its members' profiles are loaded, or the circle failed to load */
  val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

  /**
   * Loads the care circle of the signed-in user's active circle, and follows it when the user picks
   * another one.
   */
  fun load() {
    val uid = authRepo.currentUser?.uid
    if (uid == null) {
      failCircleLoad(MediaViewModelErrorMessage.UNVERIFIED.messageRes)
      return
    }
    scope.launch {
      // null when the user has no profile yet
      val profile: UserProfile? =
          profileRepo.getProfile(uid).getOrElse {
            Log.e(TAG, "Failed to load the profile", it)
            failCircleLoad(MediaViewModelErrorMessage.COULD_NOT_LOAD_PROFILE_ID.messageRes)
            return@launch
          }
      if (profile == null) {
        failCircleLoad(MediaViewModelErrorMessage.NOT_SET_CARE_CIRCLE.messageRes)
        return@launch
      }

      // Observe the circle and potential circle changes
      activeCircleRepo.activeCircleId(uid, profile.circleIds).collectLatest { circleId ->
        _circle.value = null // Prevents an upload to the previous circle while the new one loads
        _members.value = null // Stop members choices appearing during that load
        _isLoading.value = true
        if (circleId == null) {
          failCircleLoad(MediaViewModelErrorMessage.NOT_SET_CARE_CIRCLE.messageRes)
          return@collectLatest
        }
        // A later valid selection can recover from an earlier circle-load failure.
        loadFailed = false
        circleRepo
            .getCircle(circleId)
            .onSuccess { loaded ->
              // keep the people added while the circle was loading
              val circle =
                  if (pendingPeople.isEmpty()) loaded
                  else loaded.copy(people = loaded.people + pendingPeople)
              pendingPeople.clear()
              _circle.value = circle
              loadMembers(circle)
            }
            .onFailure {
              Log.e(TAG, "Failed to load the care circle", it)
              failCircleLoad(MediaViewModelErrorMessage.COULD_NOT_LOAD_CARE_CIRCLE.messageRes)
            }
      }
    }
  }

  /**
   * Tags [person], just saved by the add-person dialog: adds them to the circle, or keeps them for
   * it while it loads.
   *
   * @return false if the circle won't load, so [person] can't be added to it.
   */
  fun tag(person: Person): Boolean {
    if (loadFailed) return false
    if (_circle.value == null) pendingPeople[person.id] = person
    else _circle.update { circle -> circle?.copy(people = circle.people + (person.id to person)) }
    return true
  }

  /** Adds [person], saved in the loaded circle, to it. */
  fun addSaved(person: Person) {
    _circle.update { it?.copy(people = it.people + (person.id to person)) }
  }

  /**
   * Records that the circle will not load, so people added later are refused, and shows
   * [errorMsgRes].
   */
  private fun failCircleLoad(@StringRes errorMsgRes: Int) {
    loadFailed = true
    pendingPeople.clear()
    _isLoading.value = false
    onLoadFailed(errorMsgRes)
  }

  /**
   * Reads every member's profile so their name can be shown instead of their uid. A member whose
   * profile can't be read is left out and labelled with
   * [com.github.se.amber.ui.common.people.unknownMemberLabel], unless the viewer gave them a
   * nickname.
   *
   * @param circle The loaded care circle.
   */
  private suspend fun loadMembers(circle: CareCircle) {
    _members.value = coroutineScope {
      circle.memberIds
          .map { uid ->
            async { profileRepo.getProfile(uid).getOrNull()?.let { uid to it.person } }
          }
          .awaitAll()
          .filterNotNull()
          .toMap()
    }
    _isLoading.value = false
  }

  private companion object {
    const val TAG = "MediaViewModel"
  }
}
