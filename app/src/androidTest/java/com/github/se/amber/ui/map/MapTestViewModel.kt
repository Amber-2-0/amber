// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.map

import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.location.LocationUpdatesRepository
import com.github.se.amber.data.media.audio.AudioPlayer
import com.github.se.amber.data.media.audio.AudioState
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.MediaMarker
import com.github.se.amber.model.media.MediaRepository
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/**
 * A map ViewModel for a signed-in patient, with local data: no Firebase, media or network. Only the
 * location comes from [location], which may be a fake or the app's real repository.
 *
 * @param location gives the position, and whether the user allowed it.
 * @param markers place groups returned to the map.
 * @param online whether the fake connectivity monitor reports a connection.
 * @param searchResult the place every search finds.
 */
internal fun mapTestViewModel(
    location: LocationUpdatesRepository,
    markers: List<MediaMarker> = emptyList(),
    online: Boolean = true,
    searchResult: GeoLocation = GeoLocation(),
): MediaMapViewModel {
  val profiles =
      object : ProfileRepository {
        override suspend fun createProfile(person: Person, role: Role) = Result.success(Unit)

        override suspend fun updateOnboardingProfile(person: Person, role: Role) =
            Result.success(Unit)

        override suspend fun getCurrentProfile(): Result<UserProfile?> =
            Result.success(UserProfile("patient", Role.PATIENT, Person(), listOf("circle")))

        override suspend fun getProfile(uid: String): Result<UserProfile?> = Result.success(null)
      }
  val connectivity =
      object : ConnectivityMonitor {
        override val isOnline = MutableStateFlow(online)
        override val backOnline = emptyFlow<Unit>()
      }
  return MediaMapViewModel(
      mediaLocationRepository = { flowOf(markers) },
      profileRepository = profiles,
      activeCircleRepository =
          mockk<ActiveCircleRepository> {
            every { activeCircleId("patient", listOf("circle")) } returns flowOf("circle")
          },
      connectivityMonitor = connectivity,
      locationUpdatesRepository = location,
      placeSearchRepository = { _, _ -> Result.success(listOf(FoundPlace(searchResult))) },
      circleRepository =
          object : CareCircleRepository by mockk(relaxed = true) {
            override suspend fun getCircle(circleId: String): Result<CareCircle> =
                Result.success(CareCircle(id = circleId))
          },
      mediaRepository = mockk<MediaRepository>(relaxed = true),
      audioPlayer =
          mockk<AudioPlayer>(relaxed = true) {
            every { state } returns MutableStateFlow(AudioState())
          },
      addressLookupRepository = { _, _ -> Result.success(null) },
  )
}
