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
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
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
  private var placeSearch = PlaceSearchRepository { Result.success(emptyList()) }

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
          placeSearchRepository = { placeSearch.search(it) },
          savedPlacesRepository = savedPlaces,
          mediaLocationRepository = pins,
          appointmentRepository = appointments,
          profileRepository = profiles,
          activeCircleRepository = activeCircle,
          nowMillis = { now },
      )

  /** Far enough from this place to be another one: twice the distance of the same place. */
  private fun GeoLocation.nextDoor() = movedNorth(2 * SAME_PLACE_RADIUS_METERS)

  private fun GeoLocation.point() = RoutePoint(latitude, longitude)

  private fun pin(id: String, at: GeoLocation, name: String?) =
      MediaMarker(id, at.latitude, at.longitude, name, emptyList())

  /** The search finds one place for each of [addresses], all at the aunt's. */
  private fun searchFinds(vararg addresses: String) {
    placeSearch = PlaceSearchRepository {
      Result.success(addresses.map { aunt.copy(placeName = it) })
    }
  }

  private fun addAppointment(title: String, startAt: Long, at: GeoLocation? = null) {
    runBlocking {
      appointments.addAppointment(
          circle,
          Appointment(id = title, title = title, startAt = startAt, location = at),
      )
    }
  }

  private fun GuidanceViewModel.destinationNames() = uiState.value.destinations.map { it.name }

  @Test
  fun destinations_areTodaysNextAppointment_thenSavedPlaces_thenOtherNamedMemoryPlaces() {
    addAppointment(
        "Passed",
        now - (DEFAULT_DURATION_MINUTES * 2).minutes.inWholeMilliseconds,
        bakery,
    )
    addAppointment("No place", now + hour)
    addAppointment("Doctor", now + 2 * hour, doctor)
    addAppointment("Later", now + 3 * hour, lake)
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
                    pin("m1", lake, "Lake"),
                    pin("m2", nearAunt, "Aunt's garden"),
                    pin("m3", doctor.nextDoor(), null),
                    pin("m4", lake, " "),
                )
        )

    val destinations = createViewModel().uiState.value.destinations

    // The sooner appointment wins, and a memory at a saved place shows once, as the saved place
    assertEquals(
        listOf(
            "Doctor" to GuidanceDestinationKind.APPOINTMENT,
            "Aunt" to GuidanceDestinationKind.SAVED_PLACE,
            "Bakery" to GuidanceDestinationKind.SAVED_PLACE,
            "Lake" to GuidanceDestinationKind.MEMORY,
        ),
        destinations.map { it.name to it.kind },
    )
    assertEquals(doctor.point(), destinations.first().point)
  }

  @Test
  fun anAppointmentThatHasStarted_andIsNotOver_isListed() {
    addAppointment("Ongoing", now - hour / 2, doctor)

    assertEquals(listOf("Ongoing"), createViewModel().destinationNames())
  }

  @Test
  fun anAppointmentTomorrow_isNotListed() {
    addAppointment("Tomorrow", now + 1.days.inWholeMilliseconds, doctor)

    assertTrue(createViewModel().uiState.value.destinations.isEmpty())
  }

  @Test
  fun anAppointmentAtASavedPlace_isListedOnce_asTheAppointment() {
    addAppointment("Check-up", now + hour, doctor)
    every { savedPlaces.observePlaces("circle1") } returns
        flowOf(listOf(Place("d", "Doctor's office", doctor)))

    val destinations = createViewModel().uiState.value.destinations

    assertEquals(
        listOf("Check-up" to GuidanceDestinationKind.APPOINTMENT),
        destinations.map { it.name to it.kind },
    )
  }

  @Test
  fun twoMemoriesAtTheSamePlace_areListedOnce() {
    pins.markers.value =
        mapOf(
            "circle1" to
                listOf(
                    pin("m1", lake, "Lake"),
                    pin("m2", lake.movedNorth(JUST_INSIDE_SAME_PLACE_RADIUS), "Swim"),
                )
        )

    assertEquals(listOf("Lake"), createViewModel().destinationNames())
  }

  @Test
  fun aSourceThatFails_isLeftOut_theOthersStillShow_andTheScreenIsTold() {
    every { savedPlaces.observePlaces("circle1") } returns
        flow { throw IllegalStateException("denied") }
    pins.markers.value = mapOf("circle1" to listOf(pin("m1", lake, "Lake")))

    val viewModel = createViewModel()

    assertEquals(listOf("Lake"), viewModel.destinationNames())
    assertEquals(R.string.guidanceDestinationsError, viewModel.uiState.value.destinationsErrorRes)
  }

  @Test
  fun aSourceThatNeverAnswers_doesNotHoldBackTheOthers() {
    every { savedPlaces.observePlaces("circle1") } returns flow { awaitCancellation() }
    pins.markers.value = mapOf("circle1" to listOf(pin("m1", lake, "Lake")))

    val viewModel = createViewModel()

    assertEquals(listOf("Lake"), viewModel.destinationNames())
    assertNull(viewModel.uiState.value.destinationsErrorRes)
  }

  @Test
  fun switchingCircle_showsTheNewCirclesPlaces_andDropsTheOldError() {
    val activeId = MutableStateFlow<String?>("circle1")
    every { activeCircle.activeCircleId(any(), any()) } returns activeId
    every { savedPlaces.observePlaces("circle1") } returns
        flow { throw IllegalStateException("denied") }
    pins.markers.value =
        mapOf(
            "circle1" to listOf(pin("m1", lake, "Lake")),
            "circle2" to listOf(pin("m2", bakery, "Bakery")),
        )
    val viewModel = createViewModel()
    assertEquals(listOf("Lake"), viewModel.destinationNames())

    activeId.value = "circle2"

    assertEquals(listOf("Bakery"), viewModel.destinationNames())
    assertNull(viewModel.uiState.value.destinationsErrorRes)
  }

  /** Types [query] in the search field, then waits until the patient would have stopped typing. */
  private fun GuidanceViewModel.type(query: String) {
    setSearchQuery(query)
    dispatcher.scheduler.advanceUntilIdle()
  }

  @Test
  fun typing_searchesOnceThePatientStops_keepsPlacesWithAPointAndAnAddress_andShowsFailures() {
    var searches = 0
    placeSearch = PlaceSearchRepository {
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

    placeSearch = PlaceSearchRepository {
      Result.success(listOf(GeoLocation(placeName = "Nowhere")))
    }
    viewModel.type("Nowhere")
    assertTrue(viewModel.uiState.value.noSearchResults)
    viewModel.setSearchQuery("Nowhere at all")
    assertFalse(viewModel.uiState.value.noSearchResults)

    placeSearch = PlaceSearchRepository { Result.failure(IllegalStateException("offline")) }
    viewModel.type("Renens")
    assertEquals(R.string.guidanceSearchError, viewModel.uiState.value.searchErrorRes)
    assertFalse(viewModel.uiState.value.isSearching)

    searchFinds("Renens")
    viewModel.retryPlaceSearch()
    assertNull(viewModel.uiState.value.searchErrorRes)
    assertEquals(listOf("Renens"), viewModel.uiState.value.searchResults.map { it.name })
  }

  @Test
  fun aQueryTooShort_isNotSearched_andClearsTheResults() {
    var searches = 0
    placeSearch = PlaceSearchRepository {
      searches++
      Result.success(listOf(aunt.copy(placeName = "Lausanne")))
    }
    val viewModel = createViewModel()
    viewModel.type("Lausanne")

    viewModel.type(" " + "L".repeat(MIN_PLACE_QUERY_LENGTH - 1) + " ")
    viewModel.retryPlaceSearch()

    assertEquals(1, searches)
    assertTrue(viewModel.uiState.value.searchResults.isEmpty())
    assertFalse(viewModel.uiState.value.isSearching)
  }

  @Test
  fun aQueryTooLong_isCut_andTheCutQueryIsSearched() {
    val searched = mutableListOf<String>()
    placeSearch = PlaceSearchRepository {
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
    placeSearch = PlaceSearchRepository { older.await() }
    val viewModel = createViewModel()
    viewModel.type("Lau")
    assertTrue(viewModel.uiState.value.isSearching)

    searchFinds("Lausanne")
    viewModel.type("Lausanne")
    older.complete(Result.success(listOf(bakery.copy(placeName = "Laupen"))))

    assertEquals(listOf("Lausanne"), viewModel.uiState.value.searchResults.map { it.name })
    assertFalse(viewModel.uiState.value.isSearching)
  }

  @Test
  fun retryingAfterNothingFound_doesNotShowNothingFoundWhileSearching() {
    val retried = CompletableDeferred<Result<List<GeoLocation>>>()
    placeSearch = PlaceSearchRepository { Result.success(emptyList()) }
    val viewModel = createViewModel()
    viewModel.type("Nowhere")
    assertTrue(viewModel.uiState.value.noSearchResults)

    placeSearch = PlaceSearchRepository { retried.await() }
    viewModel.retryPlaceSearch()

    assertTrue(viewModel.uiState.value.isSearching)
    assertFalse(viewModel.uiState.value.noSearchResults)
  }

  @Test
  fun withoutACircle_noPlacesAreListed_butSearchStillWorks() {
    pins.markers.value = mapOf("circle1" to listOf(pin("m1", lake, "Lake")))
    every { activeCircle.activeCircleId(any(), any()) } returns flowOf(null)
    searchFinds("Lausanne")
    val viewModel = createViewModel()

    viewModel.type("Lausanne")

    assertTrue(viewModel.uiState.value.destinations.isEmpty())
    assertNull(viewModel.uiState.value.destinationsErrorRes)
    assertEquals(listOf("Lausanne"), viewModel.uiState.value.searchResults.map { it.name })
  }

  @Test
  fun withoutAProfile_noPlacesAreListed_theScreenIsTold_butSearchStillWorks() {
    pins.markers.value = mapOf("circle1" to listOf(pin("m1", lake, "Lake")))
    searchFinds("Lausanne")
    for (profile in
        listOf(Result.failure(IllegalStateException("offline")), Result.success(null))) {
      coEvery { profiles.getCurrentProfile() } returns profile
      val viewModel = createViewModel()

      viewModel.type("Lausanne")

      assertTrue(viewModel.uiState.value.destinations.isEmpty())
      assertEquals(R.string.guidanceDestinationsError, viewModel.uiState.value.destinationsErrorRes)
      assertEquals(listOf("Lausanne"), viewModel.uiState.value.searchResults.map { it.name })
    }
  }
}
