// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.guidance

import com.github.se.amber.R
import com.github.se.amber.data.appointment.FakeAppointmentRepository
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.SavedPlacesRepository
import com.github.se.amber.data.location.FakeMediaLocationRepository
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.appointment.Appointment
import com.github.se.amber.model.calendar.DEFAULT_DURATION_MINUTES
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.directions.RoutePoint
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.MediaMarker
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.SAME_PLACE_RADIUS_METERS
import com.github.se.amber.model.location.TestPlaces
import com.github.se.amber.model.location.TestPlaces.JUST_INSIDE_SAME_PLACE_RADIUS
import com.github.se.amber.model.location.TestPlaces.latitude
import com.github.se.amber.model.location.TestPlaces.longitude
import com.github.se.amber.model.location.TestPlaces.movedNorth
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.theme.MIN_PLACE_QUERY_LENGTH
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GuidanceViewModelTest {

  private val circle = CareCircle(id = "circle1", patientId = "patient")
  private val patient =
      UserProfile(
          uid = "patient",
          role = Role.PATIENT,
          person = Person(),
          circleIds = listOf("circle1"),
      )
  // Any day works: noon leaves room for appointments before and after
  private val today = LocalDate.now(ZoneOffset.UTC)
  private val now = today.atTime(LocalTime.NOON).toInstant(ZoneOffset.UTC).toEpochMilli()
  private val hour = 1.hours.inWholeMilliseconds

  private val appointments = FakeAppointmentRepository(ZoneOffset.UTC)
  private val pins = FakeMediaLocationRepository()
  private val savedPlaces = mockk<SavedPlacesRepository>()
  private val profiles = mockk<ProfileRepository>()
  private val activeCircle = mockk<ActiveCircleRepository>()
  private var search = PlaceSearchRepository { Result.success(emptyList()) }

  // Places to choose from, and what the search finds
  private val bakery = TestPlaces.LAUSANNE
  private val aunt = TestPlaces.GENEVA
  private val lake = bakery.nextDoor()
  private val doctor = aunt.nextDoor()

  private val dispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    coEvery { profiles.getCurrentProfile() } returns Result.success(patient)
    every { activeCircle.activeCircleId(any(), any()) } returns flowOf("circle1")
    every { savedPlaces.observePlaces(any()) } returns flowOf(emptyList())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel() =
      GuidanceViewModel(
          placeSearchRepository = { search.search(it) },
          savedPlacesRepository = savedPlaces,
          mediaLocationRepository = pins,
          appointmentRepository = appointments,
          profileRepository = profiles,
          activeCircleRepository = activeCircle,
          nowMillis = { now },
          zone = ZoneOffset.UTC,
      )

  /** Far enough from this place to be another one: twice the distance of the same place. */
  private fun GeoLocation.nextDoor() = movedNorth(2 * SAME_PLACE_RADIUS_METERS)

  private fun GeoLocation.point() = RoutePoint(latitude, longitude)

  @Test
  fun destinations_areTodaysNextAppointment_thenSavedPlaces_thenOtherNamedMemoryPlaces() {
    runBlocking {
      appointments.addAppointment(
          circle,
          Appointment(
              id = "passed",
              title = "Passed",
              startAt = now - (DEFAULT_DURATION_MINUTES * 2).minutes.inWholeMilliseconds,
              location = bakery,
          ),
      )
      appointments.addAppointment(
          circle,
          Appointment(id = "noPlace", title = "No place", startAt = now + hour),
      )
      appointments.addAppointment(
          circle,
          Appointment(
              id = "next",
              title = "Doctor",
              startAt = now + 2 * hour,
              location = doctor,
          ),
      )
    }
    every { savedPlaces.observePlaces("circle1") } returns
        flowOf(
            listOf(
                Place("b", "Bakery", bakery),
                Place("a", "Aunt", aunt),
                Place("x", "No point", GeoLocation()),
            )
        )
    val nearAunt = aunt.movedNorth(JUST_INSIDE_SAME_PLACE_RADIUS)
    pins.markers.value =
        mapOf(
            "circle1" to
                listOf(
                    MediaMarker("m1", lake.latitude, lake.longitude, "Lake", emptyList()),
                    MediaMarker(
                        "m2",
                        nearAunt.latitude,
                        nearAunt.longitude,
                        "Aunt's garden",
                        emptyList(),
                    ),
                    MediaMarker("m3", doctor.latitude, doctor.longitude, null, emptyList()),
                    MediaMarker("m4", lake.latitude, lake.longitude, " ", emptyList()),
                )
        )

    val destinations = createViewModel().uiState.value.destinations

    assertEquals(listOf("Doctor", "Aunt", "Bakery", "Lake"), destinations.map { it.name })
    assertEquals(
        listOf(
            GuidanceDestinationKind.APPOINTMENT,
            GuidanceDestinationKind.SAVED_PLACE,
            GuidanceDestinationKind.SAVED_PLACE,
            GuidanceDestinationKind.MEMORY,
        ),
        destinations.map { it.kind },
    )
    assertEquals(doctor.point(), destinations.first().point)
  }

  @Test
  fun aSourceThatFails_isLeftOut_andTheOthersStillShow() {
    every { savedPlaces.observePlaces("circle1") } returns
        flow { throw IllegalStateException("denied") }
    pins.markers.value =
        mapOf(
            "circle1" to
                listOf(MediaMarker("m1", lake.latitude, lake.longitude, "Lake", emptyList()))
        )

    assertEquals(listOf("Lake"), createViewModel().uiState.value.destinations.map { it.name })
  }

  /** Types [query] in the search field, then waits until the patient would have stopped typing. */
  private fun GuidanceViewModel.type(query: String) {
    setSearchQuery(query)
    dispatcher.scheduler.advanceUntilIdle()
  }

  @Test
  fun typing_searchesOnceThePatientStops_keepsPlacesWithAPointAndAnAddress_andShowsFailures() {
    var searches = 0
    search = PlaceSearchRepository {
      searches++
      Result.success(
          listOf(
              aunt.copy(placeName = "Lausanne, Switzerland"),
              GeoLocation(placeName = "Nowhere"),
              bakery.copy(placeName = ""),
              doctor.copy(placeName = null),
          )
      )
    }
    val viewModel = createViewModel()

    viewModel.setSearchQuery("Laus")
    viewModel.setSearchQuery("Lausan")
    assertTrue(viewModel.uiState.value.isSearching)
    assertEquals(0, searches)
    viewModel.type("Lausanne")
    assertEquals(1, searches)
    // Named by what the patient typed, the address kept to tell them apart: those without one,
    // which would look the same, are left out
    assertEquals(
        listOf("Lausanne" to "Lausanne, Switzerland"),
        viewModel.uiState.value.searchResults.map { it.name to it.address },
    )
    assertFalse(viewModel.uiState.value.isSearching)
    assertFalse(viewModel.uiState.value.noSearchResults)

    search = PlaceSearchRepository { Result.success(listOf(GeoLocation(placeName = "Nowhere"))) }
    viewModel.type("Nowhere")
    assertTrue(viewModel.uiState.value.noSearchResults)
    viewModel.setSearchQuery("Nowhere at all")
    assertFalse(viewModel.uiState.value.noSearchResults)

    search = PlaceSearchRepository { Result.failure(IllegalStateException("offline")) }
    viewModel.type("Renens")
    assertEquals(R.string.guidanceSearchError, viewModel.uiState.value.searchErrorRes)
    assertFalse(viewModel.uiState.value.isSearching)

    search = PlaceSearchRepository { Result.success(listOf(aunt.copy(placeName = "Renens"))) }
    viewModel.search()
    assertNull(viewModel.uiState.value.searchErrorRes)
    assertEquals(listOf("Renens"), viewModel.uiState.value.searchResults.map { it.name })
  }

  @Test
  fun aQueryTooShort_isNotSearched_andClearsTheResults() {
    var searches = 0
    search = PlaceSearchRepository {
      searches++
      Result.success(listOf(aunt.copy(placeName = "Lausanne")))
    }
    val viewModel = createViewModel()
    viewModel.type("Lausanne")

    viewModel.type(" " + "L".repeat(MIN_PLACE_QUERY_LENGTH - 1) + " ")
    viewModel.search()

    assertEquals(1, searches)
    assertTrue(viewModel.uiState.value.searchResults.isEmpty())
    assertFalse(viewModel.uiState.value.isSearching)
  }

  @Test
  fun aQueryTooLong_isCut_andTheCutQueryIsSearched() {
    val searched = mutableListOf<String>()
    search = PlaceSearchRepository {
      searched += it
      Result.success(emptyList())
    }
    val viewModel = createViewModel()
    val longest = "L".repeat(InputValidation.PLACE_QUERY_MAX_LENGTH)

    viewModel.type(longest + "ausanne")

    assertEquals(longest, viewModel.uiState.value.searchQuery)
    assertEquals(listOf(longest), searched)
  }

  @Test
  fun anOlderSearchFinishingLate_doesNotReplaceTheNewerOne() {
    val older = CompletableDeferred<Result<List<GeoLocation>>>()
    search = PlaceSearchRepository { older.await() }
    val viewModel = createViewModel()
    viewModel.type("Lau")
    assertTrue(viewModel.uiState.value.isSearching)

    search = PlaceSearchRepository { Result.success(listOf(aunt.copy(placeName = "Lausanne"))) }
    viewModel.type("Lausanne")
    older.complete(Result.success(listOf(bakery.copy(placeName = "Laupen"))))

    assertEquals(listOf("Lausanne"), viewModel.uiState.value.searchResults.map { it.name })
    assertFalse(viewModel.uiState.value.isSearching)
  }

  @Test
  fun withoutAProfileOrACircle_noPlacesAreListed_butSearchStillWorks() {
    every { activeCircle.activeCircleId(any(), any()) } returns flowOf(null)
    search = PlaceSearchRepository { Result.success(listOf(aunt.copy(placeName = "Lausanne"))) }
    val withoutCircle = createViewModel()
    withoutCircle.type("Lausanne")
    assertTrue(withoutCircle.uiState.value.destinations.isEmpty())
    assertEquals(listOf("Lausanne"), withoutCircle.uiState.value.searchResults.map { it.name })

    coEvery { profiles.getCurrentProfile() } returns
        Result.failure(IllegalStateException("offline"))
    val withoutProfile = createViewModel()
    withoutProfile.type("Lausanne")
    assertTrue(withoutProfile.uiState.value.destinations.isEmpty())
    assertEquals(listOf("Lausanne"), withoutProfile.uiState.value.searchResults.map { it.name })
  }
}
