// Written by Alaabrine, with assistance from Cursor
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import androidx.credentials.Credential
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleError
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The signed-in user for [ActivePhotoCircle] tests. [currentUser] is changed in place. */
class FakeCurrentUser(uid: String? = null) : AuthRepository {
  override var currentUser: AuthUser? = uid?.let(::AuthUser)

  override suspend fun signInWithGoogle(credential: Credential): Result<AuthUser> = error("unused")

  override suspend fun reauthenticateWithGoogle(credential: Credential): Result<Unit> =
      error("unused")

  override suspend fun signOut(): Result<Unit> = error("unused")
}

/** Returns [profile] from [getCurrentProfile] and counts those reads. */
class FakeCurrentProfile(var profile: UserProfile? = null) : ProfileRepository {
  var reads = 0

  override suspend fun getCurrentProfile(): Result<UserProfile?> {
    reads++
    return Result.success(profile)
  }

  override suspend fun createProfile(person: Person, role: Role): Result<Unit> = error("unused")

  override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> =
      error("unused")

  override suspend fun getProfile(uid: String): Result<UserProfile?> = error("unused")
}

/** Returns [id] as the active circle and records each read. */
class FakeActiveCircle(var id: String? = null) : ActiveCircleRepository {
  var reads = 0
  val seen = mutableListOf<Pair<String, List<String>>>()

  override fun activeCircleId(uid: String, circleIds: List<String>): Flow<String?> {
    reads++
    seen += uid to circleIds
    return flowOf(id)
  }

  override suspend fun setActiveCircle(uid: String, id: String) = error("unused")

  override suspend fun clear(uid: String) = error("unused")
}

/** Returns the circle stored under its id. [failure] makes every read fail. [onGet] runs first. */
class FakeCareCircles : CareCircleRepository {
  val circles = mutableMapOf<String, CareCircle>()
  var failure: CareCircleError? = null
  var reads = 0
  var onGet: suspend (String) -> Unit = {}

  override fun newId(): String = "new"

  override suspend fun getCircle(circleId: String): Result<CareCircle> {
    reads++
    onGet(circleId)
    failure?.let {
      return Result.failure(it)
    }
    val found = circles[circleId] ?: return Result.failure(CareCircleError.NotFound)
    return Result.success(found)
  }

  override suspend fun addPerson(circleId: String, person: Person): Result<Person> = error("unused")
}
