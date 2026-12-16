// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.ConnectivityMonitor
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.LAUSANNE_ADDRESS
import com.github.se.amber.model.location.Place
import com.github.se.amber.model.location.found
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.common.people.unknownMemberLabel
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkAll
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Month
import java.time.Year
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Unit tests for [MediaViewModel], through [FakeMediaViewModel], a minimal concrete subclass. All
 * repositories are mocked, nothing touches the network. The care circle is loaded in `init`, so
 * each test configures the repositories BEFORE calling [createViewModel]. What is specific to a
 * kind of media is tested in that ViewModel's own test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MediaViewModelTest {
  @get:Rule val folder = TemporaryFolder()

  private val testDispatcher = UnconfinedTestDispatcher()
  private val SLOW_SEARCH = 1_000.milliseconds
  private val AFTER_DEBOUNCE = 400L // ms: past the 300 ms pause, before SLOW_SEARCH ends

  private lateinit var mediaRepo: MediaRepository
  private lateinit var authRepo: AuthRepository
  private lateinit var profileRepo: ProfileRepository
  private lateinit var circleRepo: CareCircleRepository
  private lateinit var activeCircleRepo: ActiveCircleRepository
  private lateinit var placeRepo: PlaceSearchRepository

  private lateinit var circle: CareCircle
  private val contentFile = File("content_test.bin") // never touched on disk, addMedia is mocked

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)

    mediaRepo = mockk(relaxed = true)
    authRepo = mockk()
    profileRepo = mockk()
    circleRepo = mockk()
    activeCircleRepo = mockk()
    every { activeCircleRepo.activeCircleId(any(), any()) } answers
        {
          flowOf(secondArg<List<String>>().firstOrNull { it.isNotBlank() })
        }
    placeRepo = mockk()

    circle = fakeCircle()

    signIn("user1")
    stubProfile(listOf("circle1"))
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { mediaRepo.newMediaId(any()) } returns "media1"
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.success(listOf(lausanne).found())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    unmockkAll()
  }

  // ---------- default date ----------

  @Test
  fun defaultDateIsTheYearOfTheClockInItsZone() {
    assertEquals(NEW_YEAR, createViewModel(clock = NEW_YEARS_EVE_CLOCK).defaultDate)
  }

  // Without a clock, the date is the current year of the phone. The year is read before and after,
  // so the test also passes when it runs at midnight on New Year's Eve.
  @Test
  fun currentYearDateDefaultsToThePhoneClock() {
    val yearBefore = Year.now().value
    val date = currentYearDate()
    val yearAfter = Year.now().value

    assertTrue(date.year in yearBefore..yearAfter)
    assertNull(date.month)
    assertNull(date.day)
  }

  // ---------- helpers ----------

  private fun createViewModel(
      requiresContent: Boolean = true,
      photoRepository: PersonPhotoRepository = FakePersonPhotoRepository(),
      pictureReader: SelectedPictureReader = SelectedPictureReader {
        error("No gallery picture in MediaViewModelTest")
      },
      capturedPictureSource: CapturedPictureSource = FakeCapturedPictureSource(),
      cleanupScope: CoroutineScope = CoroutineScope(SupervisorJob() + testDispatcher),
      ioDispatcher: CoroutineDispatcher = testDispatcher,
      clock: Clock = Clock.systemDefaultZone(),
      connectivityMonitor: ConnectivityMonitor? = FakeConnectivityMonitor(),
  ) =
      FakeMediaViewModel(
          mediaRepo = mediaRepo,
          authRepo = authRepo,
          profileRepo = profileRepo,
          circleRepo = circleRepo,
          activeCircleRepo = activeCircleRepo,
          requiresContent = requiresContent,
          placeRepo = placeRepo,
          photoRepository = photoRepository,
          pictureReader = pictureReader,
          capturedPictureSource = capturedPictureSource,
          cleanupScope = cleanupScope,
          ioDispatcher = ioDispatcher,
          clock = clock,
          connectivityMonitor = connectivityMonitor,
      )

  private fun pickedImage(file: File) = PickedImage(file, width = 4, height = 6)

  /** Opens the add-person dialog and delivers a gallery URI as the local draft. */
  private fun FakeMediaViewModel.choosePersonPhoto(uri: String) {
    onAddPerson()
    assertTrue(onOpenPersonGallery())
    onPersonGalleryResult(uri)
    testDispatcher.scheduler.advanceUntilIdle()
  }

  /** Opens the dialog, takes a photo, and delivers the camera result. */
  private fun FakeMediaViewModel.capturePersonPhoto(
      camera: FakeCapturedPictureSource,
      saved: Boolean,
  ) {
    onAddPerson()
    onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    val uri = "content://capture/${camera.kept.size}"
    if (saved) onPersonPictureCaptured(uri) else onPersonCaptureCancelled(uri)
    testDispatcher.scheduler.advanceUntilIdle()
  }

  private val lausanne = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Lausanne, Switzerland")

  /** Types [query] in the place field and lets its search run. */
  private fun FakeMediaViewModel.searchPlace(query: String) {
    setPlaceQuery(query)
    testDispatcher.scheduler.advanceUntilIdle()
  }

  private fun readyViewModel(
      description: String = "A description",
      date: MemoryDate? = MemoryDate(2024, Month.MAY, 12),
  ): FakeMediaViewModel {
    val vm = createViewModel() // init loads the circle (Unconfined dispatcher: runs immediately)
    vm.setContent(contentFile)
    vm.setDescription(description)
    vm.setDate(date)
    return vm
  }

  private fun captureUploadedItem(): MediaItem.Text {
    val slot = slot<MediaItem>()
    coVerify { mediaRepo.addMedia(any(), capture(slot), any()) }
    return slot.captured as MediaItem.Text
  }

  private fun signIn(userId: String?) {
    if (userId == null) {
      every { authRepo.currentUser } returns null
    } else {
      every { authRepo.currentUser } returns mockk { every { uid } returns userId }
    }
  }

  private fun stubProfile(ids: List<String>?) {
    val profile: UserProfile? = if (ids == null) null else mockk { every { circleIds } returns ids }
    coEvery { profileRepo.getProfile(any()) } returns Result.success(profile)
  }

  private fun fakeCircle(
      circleId: String = "circle1",
      people: Map<String, Person> = emptyMap(),
      members: List<String> = emptyList(),
      places: Map<String, Place> = emptyMap(),
      viewerNicknames: Map<String, Map<String, String>> = emptyMap(),
  ): CareCircle = mockk {
    every { id } returns circleId
    every { this@mockk.people } returns people
    every { memberIds } returns members
    every { this@mockk.places } returns places
    every { nicknames } returns viewerNicknames
  }

  private fun stubMemberProfile(uid: String, person: Person) {
    coEvery { profileRepo.getProfile(uid) } returns
        Result.success(UserProfile(uid = uid, person = person))
  }

  private fun loadCircle(circle: CareCircle) {
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
  }

  private fun fakePerson(nick: String?, first: String, last: String): Person = mockk {
    every { nickname } returns nick
    every { firstName } returns first
    every { lastName } returns last
  }

  // ---------- initial state ----------

  @Test
  fun initialDescriptionIsEmpty() {
    assertEquals("", createViewModel().uiState.value.common.description)
  }

  @Test
  fun initialStateIsNotUploading() {
    assertFalse(createViewModel().uiState.value.common.isUploading)
  }

  @Test
  fun initialStateHasNoErrorWhenCircleLoads() {
    assertNull(createViewModel().uiState.value.common.errorMsgRes)
  }

  // ---------- circle loading (init) ----------

  @Test
  fun circleIsLoadedAtInit() {
    assertSame(circle, createViewModel().careCircle.value)
  }

  @Test
  fun profileIsRequestedForTheCurrentUser() {
    createViewModel()
    coVerify(exactly = 1) { profileRepo.getProfile("user1") }
  }

  @Test
  fun activeCircleOfTheProfileIsRequested() {
    stubProfile(listOf("circle1", "circle2"))
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1", "circle2")) } returns
        flowOf("circle2")
    val activeCircle = fakeCircle(circleId = "circle2")
    coEvery { circleRepo.getCircle("circle2") } returns Result.success(activeCircle)
    createViewModel()
    coVerify(exactly = 1) { circleRepo.getCircle("circle2") }
  }

  @Test
  fun activeCircleChange_uploadsToTheNewCircle() {
    stubProfile(listOf("circle1", "circle2"))
    val activeCircleId = MutableStateFlow<String?>("circle1")
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1", "circle2")) } returns
        activeCircleId
    val secondCircle = fakeCircle(circleId = "circle2")
    coEvery { circleRepo.getCircle("circle2") } returns Result.success(secondCircle)

    val viewModel = createViewModel()
    assertSame(circle, viewModel.careCircle.value)

    activeCircleId.value = "circle2"

    assertSame(secondCircle, viewModel.careCircle.value)
    coVerify(exactly = 1) { circleRepo.getCircle("circle2") }
    viewModel.setContent(contentFile)
    viewModel.setDescription("A description")
    viewModel.setDate(MemoryDate(2024, Month.MAY, 12))
    viewModel.uploadMedia()
    coVerify(exactly = 1) { mediaRepo.addMedia(secondCircle, any(), any()) }
    coVerify(exactly = 0) { mediaRepo.addMedia(circle, any(), any()) }
  }

  @Test
  fun activeCircleChange_blocksUploadWhileTheNewCircleLoads() {
    stubProfile(listOf("circle1", "circle2"))
    val activeCircleId = MutableStateFlow<String?>("circle1")
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1", "circle2")) } returns
        activeCircleId
    val secondCircle = fakeCircle(circleId = "circle2")
    val secondCircleLoad = CompletableDeferred<Result<CareCircle>>()
    coEvery { circleRepo.getCircle("circle2") } coAnswers { secondCircleLoad.await() }
    val viewModel = readyViewModel()
    assertSame(circle, viewModel.careCircle.value)

    activeCircleId.value = "circle2"
    assertNull(viewModel.careCircle.value)
    viewModel.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.STILL_LOADING.messageRes,
        viewModel.uiState.value.common.errorMsgRes,
    )
    coVerify(exactly = 0) { mediaRepo.addMedia(any(), any(), any()) }

    secondCircleLoad.complete(Result.success(secondCircle))
    assertSame(secondCircle, viewModel.careCircle.value)
  }

  @Test
  fun missingActiveCircle_clearsThePreviousUploadDestination() {
    val activeCircleId = MutableStateFlow<String?>("circle1")
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1")) } returns activeCircleId
    val viewModel = createViewModel()
    assertSame(circle, viewModel.careCircle.value)

    activeCircleId.value = null

    assertNull(viewModel.careCircle.value)
    assertEquals(
        MediaViewModelErrorMessage.NOT_SET_CARE_CIRCLE.messageRes,
        viewModel.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun otherCirclesOfTheProfileAreNotRequested() {
    stubProfile(listOf("circle1", "circle2"))
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1", "circle2")) } returns
        flowOf("circle2")
    coEvery { circleRepo.getCircle("circle2") } returns Result.success(fakeCircle("circle2"))
    createViewModel()
    coVerify(exactly = 0) { circleRepo.getCircle("circle1") }
  }

  @Test
  fun missingUserSetsIdentityError() {
    signIn(null)
    assertEquals(
        MediaViewModelErrorMessage.UNVERIFIED.messageRes,
        createViewModel().uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun missingUserNeverRequestsTheProfile() {
    signIn(null)
    createViewModel()
    coVerify(exactly = 0) { profileRepo.getProfile(any()) }
  }

  @Test
  fun missingUserLeavesCircleNull() {
    signIn(null)
    assertNull(createViewModel().careCircle.value)
  }

  @Test
  fun profileFailureSetsProfileError() {
    coEvery { profileRepo.getProfile(any()) } returns Result.failure(IOException("boom"))
    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_LOAD_PROFILE_ID.messageRes,
        createViewModel().uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun profileFailureNeverRequestsTheCircle() {
    coEvery { profileRepo.getProfile(any()) } returns Result.failure(IOException("boom"))
    createViewModel()
    coVerify(exactly = 0) { circleRepo.getCircle(any()) }
  }

  @Test
  fun missingProfileSetsCircleNotSetUpError() {
    stubProfile(null)
    assertEquals(
        MediaViewModelErrorMessage.NOT_SET_CARE_CIRCLE.messageRes,
        createViewModel().uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun profileWithoutCircleIdSetsCircleNotSetUpError() {
    stubProfile(emptyList())
    assertEquals(
        MediaViewModelErrorMessage.NOT_SET_CARE_CIRCLE.messageRes,
        createViewModel().uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun profileWithoutCircleIdNeverRequestsTheCircle() {
    stubProfile(emptyList())
    createViewModel()
    coVerify(exactly = 0) { circleRepo.getCircle(any()) }
  }

  @Test
  fun circleFailureSetsCircleError() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("boom"))
    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_LOAD_CARE_CIRCLE.messageRes,
        createViewModel().uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun circleFailureLeavesCircleNull() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("boom"))
    assertNull(createViewModel().careCircle.value)
  }

  // ---------- isLoadingPeople ----------

  @Test
  fun isLoadingPeople_staysTrueUntilTheCircleAndEveryMemberProfileAreRead() {
    val circleReply = CompletableDeferred<Result<CareCircle>>()
    val profileReply = CompletableDeferred<Result<UserProfile?>>()
    coEvery { circleRepo.getCircle("circle1") } coAnswers { circleReply.await() }
    coEvery { profileRepo.getProfile("member1") } coAnswers { profileReply.await() }
    val vm = createViewModel()
    assertTrue(vm.isLoadingPeople.value)

    circleReply.complete(Result.success(fakeCircle(members = listOf("member1"))))
    // The circle is there, but a member could still be added to the choices
    assertTrue(vm.isLoadingPeople.value)

    profileReply.complete(Result.failure(IOException("boom")))
    assertFalse(vm.isLoadingPeople.value)
  }

  @Test
  fun isLoadingPeople_endsWhenTheCircleFailsToLoad() {
    val circleReply = CompletableDeferred<Result<CareCircle>>()
    coEvery { circleRepo.getCircle("circle1") } coAnswers { circleReply.await() }
    val vm = createViewModel()
    assertTrue(vm.isLoadingPeople.value)

    circleReply.complete(Result.failure(IOException("boom")))

    assertFalse(vm.isLoadingPeople.value)
  }

  @Test
  fun isLoadingPeople_endsWhenNoCircleCanBeLoaded() {
    signIn(null)
    assertFalse(createViewModel().isLoadingPeople.value)

    signIn("user1")
    coEvery { profileRepo.getProfile(any()) } returns Result.failure(IOException("boom"))
    assertFalse(createViewModel().isLoadingPeople.value)

    stubProfile(null)
    assertFalse(createViewModel().isLoadingPeople.value)

    stubProfile(listOf("circle1"))
    every { activeCircleRepo.activeCircleId(any(), any()) } returns flowOf(null)
    assertFalse(createViewModel().isLoadingPeople.value)
  }

  @Test
  fun isLoadingPeople_isTrueAgainWhileANewActiveCircleLoads() {
    stubProfile(listOf("circle1", "circle2"))
    val activeCircleId = MutableStateFlow<String?>("circle1")
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1", "circle2")) } returns
        activeCircleId
    val secondCircleLoad = CompletableDeferred<Result<CareCircle>>()
    coEvery { circleRepo.getCircle("circle2") } coAnswers { secondCircleLoad.await() }
    val vm = createViewModel()
    assertFalse(vm.isLoadingPeople.value)

    activeCircleId.value = "circle2"
    assertTrue(vm.isLoadingPeople.value)

    secondCircleLoad.complete(Result.success(fakeCircle(circleId = "circle2")))
    assertFalse(vm.isLoadingPeople.value)
  }

  // ---------- simple setters ----------

  @Test
  fun setDescriptionUpdatesState() {
    val vm = createViewModel()
    vm.setDescription("Grandma's birthday")
    assertEquals("Grandma's birthday", vm.uiState.value.common.description)
  }

  @Test
  fun setDateUpdatesState() {
    val vm = createViewModel()
    val date = MemoryDate(2026, Month.OCTOBER, 14)
    vm.setDate(date)
    assertEquals(date, vm.uiState.value.common.date)
  }

  @Test
  fun setErrorMsgUpdatesState() {
    val vm = createViewModel()
    vm.setErrorMsg(R.string.uploadMediaErrorAddPerson)
    assertEquals(R.string.uploadMediaErrorAddPerson, vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun clearErrorMsgResetsError() {
    val vm = createViewModel()
    vm.setErrorMsg(R.string.uploadMediaErrorAddPerson)
    vm.clearErrorMsg()
    assertNull(vm.uiState.value.common.errorMsgRes)
  }

  // ---------- toggleShownId ----------

  @Test
  fun toggleShownIdAddsUnknownId() {
    val vm = createViewModel()
    vm.toggleShownId("new_id")
    assertTrue("new_id" in vm.uiState.value.common.shownIds)
  }

  @Test
  fun toggleShownIdRemovesExistingId() {
    val vm = createViewModel()
    vm.toggleShownId("new_id")
    vm.toggleShownId("new_id")
    assertFalse("new_id" in vm.uiState.value.common.shownIds)
  }

  // ---------- onPersonAdded ----------

  private val bob = Person(id = "bob", firstName = "Bob", lastName = "Martin")

  @Test
  fun addedPersonIsInsertedIntoTheCircle() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onPersonAdded(bob)
    assertEquals(bob, vm.careCircle.value?.people?.get("bob"))
  }

  @Test
  fun addedPersonIsTagged() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onPersonAdded(bob)
    assertTrue("bob" in vm.uiState.value.common.shownIds)
  }

  @Test
  fun addedPersonKeepsTheOtherTags() {
    loadCircle(CareCircle(id = "circle1", people = mapOf("p1" to Person(id = "p1"))))
    val vm = createViewModel()
    vm.toggleShownId("p1")
    vm.onPersonAdded(bob)
    assertEquals(setOf("p1", "bob"), vm.uiState.value.common.shownIds)
  }

  @Test
  fun addedPersonAppearsInTheChipsByName() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onPersonAdded(bob)
    assertEquals(UiText.Dynamic("Bob"), vm.involvedOptions.value["bob"])
  }

  @Test
  fun addedPersonIsSavedWithTheMedia() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = readyViewModel()
    vm.onPersonAdded(bob)
    vm.uploadMedia()
    assertEquals(listOf("bob"), captureUploadedItem().shownIds)
  }

  @Test
  fun personWithoutIdIsRefused() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    val result = vm.onPersonAdded(bob.copy(id = ""))
    assertEquals(
        MediaViewModelErrorMessage.PERSON_WITHOUT_ID,
        (result.exceptionOrNull() as? PersonNotTaggedException)?.error,
    )
    assertTrue(vm.uiState.value.common.shownIds.isEmpty())
    assertTrue(vm.careCircle.value?.people.orEmpty().isEmpty())
  }

  @Test
  fun addedPersonIsRefusedWhenTheCircleFailedToLoad() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("boom"))
    val vm = createViewModel()
    val result = vm.onPersonAdded(bob)
    assertEquals(
        MediaViewModelErrorMessage.CANNOT_TAG_PERSON,
        (result.exceptionOrNull() as? PersonNotTaggedException)?.error,
    )
    assertTrue(vm.uiState.value.common.shownIds.isEmpty())
  }

  @Test
  fun personAddedWhileTheCircleLoadsIsKeptWhenItArrives() {
    val circleReply = CompletableDeferred<Result<CareCircle>>()
    coEvery { circleRepo.getCircle("circle1") } coAnswers { circleReply.await() }
    val vm = readyViewModel()

    assertTrue(vm.onPersonAdded(bob).isSuccess)
    // the server's reply was read before bob was saved, so it does not contain him
    circleReply.complete(Result.success(CareCircle(id = "circle1")))

    assertEquals(bob, vm.careCircle.value?.people?.get("bob"))
    assertEquals(UiText.Dynamic("Bob"), vm.involvedOptions.value["bob"])
    vm.uploadMedia()
    assertEquals(listOf("bob"), captureUploadedItem().shownIds)
  }

  // ---------- involvedOptions ----------

  @Test
  fun involvedOptionsIsEmptyWhenCircleFailsToLoad() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("boom"))
    assertTrue(createViewModel().involvedOptions.value.isEmpty())
  }

  @Test
  fun involvedOptionsUsesNicknameWhenPresent() {
    val person = fakePerson("Nana", "Anne", "Dupont")
    coEvery { circleRepo.getCircle("circle1") } returns
        Result.success(fakeCircle(people = mapOf("p1" to person)))
    assertEquals(UiText.Dynamic("Nana"), createViewModel().involvedOptions.value["p1"])
  }

  @Test
  fun involvedOptionsFallsBackToFirstNameWhenNicknameBlank() {
    val person = fakePerson("  ", "Anne", "Dupont")
    coEvery { circleRepo.getCircle("circle1") } returns
        Result.success(fakeCircle(people = mapOf("p1" to person)))
    assertEquals(UiText.Dynamic("Anne"), createViewModel().involvedOptions.value["p1"])
  }

  @Test
  fun involvedOptionsFallsBackToFirstNameWhenNicknameNull() {
    val person = fakePerson(null, "Anne", "Dupont")
    coEvery { circleRepo.getCircle("circle1") } returns
        Result.success(fakeCircle(people = mapOf("p1" to person)))
    assertEquals(UiText.Dynamic("Anne"), createViewModel().involvedOptions.value["p1"])
  }

  @Test
  fun involvedOptionsLabelsMembersWithTheirProfileName() {
    stubMemberProfile("member1", Person(id = "member1", firstName = "Marie", lastName = "Curie"))
    loadCircle(fakeCircle(members = listOf("member1")))
    assertEquals(UiText.Dynamic("Marie"), createViewModel().involvedOptions.value["member1"])
  }

  @Test
  fun involvedOptionsWaitsForEveryMemberProfile() {
    val profileReply = CompletableDeferred<Result<UserProfile?>>()
    stubMemberProfile("member1", Person(firstName = "Marie"))
    coEvery { profileRepo.getProfile("member2") } coAnswers { profileReply.await() }
    loadCircle(
        fakeCircle(
            members = listOf("member1", "member2"),
            people = mapOf("p1" to fakePerson(null, "Anne", "Dupont")),
        )
    )
    val vm = createViewModel()

    assertTrue(vm.involvedOptions.value.isEmpty())
    profileReply.complete(Result.failure(IOException("boom")))
    assertEquals(
        mapOf(
            "member1" to UiText.Dynamic("Marie"),
            "member2" to unknownMemberLabel(1),
            "p1" to UiText.Dynamic("Anne"),
        ),
        vm.involvedOptions.value,
    )
  }

  @Test
  fun involvedOptionsRequestsEachMemberProfile() {
    stubMemberProfile("member1", Person(firstName = "Marie"))
    stubMemberProfile("member2", Person(firstName = "Pierre"))
    loadCircle(fakeCircle(members = listOf("member1", "member2")))
    createViewModel()
    coVerify(exactly = 1) { profileRepo.getProfile("member1") }
    coVerify(exactly = 1) { profileRepo.getProfile("member2") }
  }

  @Test
  fun involvedOptionsNumbersUnreadableMembers() {
    coEvery { profileRepo.getProfile("member1") } returns Result.failure(IOException("boom"))
    coEvery { profileRepo.getProfile("member2") } returns Result.failure(IOException("boom"))
    loadCircle(fakeCircle(members = listOf("member1", "member2")))
    assertEquals(
        mapOf("member1" to unknownMemberLabel(1), "member2" to unknownMemberLabel(2)),
        createViewModel().involvedOptions.value,
    )
  }

  @Test
  fun involvedOptionsUsesTheViewerNicknameOfAnUnreadableMember() {
    coEvery { profileRepo.getProfile("member1") } returns Result.failure(IOException("boom"))
    loadCircle(
        fakeCircle(
            members = listOf("member1"),
            viewerNicknames = mapOf("user1" to mapOf("member1" to "Dad")),
        )
    )
    assertEquals(UiText.Dynamic("Dad"), createViewModel().involvedOptions.value["member1"])
  }

  @Test
  fun involvedOptionsListsMembersAndPeopleTogether() {
    stubMemberProfile("member1", Person(firstName = "Marie"))
    loadCircle(
        fakeCircle(
            members = listOf("member1"),
            people = mapOf("p1" to fakePerson(null, "Anne", "Dupont")),
        )
    )
    assertEquals(setOf("member1", "p1"), createViewModel().involvedOptions.value.keys)
  }

  @Test
  fun involvedOptionsPrefersTheViewerOwnNickname() {
    loadCircle(
        fakeCircle(
            people = mapOf("p1" to fakePerson("Nana", "Anne", "Dupont")),
            viewerNicknames = mapOf("user1" to mapOf("p1" to "Granny")),
        )
    )
    assertEquals(UiText.Dynamic("Granny"), createViewModel().involvedOptions.value["p1"])
  }

  @Test
  fun involvedOptionsIgnoresOtherViewersNicknames() {
    loadCircle(
        fakeCircle(
            people = mapOf("p1" to fakePerson("Nana", "Anne", "Dupont")),
            viewerNicknames = mapOf("someoneElse" to mapOf("p1" to "Granny")),
        )
    )
    assertEquals(UiText.Dynamic("Nana"), createViewModel().involvedOptions.value["p1"])
  }

  @Test
  fun involvedOptionsPassesNullViewerUidWhenCurrentUserBecomesNull() {
    val activeCircleId = MutableStateFlow<String?>("circle1")
    stubProfile(listOf("circle1", "circle2"))
    every { activeCircleRepo.activeCircleId("user1", listOf("circle1", "circle2")) } returns
        activeCircleId
    loadCircle(
        fakeCircle(people = mapOf("p1" to fakePerson("Nana", "Anne", "Dupont"))),
    )
    coEvery { circleRepo.getCircle("circle2") } returns
        Result.success(
            fakeCircle(
                "circle2",
                people = mapOf("p2" to fakePerson(null, "Bob", "")),
                // Nickname only applies when viewer is user1; null viewer must ignore it.
                viewerNicknames = mapOf("user1" to mapOf("p2" to "Bobby")),
            )
        )

    val vm = createViewModel()
    assertEquals(UiText.Dynamic("Nana"), vm.involvedOptions.value["p1"])

    // Sign out, then switch circles so combine re-runs uploadPeopleOptions with a null viewer.
    signIn(null)
    activeCircleId.value = "circle2"

    assertEquals(UiText.Dynamic("Bob"), vm.involvedOptions.value["p2"])
  }

  // ---------- upload: guards ----------

  @Test
  fun uploadWithoutUserSetsIdentityError() {
    val vm = readyViewModel()
    signIn(null)
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.UNVERIFIED.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun uploadWithoutLoadedCircleAsksToRetry() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("boom"))
    val vm = readyViewModel()
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.STILL_LOADING.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun uploadWithoutContentReportsTheContentError() {
    val vm = createViewModel()
    vm.uploadMedia()
    assertEquals(FakeMediaViewModel.CONTENT_MISSING, vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun uploadWithoutContentNeverCallsRepository() {
    createViewModel().uploadMedia()
    coVerify(exactly = 0) { mediaRepo.addMedia(any(), any(), any()) }
  }

  // ---------- upload: success ----------

  @Test
  fun successfulUploadEmitsUploadedEvent() = runTest {
    val vm = readyViewModel()

    vm.uploadMedia()

    assertEquals(MediaEvent.Uploaded, vm.events.first())
  }

  @Test
  fun successfulUploadClearsUploadingFlag() {
    val vm = readyViewModel()
    vm.uploadMedia()
    assertFalse(vm.uiState.value.common.isUploading)
  }

  @Test
  fun successfulUploadHasNoError() {
    val vm = readyViewModel()
    vm.uploadMedia()
    assertNull(vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun successfulUploadCallsRepositoryOnce() {
    readyViewModel().uploadMedia()
    coVerify(exactly = 1) { mediaRepo.addMedia(any(), any(), any()) }
  }

  @Test
  fun successfulUploadSendsTheLoadedCircle() {
    readyViewModel().uploadMedia()
    coVerify { mediaRepo.addMedia(circle, any(), any()) }
  }

  @Test
  fun successfulUploadSendsTheFileOfTheContent() {
    readyViewModel().uploadMedia()
    coVerify { mediaRepo.addMedia(any(), any(), contentFile) }
  }

  @Test
  fun uploadedItemHasAuthorId() {
    readyViewModel().uploadMedia()
    assertEquals("user1", captureUploadedItem().authorId)
  }

  @Test
  fun uploadedItemHasDescription() {
    val vm = readyViewModel()
    vm.setDescription("Beach day")
    vm.uploadMedia()
    assertEquals("Beach day", captureUploadedItem().description)
  }

  @Test
  fun uploadedItemHasTaggedPeople() {
    loadCircle(fakeCircle(people = mapOf("p1" to fakePerson(null, "Anne", "Dupont"))))
    val vm = readyViewModel()
    vm.toggleShownId("p1")
    vm.uploadMedia()
    assertEquals(listOf("p1"), captureUploadedItem().shownIds)
  }

  @Test
  fun uploadedItemHasTaggedMembersAndPeople() {
    stubMemberProfile("member1", Person(firstName = "Marie"))
    loadCircle(
        fakeCircle(
            members = listOf("member1"),
            people = mapOf("p1" to fakePerson(null, "Anne", "Dupont")),
        )
    )
    val vm = readyViewModel()
    vm.toggleShownId("member1")
    vm.toggleShownId("p1")
    vm.uploadMedia()
    assertEquals(setOf("member1", "p1"), captureUploadedItem().shownIds.toSet())
  }

  @Test
  fun uploadedItemDropsIdsNotInTheCircle() {
    loadCircle(fakeCircle(people = mapOf("p1" to fakePerson(null, "Anne", "Dupont"))))
    val vm = readyViewModel()
    vm.toggleShownId("p1")
    vm.toggleShownId("removed")
    vm.uploadMedia()
    assertEquals(listOf("p1"), captureUploadedItem().shownIds)
  }

  @Test
  fun deselectedPersonIsNotUploaded() {
    loadCircle(fakeCircle(people = mapOf("p1" to fakePerson(null, "Anne", "Dupont"))))
    val vm = readyViewModel()
    vm.toggleShownId("p1")
    vm.toggleShownId("p1")
    vm.uploadMedia()
    assertTrue(captureUploadedItem().shownIds.isEmpty())
  }

  // ---------- upload: failure ----------

  @Test
  fun failedUploadReportsErrorMessage() {
    coEvery { mediaRepo.addMedia(any(), any(), any()) } returns Result.failure(IOException("boom"))
    val vm = readyViewModel()
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.UNKNOWN_ERROR.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun failedUploadWithoutMessageReportsUnknownError() {
    coEvery { mediaRepo.addMedia(any(), any(), any()) } returns Result.failure(IOException())
    val vm = readyViewModel()
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.UNKNOWN_ERROR.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun failedUploadClearsUploadingFlag() {
    coEvery { mediaRepo.addMedia(any(), any(), any()) } returns Result.failure(IOException("boom"))
    val vm = readyViewModel()
    vm.uploadMedia()
    assertFalse(vm.uiState.value.common.isUploading)
  }

  @Test
  fun failedUploadDoesNotEmitUploadedEvent() = runTest {
    coEvery { mediaRepo.addMedia(any(), any(), any()) } returns Result.failure(IOException("boom"))
    val vm = readyViewModel()

    vm.uploadMedia()

    assertNull(withTimeoutOrNull(100.milliseconds) { vm.events.first() })
  }

  // ---------- upload: validation ----------

  @Test
  fun blankDescriptionReportsDescriptionEmptyError() {
    val vm = readyViewModel(description = "   ")
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.DESCRIPTION_EMPTY.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun blankDescriptionDoesNotCallRepository() {
    readyViewModel(description = "   ").uploadMedia()
    coVerify(exactly = 0) { mediaRepo.addMedia(any(), any(), any()) }
  }

  @Test
  fun missingDateReportsSelectDateError() {
    val vm = readyViewModel(date = null)
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.SELECT_DATE.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun missingDateDoesNotCallRepository() {
    readyViewModel(date = null).uploadMedia()
    coVerify(exactly = 0) { mediaRepo.addMedia(any(), any(), any()) }
  }

  @Test
  fun invalidUploadDoesNotStartUploading() {
    val vm = readyViewModel(description = "   ")
    vm.uploadMedia()
    assertFalse(vm.uiState.value.common.isUploading)
  }

  // ---------- upload: item content ----------

  @Test
  fun uploadedItemHasDate() {
    val date = MemoryDate(2024, Month.MAY, 12)
    readyViewModel(date = date).uploadMedia()
    assertEquals(date, captureUploadedItem().date)
  }

  // ---------- place search ----------

  @Test
  fun initialStateHasNoPlace() {
    val state = createViewModel().uiState.value.common
    assertEquals("", state.location.query)
    assertTrue(state.location.suggestions.isEmpty())
    assertNull(state.location.pickedPlace)
  }

  @Test
  fun typedPlaceIsSearchedAfterAPause() {
    val vm = createViewModel()
    vm.setPlaceQuery("Lausanne")
    coVerify(exactly = 0) { placeRepo.searchNear(any(), any()) }

    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 1) { placeRepo.searchNear("Lausanne", any()) }
    assertEquals(listOf(FoundPlace(lausanne)), vm.uiState.value.common.location.suggestions)
  }

  @Test
  fun eachPlaceFoundKeepsItsNameAndAddress_searchingAroundNothing() {
    val migros = lausanne.copy(placeName = "Migros")
    coEvery { placeRepo.searchNear(any(), any()) } returns
        Result.success(listOf(FoundPlace(migros, LAUSANNE_ADDRESS), FoundPlace(geneva)))
    val vm = createViewModel()

    vm.searchPlace("Migros")

    assertEquals(
        listOf(FoundPlace(migros, LAUSANNE_ADDRESS), FoundPlace(geneva)),
        vm.uiState.value.common.location.suggestions,
    )
    coVerify(exactly = 1) { placeRepo.searchNear("Migros", null) }
  }

  @Test
  fun fastTypingSearchesOnlyTheLastText() {
    val vm = createViewModel()
    vm.setPlaceQuery("Lau")
    vm.setPlaceQuery("Lausa")
    vm.searchPlace("Lausanne")

    coVerify(exactly = 1) { placeRepo.searchNear(any(), any()) }
    coVerify { placeRepo.searchNear("Lausanne", any()) }
  }

  @Test
  fun blankPlaceQueryClearsSuggestionsWithoutSearching() {
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.searchPlace("  ")

    assertTrue(vm.uiState.value.common.location.suggestions.isEmpty())
    coVerify(exactly = 1) { placeRepo.searchNear(any(), any()) }
  }

  @Test
  fun failedPlaceSearchShowsNoSuggestionsAndLeavesTheErrorMessageAlone() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.searchPlace("Lausanne")

    assertNull(vm.uiState.value.common.errorMsgRes)
    assertTrue(vm.uiState.value.common.location.suggestions.isEmpty())

    // a pending upload error isn't replaced by a search failure
    vm.uploadMedia()
    vm.searchPlace("Geneva")
    assertEquals(FakeMediaViewModel.CONTENT_MISSING, vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun selectPlaceKeepsTheRealPlaceAndShowsItsName() {
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.selectPlace(FoundPlace(lausanne))

    val state = vm.uiState.value.common
    assertEquals(lausanne, state.location.pickedPlace)
    assertEquals("Lausanne, Switzerland", state.location.query)
    assertTrue(state.location.suggestions.isEmpty())
  }

  @Test
  fun selectPlaceIgnoresAPlaceWithoutCoordinates() {
    val vm = createViewModel()
    vm.selectPlace(FoundPlace(GeoLocation(placeName = "Grandma's house")))
    assertNull(vm.uiState.value.common.location.pickedPlace)
  }

  @Test
  fun selectPlaceIgnoresAPlaceWithOnlyALatitude() {
    val vm = createViewModel()
    vm.selectPlace(FoundPlace(GeoLocation(lat = 46.52, placeName = "Lausanne")))
    assertNull(vm.uiState.value.common.location.pickedPlace)
  }

  @Test
  fun aPickedPlaceWithoutNameLeavesTheFieldEmpty() {
    val vm = createViewModel()
    vm.searchPlace("46.52, 6.63")
    vm.selectPlace(FoundPlace(GeoLocation(lat = 46.52, lng = 6.63)))

    assertEquals("", vm.uiState.value.common.location.query)
    assertTrue(vm.uiState.value.common.location.hasValidPlace)
  }

  @Test
  fun retryAfterAFailedSearchSearchesTheSameTextAgain() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.searchPlace("Lausanne")

    coEvery { placeRepo.searchNear(any(), any()) } returns Result.success(listOf(lausanne).found())
    vm.retryPlaceSearch()
    assertTrue(vm.uiState.value.common.location.isSearching)
    assertFalse(vm.uiState.value.common.location.searchFailed)

    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 2) { placeRepo.searchNear("Lausanne", any()) }
    assertEquals(listOf(FoundPlace(lausanne)), vm.uiState.value.common.location.suggestions)
    assertFalse(vm.uiState.value.common.location.isSearching)
  }

  @Test
  fun retryThatFailsAgainIsFlaggedAgain() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.retryPlaceSearch()
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 2) { placeRepo.searchNear("Lausanne", any()) }
    assertTrue(vm.uiState.value.common.location.searchFailed)
    assertFalse(vm.uiState.value.common.location.isSearching)
  }

  @Test
  fun retryWithoutAFailedSearchDoesNothing() {
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.retryPlaceSearch()
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 1) { placeRepo.searchNear(any(), any()) }
    assertFalse(vm.uiState.value.common.location.isSearching)
  }

  @Test
  fun typingAfterPickingAPlaceDropsIt() {
    val vm = createViewModel()
    vm.selectPlace(FoundPlace(lausanne))
    vm.setPlaceQuery("Grandma's house")
    assertNull(vm.uiState.value.common.location.pickedPlace)
  }

  @Test
  fun placeSearchIsInProgressUntilItsResultsArrive() {
    val vm = createViewModel()
    vm.setPlaceQuery("Lausanne")
    assertTrue(vm.uiState.value.common.location.isSearching)

    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.common.location.isSearching)
  }

  @Test
  fun aSearchWithNoResultsIsNotInProgress() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.success(emptyList())
    val vm = createViewModel()
    vm.searchPlace("Grandma's house")

    assertFalse(vm.uiState.value.common.location.isSearching)
    assertTrue(vm.uiState.value.common.location.suggestions.isEmpty())
  }

  @Test
  fun failedOrClearedOrPickedSearchIsNotInProgress() {
    val vm = createViewModel()
    vm.setPlaceQuery("Lausanne")
    vm.setPlaceQuery("")
    assertFalse(vm.uiState.value.common.location.isSearching)

    vm.setPlaceQuery("Lausanne")
    vm.selectPlace(FoundPlace(lausanne))
    assertFalse(vm.uiState.value.common.location.isSearching)

    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    vm.searchPlace("Geneva")
    assertFalse(vm.uiState.value.common.location.isSearching)
  }

  @Test
  fun uploadedItemHasThePickedPlaceWithItsCoordinates() {
    val vm = readyViewModel()
    vm.searchPlace("Lausanne")
    vm.selectPlace(FoundPlace(lausanne))
    vm.uploadMedia()
    assertEquals(lausanne, captureUploadedItem().location)
  }

  @Test
  fun uploadedItemHasNoLocationWhenNoPlaceIsTyped() {
    readyViewModel().uploadMedia()
    assertNull(captureUploadedItem().location)
  }

  @Test
  fun typedButUnpickedPlaceBlocksTheUpload() {
    val vm = readyViewModel()
    vm.searchPlace("Grandma's house")

    vm.uploadMedia()

    assertEquals(
        MediaViewModelErrorMessage.PICK_A_PLACE.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
    coVerify(exactly = 0) { mediaRepo.addMedia(any(), any(), any()) }
  }

  private val geneva = GeoLocation(lat = 46.2, lng = 6.14, placeName = "Geneva, Switzerland")

  @Test
  fun aQueryTooShortIsNotSearched() {
    val vm = createViewModel()
    vm.searchPlace("La")

    coVerify(exactly = 0) { placeRepo.searchNear(any(), any()) }
    assertFalse(vm.uiState.value.common.location.isSearching)
    assertTrue(vm.uiState.value.common.location.suggestions.isEmpty())
  }

  @Test
  fun shorteningAQueryBelowTheMinimumClearsItsSuggestions() {
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.searchPlace("La")

    assertTrue(vm.uiState.value.common.location.suggestions.isEmpty())
    coVerify(exactly = 1) { placeRepo.searchNear(any(), any()) }
  }

  @Test
  fun aNewerQueryReplacesTheSearchStillRunning() {
    coEvery { placeRepo.searchNear("Lausanne", any()) } coAnswers
        {
          delay(SLOW_SEARCH)
          Result.success(listOf(lausanne).found())
        }
    coEvery { placeRepo.searchNear("Geneva", any()) } returns Result.success(listOf(geneva).found())
    val vm = createViewModel()
    vm.setPlaceQuery("Lausanne")
    testDispatcher.scheduler.advanceTimeBy(AFTER_DEBOUNCE) // Lausanne's search is running

    vm.searchPlace("Geneva")

    assertEquals(listOf(FoundPlace(geneva)), vm.uiState.value.common.location.suggestions)
  }

  @Test
  fun aResultArrivingAfterAPlaceIsPickedIsIgnored() {
    coEvery { placeRepo.searchNear(any(), any()) } coAnswers
        {
          delay(SLOW_SEARCH)
          Result.success(listOf(lausanne).found())
        }
    val vm = createViewModel()
    vm.setPlaceQuery("Lausanne")
    testDispatcher.scheduler.advanceTimeBy(AFTER_DEBOUNCE) // the search is running
    vm.selectPlace(FoundPlace(geneva))

    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(geneva, vm.uiState.value.common.location.pickedPlace)
    assertTrue(vm.uiState.value.common.location.suggestions.isEmpty())
  }

  @Test
  fun typingTheSameTextAgainAfterPickingSearchesAgain() {
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.selectPlace(FoundPlace(lausanne))
    vm.searchPlace("Lausanne")

    coVerify(exactly = 2) { placeRepo.searchNear("Lausanne", any()) }
    assertFalse(vm.uiState.value.common.location.isSearching)
    assertEquals(listOf(FoundPlace(lausanne)), vm.uiState.value.common.location.suggestions)
  }

  @Test
  fun anUnchangedQueryDoesNotLookLikeASearch() {
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.setPlaceQuery("Lausanne")

    assertFalse(vm.uiState.value.common.location.isSearching)
  }

  @Test
  fun failedPlaceSearchIsFlaggedSoTheScreenCanTellItFromNoResults() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.searchPlace("Lausanne")

    assertTrue(vm.uiState.value.common.location.searchFailed)
  }

  @Test
  fun aNewQueryClearsThePreviousSearchFailure() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.searchPlace("Lausanne")

    coEvery { placeRepo.searchNear(any(), any()) } returns Result.success(emptyList())
    vm.searchPlace("Grandma's house")

    assertFalse(vm.uiState.value.common.location.searchFailed)
  }

  @Test
  fun pickingAPlaceClearsThePreviousSearchFailure() {
    coEvery { placeRepo.searchNear(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.searchPlace("Lausanne")
    vm.selectPlace(FoundPlace(lausanne))

    assertFalse(vm.uiState.value.common.location.searchFailed)
  }

  @Test
  fun uploadReportsTheFirstMissingThing() {
    val vm = createViewModel() // no content, no description, no date
    vm.uploadMedia()
    assertEquals(FakeMediaViewModel.CONTENT_MISSING, vm.uiState.value.common.errorMsgRes)
  }

  // ---------- saved places ----------

  private val home = Place(id = "home", name = "Home", location = GeoLocation(46.5, 6.6))
  private val doctor = Place(id = "doctor", name = "Dr. Martin", location = GeoLocation(46.2, 6.1))
  private val unmapped = Place(id = "old", name = "Old house") // no coordinates
  private val halfMapped = Place(id = "lake", name = "Lake", location = GeoLocation(lat = 46.4))

  private fun circleWithPlaces(vararg places: Place) {
    circle = fakeCircle(places = places.associateBy { it.id })
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
  }

  @Test
  fun placeOptionsAreEmptyWithoutCircle() {
    coEvery { circleRepo.getCircle("circle1") } returns Result.failure(IOException("offline"))
    assertTrue(createViewModel().placeOptions.value.isEmpty())
  }

  @Test
  fun placeOptionsListSavedPlacesByName() {
    circleWithPlaces(home, doctor)
    assertEquals(
        mapOf("home" to "Home", "doctor" to "Dr. Martin"),
        createViewModel().placeOptions.value,
    )
  }

  @Test
  fun placeOptionsLeaveOutPlacesWithoutCoordinates() {
    circleWithPlaces(home, unmapped, halfMapped)
    assertEquals(mapOf("home" to "Home"), createViewModel().placeOptions.value)
  }

  @Test
  fun selectingASavedPlaceSetsItsLocationAndName() {
    circleWithPlaces(home)
    val vm = createViewModel()
    vm.selectPlace("home")

    val state = vm.uiState.value.common
    assertEquals(GeoLocation(46.5, 6.6, placeName = "Home"), state.location.pickedPlace)
    assertEquals("home", state.location.selectedPlaceId)
    assertEquals("Home", state.location.query)
    assertTrue(state.location.hasValidPlace)
  }

  @Test
  fun selectingTheSelectedSavedPlaceAgainDropsIt() {
    circleWithPlaces(home)
    val vm = createViewModel()
    vm.selectPlace("home")
    vm.selectPlace("home")

    val state = vm.uiState.value.common
    assertNull(state.location.pickedPlace)
    assertNull(state.location.selectedPlaceId)
    assertEquals("", state.location.query)
  }

  @Test
  fun selectingAnotherSavedPlaceReplacesTheFirst() {
    circleWithPlaces(home, doctor)
    val vm = createViewModel()
    vm.selectPlace("home")
    vm.selectPlace("doctor")

    assertEquals("doctor", vm.uiState.value.common.location.selectedPlaceId)
    assertEquals("Dr. Martin", vm.uiState.value.common.location.pickedPlace?.placeName)
  }

  @Test
  fun selectingAnUnknownOrUnmappedSavedPlaceDoesNothing() {
    circleWithPlaces(unmapped)
    val vm = createViewModel()
    val initialState = vm.uiState.value
    vm.selectPlace("missing")
    vm.selectPlace("old")
    assertEquals(initialState, vm.uiState.value)
  }

  @Test
  fun typingAfterPickingASavedPlaceDropsIt() {
    circleWithPlaces(home)
    val vm = createViewModel()
    vm.selectPlace("home")
    vm.setPlaceQuery("Lau")

    assertNull(vm.uiState.value.common.location.pickedPlace)
    assertNull(vm.uiState.value.common.location.selectedPlaceId)
  }

  @Test
  fun pickingASuggestionAfterASavedPlaceUnselectsTheChip() {
    circleWithPlaces(home)
    val vm = createViewModel()
    vm.selectPlace("home")
    vm.selectPlace(FoundPlace(lausanne))

    assertNull(vm.uiState.value.common.location.selectedPlaceId)
    assertEquals(lausanne, vm.uiState.value.common.location.pickedPlace)
  }

  @Test
  fun uploadedItemHasThePickedSavedPlace() {
    circleWithPlaces(home)
    val vm = readyViewModel()
    vm.selectPlace("home")
    vm.uploadMedia()
    assertEquals(GeoLocation(46.5, 6.6, placeName = "Home"), captureUploadedItem().location)
  }

  @Test
  fun uploadInProgressDisablesFormAndIgnoresSecondSubmission() {
    val uploadReply = CompletableDeferred<Unit>()
    coEvery { mediaRepo.addMedia(any(), any(), any()) } coAnswers
        {
          Result.success(uploadReply.await())
        }
    val vm = readyViewModel()

    vm.uploadMedia()
    assertTrue(vm.uiState.value.common.isUploading)
    vm.uploadMedia()
    coVerify(exactly = 1) { mediaRepo.addMedia(any(), any(), any()) }

    uploadReply.complete(Unit)
    assertFalse(vm.uiState.value.common.isUploading)
  }

  // ---------- add person ----------

  @Test
  fun onAddPersonOpensDialog() {
    val vm = createViewModel()

    vm.onAddPerson()

    assertTrue(vm.uiState.value.common.isAddPersonOpen)
  }

  @Test
  fun dismissAddPersonClosesDialogAndClearsDraft() {
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")
    vm.setPersonNickname("Nana")

    vm.dismissAddPerson()

    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertEquals("", vm.uiState.value.common.personFirstName)
    assertEquals("", vm.uiState.value.common.personLastName)
    assertEquals("", vm.uiState.value.common.personNickname)
  }

  @Test
  fun addPersonSavesInCircleAndSelectsNewPerson() {
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(CareCircle(id = "circle1"))
    val saved = Person(id = "person1", firstName = "Anne", lastName = "Dupont")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")

    vm.addPerson()

    coVerify(exactly = 1) {
      circleRepo.addPerson("circle1", match { it.firstName == "Anne" && it.lastName == "Dupont" })
    }
    assertEquals(saved, vm.careCircle.value?.people?.get("person1"))
    assertEquals(UiText.Dynamic("Anne"), vm.involvedOptions.value["person1"])
    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertFalse(vm.uiState.value.common.isAddingPerson)
  }

  @Test
  fun blankPersonNameDoesNotCallRepository() {
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("  ")

    vm.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(
        MediaViewModelErrorMessage.FIRST_NAME_REQUIRED.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
    assertTrue(vm.uiState.value.common.isAddPersonOpen)
  }

  @Test
  fun personNameWithDigitsIsRefusedWithErrorUnderTheFieldAndNotSaved() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonNickname("Nana2")

    val common = vm.uiState.value.common
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), common.personNicknameError)
    assertNull(common.personFirstNameError)
    assertFalse(common.canAddPerson)

    vm.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(
        MediaViewModelErrorMessage.INVALID_PERSON_NAME.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun lastNameWithDigitsIsRefusedWithErrorUnderTheFieldAndNotSaved() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Smith2")

    val common = vm.uiState.value.common
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), common.personLastNameError)
    assertFalse(common.canAddPerson)
    assertFalse(common.arePersonNamesValid)

    vm.addPerson()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
  }

  @Test
  fun unfinishedPersonNameShowsItsErrorOnlyOnceAddIsTapped() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne-")

    assertNull(vm.uiState.value.common.personFirstNameError)
    assertTrue(vm.uiState.value.common.canAddPerson)

    vm.addPerson()

    val common = vm.uiState.value.common
    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), common.personFirstNameError)
    assertFalse(common.canAddPerson)
    assertTrue(common.isAddPersonOpen)

    vm.dismissAddPerson()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne-")

    assertNull(vm.uiState.value.common.personFirstNameError)
  }

  @Test
  fun typedTextStopsAtEachFieldsMaxLength() {
    val vm = createViewModel()

    vm.setDescription("a".repeat(InputValidation.DESCRIPTION_MAX_LENGTH + 1))
    vm.setPlaceQuery("b".repeat(InputValidation.PLACE_QUERY_MAX_LENGTH + 1))
    vm.setPersonFirstName("c".repeat(InputValidation.NAME_MAX_LENGTH + 1))

    val common = vm.uiState.value.common
    assertEquals(InputValidation.DESCRIPTION_MAX_LENGTH, common.description.length)
    assertEquals(InputValidation.PLACE_QUERY_MAX_LENGTH, common.location.query.length)
    assertEquals(InputValidation.NAME_MAX_LENGTH, common.personFirstName.length)
  }

  @Test
  fun descriptionIsSavedTrimmedAndWithoutControlCharacters() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = readyViewModel(description = "  Beach\u0000 day\r\nwith Nana \n")

    vm.uploadMedia()

    assertEquals("Beach day\nwith Nana", captureUploadedItem().description)
  }

  @Test
  fun failedAddPersonKeepsDraftAndReportsError() {
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson()

    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
    assertEquals("Anne", vm.uiState.value.common.personFirstName)
    assertTrue(vm.uiState.value.common.isAddPersonOpen)
    assertFalse(vm.uiState.value.common.isAddingPerson)
  }

  @Test
  fun addPersonWithoutLoadedCircleReportsRetryError() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("offline"))
    val vm = createViewModel()
    vm.setPersonFirstName("Anne")

    vm.addPerson()

    assertEquals(
        MediaViewModelErrorMessage.STILL_LOADING.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
  }

  @Test
  fun successfulAddPersonSendsAndClearsAllDraftFields() {
    loadCircle(CareCircle(id = "circle1"))
    val saved = Person(id = "person1", firstName = "Anne", lastName = "Dupont", nickname = "Nana")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.setPersonLastName("Dupont")
    vm.setPersonNickname("Nana")

    vm.addPerson()

    coVerify(exactly = 1) {
      circleRepo.addPerson(
          "circle1",
          match { it.firstName == "Anne" && it.lastName == "Dupont" && it.nickname == "Nana" },
      )
    }
    assertEquals("", vm.uiState.value.common.personFirstName)
    assertEquals("", vm.uiState.value.common.personLastName)
    assertEquals("", vm.uiState.value.common.personNickname)
    assertTrue("person1" in vm.uiState.value.common.shownIds)
  }

  @Test
  fun addPersonInProgressKeepsDialogOpenAndIgnoresSecondSubmission() {
    loadCircle(CareCircle(id = "circle1"))
    val personReply = CompletableDeferred<Result<Person>>()
    coEvery { circleRepo.addPerson(any(), any()) } coAnswers { personReply.await() }
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    assertTrue(vm.uiState.value.common.isAddingPerson)
    assertFalse(vm.uiState.value.common.canAddPerson)
    vm.dismissAddPerson()
    assertTrue(vm.uiState.value.common.isAddPersonOpen)
    assertEquals("Anne", vm.uiState.value.common.personFirstName)
    vm.addPerson()
    coVerify(exactly = 1) { circleRepo.addPerson(any(), any()) }

    personReply.complete(Result.success(Person(id = "person1", firstName = "Anne")))
    assertFalse(vm.uiState.value.common.isAddingPerson)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
  }

  @Test
  fun addPersonFailureWithoutMessageUsesFallbackError() {
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.failure(IOException())
    val vm = createViewModel()
    vm.setPersonFirstName("Anne")

    vm.addPerson()

    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
    assertFalse(vm.uiState.value.common.isAddingPerson)
  }

  @Test
  fun thrownAddPersonFailureClearsSavingStateAndKeepsDraft() {
    coEvery { circleRepo.addPerson(any(), any()) } throws IOException("broken")
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson()

    assertEquals(
        MediaViewModelErrorMessage.COULD_NOT_ADD_PERSON.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
    assertEquals("Anne", vm.uiState.value.common.personFirstName)
    assertTrue(vm.uiState.value.common.isAddPersonOpen)
    assertFalse(vm.uiState.value.common.isAddingPerson)
  }

  // ---------- add-person optional photo draft ----------

  @Test
  fun galleryDraftShowsPreviewAndClearsBusy() {
    val file = folder.newFile("gallery-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.onAddPerson()

    assertTrue(vm.onOpenPersonGallery())
    assertTrue(vm.uiState.value.common.isPersonPhotoBusy)
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
  }

  @Test
  fun cameraDraftShowsPreviewAndClearsBusy() {
    val file = folder.newFile("camera-draft.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val requests = mutableListOf<String>()
    val vm = createViewModel(capturedPictureSource = camera)
    val collectJob =
        CoroutineScope(testDispatcher).launch {
          vm.personCaptureRequests.collect { requests += it }
        }
    vm.capturePersonPhoto(camera, saved = true)
    collectJob.cancel()

    assertEquals(listOf("content://capture/1"), requests)
    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
  }

  @Test
  fun secondGalleryDraftReplacesPreviewAndDeletesTheFirstFile() {
    val first = folder.newFile("first-draft.jpg")
    val second = folder.newFile("second-draft.jpg")
    val vm =
        createViewModel(
            pictureReader =
                SelectedPictureReader { uri ->
                  pickedImage(if (uri.endsWith("1")) first else second)
                },
        )
    vm.choosePersonPhoto("content://gallery/1")
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/2")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(second.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(first.exists())
    assertTrue(second.exists())
  }

  @Test
  fun dismissAddPersonClearsPhotoDraftPreviewAndDeletesDraftFile() {
    val file = folder.newFile("dismiss-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.choosePersonPhoto("content://gallery/1")
    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)

    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertFalse(file.exists())
  }

  @Test
  fun addPersonWithDraftCallsSetPhotoForTheNewPerson() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("upload-draft.jpg")
    val photos = FakePersonPhotoRepository()
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    assertSame(file, photos.files.values.single())
    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertFalse(file.exists())
  }

  @Test
  fun setPhotoThrowingStillClosesDialogTagsPersonAndSurfacesPhotoError() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("throw-upload.jpg")
    val photos = mockk<PersonPhotoRepository>()
    coEvery { photos.setPhoto(any(), any(), any()) } throws IllegalStateException("boom")
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertFalse(vm.uiState.value.common.isAddingPerson)
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.common.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun offlineAPersonWithAPhotoWaitsUntilBackOnline() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("offline-draft.jpg")
    val photos = FakePersonPhotoRepository()
    val connectivity = FakeConnectivityMonitor(online = false)
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
            connectivityMonitor = connectivity,
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertTrue(photos.calls.isEmpty())
    val offline = vm.uiState.value.common
    assertEquals(MediaViewModelErrorMessage.PERSON_PHOTO_OFFLINE.messageRes, offline.errorMsgRes)
    assertTrue(offline.isAddPersonOpen)
    assertFalse(offline.isAddingPerson)
    assertEquals(file.path, offline.personPhotoPreviewPath)
    assertTrue(file.exists())

    connectivity.isOnline.value = true
    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 1) {
      circleRepo.addPerson("circle1", Person(firstName = saved.firstName, nickname = ""))
    }
    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    // The photo sent is the one chosen before going offline
    assertSame(file, photos.files.values.single())
    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
  }

  @Test
  fun withoutAMonitorTheAppsOneTellsAPhotoCantBeSent() {
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.default.monitor } returns
        FakeConnectivityMonitor(online = false)
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("default-monitor-draft.jpg")
    val vm =
        createViewModel(
            pictureReader = SelectedPictureReader { pickedImage(file) },
            connectivityMonitor = null,
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
    assertEquals(
        MediaViewModelErrorMessage.PERSON_PHOTO_OFFLINE.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  @Test
  fun offlineAPersonWithoutAPhotoIsStillAdded() {
    loadCircle(CareCircle(id = "circle1"))
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel(connectivityMonitor = FakeConnectivityMonitor(online = false))
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertNull(vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun addPersonWithoutDraftNeverCallsSetPhoto() {
    loadCircle(CareCircle(id = "circle1"))
    val photos = FakePersonPhotoRepository()
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm = createViewModel(photoRepository = photos)
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertTrue(photos.calls.isEmpty())
    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
  }

  @Test
  fun setPhotoFailureStillClosesDialogTagsPersonAndSurfacesPhotoError() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("fail-upload.jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertFalse(vm.uiState.value.common.isAddingPerson)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.common.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun personPhotoBusyGuardsIgnoreGalleryAndCameraWhileBusyOrClosed() {
    val gate = CompletableDeferred<PickedImage>()
    val file = folder.newFile("busy-guard.jpg")
    val camera = FakeCapturedPictureSource()
    var reads = 0
    val vm =
        createViewModel(
            pictureReader =
                SelectedPictureReader {
                  reads++
                  gate.await()
                },
            capturedPictureSource = camera,
        )

    assertFalse(vm.onOpenPersonGallery())
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertTrue(camera.kept.isEmpty())

    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    assertTrue(vm.uiState.value.common.isPersonPhotoBusy)
    assertFalse(vm.onOpenPersonGallery())
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertTrue(camera.kept.isEmpty())

    gate.complete(pickedImage(file))
    testDispatcher.scheduler.advanceUntilIdle()
    assertEquals(1, reads)
    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun personPhotoGuardsIgnoreResultsWhileAddingPerson() {
    loadCircle(CareCircle(id = "circle1"))
    val personReply = CompletableDeferred<Result<Person>>()
    coEvery { circleRepo.addPerson(any(), any()) } coAnswers { personReply.await() }
    val file = folder.newFile("while-adding.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val vm =
        createViewModel(
            pictureReader = SelectedPictureReader { pickedImage(file) },
            capturedPictureSource = camera,
        )
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    vm.addPerson()
    assertTrue(vm.uiState.value.common.isAddingPerson)

    assertFalse(vm.onOpenPersonGallery())
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertTrue(camera.kept.isEmpty())
    vm.onPersonGalleryResult("content://gallery/ignored")
    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertTrue(camera.discarded.isEmpty())

    personReply.complete(Result.success(Person(id = "person1", firstName = "Anne")))
    testDispatcher.scheduler.advanceUntilIdle()
  }

  @Test
  fun dismissedGalleryClearsBusyWithoutAPreview() {
    val vm = createViewModel()
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    assertTrue(vm.uiState.value.common.isPersonPhotoBusy)

    vm.onPersonGalleryResult(null)

    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
  }

  @Test
  fun unavailableGalleryClearsBusyWithoutAMessage() {
    val vm = createViewModel()
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())

    vm.onPersonGalleryUnavailable()

    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
  }

  @Test
  fun galleryReadFailureExposesAnErrorThatCanBeCleared() {
    val vm = createViewModel(pictureReader = SelectedPictureReader { throw IOException("bad") })
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.common.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)

    vm.clearPersonPhotoErrorMsg()

    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
  }

  @Test
  fun cancelledGalleryReadClearsBusyWithoutAMessage() {
    val vm =
        createViewModel(
            pictureReader = SelectedPictureReader { throw CancellationException("stop") }
        )
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
  }

  @Test
  fun takePersonPhotoFailureSetsPhotoErrorAndClearsBusy() {
    val camera = FakeCapturedPictureSource().apply { failCreate = IOException("no file") }
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()

    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.common.personPhotoErrorMsgRes)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertTrue(camera.kept.isNotEmpty())
  }

  @Test
  fun cancelledCameraCaptureClearsBusyAndKeepsNoPreview() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = false)

    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun unavailableCameraSetsCameraErrorAndDiscardsCapture() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    vm.onPersonCameraUnavailable("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(R.string.createProfileErrorCamera, vm.uiState.value.common.personPhotoErrorMsgRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun unreadableCameraCaptureIsDiscardedWithPhotoError() {
    val camera = FakeCapturedPictureSource().apply { failRead = true }
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)

    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.common.personPhotoErrorMsgRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun secondCameraDraftReplacesPreviewAndDiscardsTheFirstCapture() {
    val first = folder.newFile("cam-first.jpg")
    val second = folder.newFile("cam-second.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = first
    camera.files["content://capture/2"] = second
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)
    assertEquals(first.path, vm.uiState.value.common.personPhotoPreviewPath)

    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/2")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(second.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun setPhotoCannotPrepareStillClosesDialogAndSurfacesPrepareError() {
    loadCircle(CareCircle(id = "circle1"))
    val file = folder.newFile("cannot-prepare.jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.CannotPreparePhoto }
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val vm =
        createViewModel(
            photoRepository = photos,
            pictureReader = SelectedPictureReader { pickedImage(file) },
        )
    vm.choosePersonPhoto("content://gallery/1")
    vm.setPersonFirstName("Anne")

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("setPhoto circle1:person1"), photos.calls)
    assertTrue("person1" in vm.uiState.value.common.shownIds)
    assertFalse(vm.uiState.value.common.isAddPersonOpen)
    assertEquals(
        R.string.createProfileErrorCannotPreparePhoto,
        vm.uiState.value.common.personPhotoErrorMsgRes,
    )
    assertNull(vm.uiState.value.common.errorMsgRes)
  }

  @Test
  fun leavingTheScreenDiscardsAnOpenPersonPhotoDraft() {
    val file = folder.newFile("cleared-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.choosePersonPhoto("content://gallery/1")
    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)

    val store = ViewModelStore()
    ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
            },
        )
        .get(FakeMediaViewModel::class.java)
    store.clear()
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(file.exists())
  }

  @Test
  fun dismissWhileCameraCaptureIsInFlightDiscardsThePreparedFile() {
    val draft = folder.newFile("draft-before-second-shot.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = draft
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)
    assertEquals(draft.path, vm.uiState.value.common.personPhotoPreviewPath)

    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertEquals(listOf(null, "content://capture/1"), camera.kept)

    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("content://capture/2", "content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun galleryResultAfterDialogClosedDoesNotSetAPreview() {
    val file = folder.newFile("closed-dialog.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.onAddPerson()
    vm.dismissAddPerson()

    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun dismissWhileCameraReadIsInFlightDiscardsTheCaptureWithoutAPreview() {
    val file = folder.newFile("read-after-dismiss.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    camera.readGate = CompletableDeferred()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    vm.dismissAddPerson()
    camera.readGate?.complete(Unit)
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun galleryResultWithoutOpeningThePickerStillSetsAPreview() {
    val file = folder.newFile("unrequested-gallery.jpg")
    val gate = CompletableDeferred<PickedImage>()
    val vm = createViewModel(pictureReader = SelectedPictureReader { gate.await() })
    vm.onAddPerson()
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)

    vm.onPersonGalleryResult("content://gallery/1")
    assertTrue(vm.uiState.value.common.isPersonPhotoBusy)
    gate.complete(pickedImage(file))
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun choosingTheSameGalleryFileAgainKeepsIt() {
    val file = folder.newFile("same-draft.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { pickedImage(file) })
    vm.choosePersonPhoto("content://gallery/1")
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(file.path, vm.uiState.value.common.personPhotoPreviewPath)
    assertTrue(file.exists())
  }

  @Test
  fun captureResultAfterTheDialogClosedIsDiscarded() {
    val file = folder.newFile("closed-capture.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    vm.closeAddPersonDialog()
    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun cancellingMismatchedCaptureKeepsActiveCaptureBusy() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()

    vm.onPersonCaptureCancelled("content://capture/other")
    vm.onPersonCameraUnavailable("content://capture/other")
    testDispatcher.scheduler.advanceUntilIdle()

    assertTrue(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertTrue(camera.discarded.isEmpty())
    assertFalse(vm.onOpenPersonGallery())

    vm.onPersonCaptureCancelled("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertTrue(vm.onOpenPersonGallery())
  }

  @Test
  fun unrequestedCaptureResultIsIgnored() {
    val file = folder.newFile("late-capture.jpg")
    val camera = FakeCapturedPictureSource()
    camera.files["content://capture/1"] = file
    val vm = createViewModel(capturedPictureSource = camera)
    vm.onAddPerson()

    vm.onPersonPictureCaptured("content://capture/1")
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun galleryReadFinishingAfterDismissDeletesTheFileAndKeepsNoPreview() {
    val gate = CompletableDeferred<PickedImage>()
    val file = folder.newFile("late-gallery.jpg")
    val vm = createViewModel(pictureReader = SelectedPictureReader { gate.await() })
    vm.onAddPerson()
    assertTrue(vm.onOpenPersonGallery())
    vm.onPersonGalleryResult("content://gallery/1")

    vm.dismissAddPerson()
    gate.complete(pickedImage(file))
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onAddPerson()

    assertNull(vm.uiState.value.common.personPhotoPreviewPath)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertFalse(file.exists())
  }

  @Test
  fun capturePreparedAfterDismissIsDiscardedAndNotRequested() {
    val gate = CompletableDeferred<Unit>()
    val camera = FakeCapturedPictureSource().apply { createGate = gate }
    val requests = mutableListOf<String>()
    val vm = createViewModel(capturedPictureSource = camera)
    val collectJob =
        CoroutineScope(testDispatcher).launch {
          vm.personCaptureRequests.collect { requests += it }
        }
    vm.onAddPerson()
    vm.onTakePersonPhoto()

    vm.dismissAddPerson()
    gate.complete(Unit)
    testDispatcher.scheduler.advanceUntilIdle()
    collectJob.cancel()

    assertTrue(requests.isEmpty())
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
  }

  @Test
  fun addPersonIsIgnoredWhileThePhotoIsBusy() {
    loadCircle(CareCircle(id = "circle1"))
    val vm = createViewModel()
    vm.onAddPerson()
    vm.setPersonFirstName("Anne")
    assertTrue(vm.onOpenPersonGallery())

    vm.addPerson()
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(vm.uiState.value.common.isAddingPerson)
    assertTrue(vm.uiState.value.common.isAddPersonOpen)
    coVerify(exactly = 0) { circleRepo.addPerson(any(), any()) }
  }

  @Test
  fun personPhotoCancelAndDiscardFailuresStayQuiet() {
    val camera = FakeCapturedPictureSource()
    val vm = createViewModel(capturedPictureSource = camera)
    vm.capturePersonPhoto(camera, saved = true)
    vm.dismissAddPerson()
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)

    vm.onAddPerson()
    camera.failCreate = CancellationException("stop")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)

    camera.failCreate = null
    camera.failReadWith = CancellationException("stop")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonPictureCaptured("content://capture/2")
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertNull(vm.uiState.value.common.personPhotoPreviewPath)

    camera.failReadWith = null
    camera.failDiscard = CancellationException("stop")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonCaptureCancelled("content://capture/3")
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertTrue(camera.discarded.contains("content://capture/3"))

    camera.failDiscard = IOException("busy")
    vm.onTakePersonPhoto()
    testDispatcher.scheduler.advanceUntilIdle()
    vm.onPersonCaptureCancelled("content://capture/4")
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(vm.uiState.value.common.isPersonPhotoBusy)
    assertNull(vm.uiState.value.common.personPhotoErrorMsgRes)
    assertTrue(camera.discarded.contains("content://capture/4"))
  }

  // ---------- hooks supplied by the subclass ----------

  // NEW TEST
  @Test
  fun uploadedItemHasTheGeneratedId() {
    readyViewModel().uploadMedia()
    assertEquals("media1", captureUploadedItem().id)
  }

  // NEW TEST
  @Test
  fun stillLoadingCircleIsReportedBeforeMissingContent() {
    coEvery { circleRepo.getCircle(any()) } returns Result.failure(IOException("boom"))
    val vm = createViewModel()
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.STILL_LOADING.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  // NEW TEST
  @Test
  fun missingUserIsReportedBeforeMissingContent() {
    val vm = createViewModel()
    signIn(null)
    vm.uploadMedia()
    assertEquals(
        MediaViewModelErrorMessage.UNVERIFIED.messageRes,
        vm.uiState.value.common.errorMsgRes,
    )
  }

  // NEW TEST
  @Test
  fun missingContentIsReportedBeforeBlankDescription() {
    val vm = createViewModel()
    vm.setDate(MemoryDate(2024, Month.MAY, 12))
    vm.uploadMedia()
    assertEquals(FakeMediaViewModel.CONTENT_MISSING, vm.uiState.value.common.errorMsgRes)
  }

  // NEW TEST
  @Test
  fun mediaWithoutFileIsUploadedWithoutFile() {
    val vm = createViewModel(requiresContent = false)
    vm.setDescription("A description")
    vm.setDate(MemoryDate(2024, Month.MAY, 12))
    vm.uploadMedia()
    coVerify(exactly = 1) { mediaRepo.addMedia(any(), any(), null) }
  }
}

/** The state of [FakeMediaViewModel]: the common fields, and a file standing for the content. */
private data class FakeMediaUIState(
    override val common: CommonMediaUIState = CommonMediaUIState(),
    val contentFile: File? = null,
) : MediaUIState<FakeMediaUIState> {
  override val canUpload: Boolean
    get() = contentFile != null

  override fun withCommon(common: CommonMediaUIState): FakeMediaUIState = copy(common = common)
}

/**
 * The smallest concrete [MediaViewModel], for testing what all upload ViewModels share. It makes a
 * [MediaItem.Text] and, unless [requiresContent] is false, needs a file before it uploads.
 */
private class FakeMediaViewModel(
    mediaRepo: MediaRepository,
    authRepo: AuthRepository,
    profileRepo: ProfileRepository,
    circleRepo: CareCircleRepository,
    activeCircleRepo: ActiveCircleRepository,
    placeRepo: PlaceSearchRepository,
    photoRepository: PersonPhotoRepository,
    pictureReader: SelectedPictureReader,
    capturedPictureSource: CapturedPictureSource,
    cleanupScope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    clock: Clock,
    connectivityMonitor: ConnectivityMonitor?,
    private val requiresContent: Boolean = true,
) :
    MediaViewModel<FakeMediaUIState>(
        initialState = FakeMediaUIState(),
        mediaRepo = mediaRepo,
        authRepo = authRepo,
        profileRepo = profileRepo,
        circleRepo = circleRepo,
        activeCircleRepo = activeCircleRepo,
        placeRepo = placeRepo,
        photoRepository = photoRepository,
        pictureReader = pictureReader,
        capturedPictureSource = capturedPictureSource,
        cleanupScope = cleanupScope,
        clock = clock,
        ioDispatcher = ioDispatcher,
        connectivityMonitor = connectivityMonitor,
    ) {

  fun setContent(file: File) {
    _uiState.update { it.copy(contentFile = file) }
  }

  /** Closes the add-person dialog through the subclass's own state, skipping the draft cleanup. */
  fun closeAddPersonDialog() {
    _uiState.update { it.copy(common = it.common.copy(isAddPersonOpen = false)) }
  }

  override fun checkContent(state: FakeMediaUIState): Int? =
      if (requiresContent && state.contentFile == null) CONTENT_MISSING else null

  override fun fileOf(state: FakeMediaUIState): File? = state.contentFile

  override fun createItem(
      id: String,
      state: FakeMediaUIState,
      authorId: String,
      circle: CareCircle,
      date: MemoryDate,
      shownIds: List<String>,
  ): MediaItem =
      MediaItem.Text(
          id = id,
          authorId = authorId,
          description = state.common.description,
          date = date,
          location = state.common.location.pickedPlace,
          shownIds = shownIds,
      )

  companion object {
    val CONTENT_MISSING = R.string.uploadPictureErrorSelect
  }
}
