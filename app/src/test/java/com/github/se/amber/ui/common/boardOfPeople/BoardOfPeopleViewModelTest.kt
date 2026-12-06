package com.github.se.amber.ui.common.boardOfPeople

import android.util.Log
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BoardOfPeopleViewModelTest {

  private lateinit var profileRepository: ProfileRepository
  private lateinit var circleRepository: CareCircleRepository
  private lateinit var activeCircleRepository: ActiveCircleRepository

  private val patient = Person(id = "patient", firstName = "Arthur")
  private val alice = Person(id = "alice", firstName = "Alice")
  private val bob = Person(id = "bob", firstName = "Bob")
  private val carol = Person(id = "carol", firstName = "Carol")
  private val dave = Person(id = "dave", firstName = "Dave")

  private val patientProfile = profile(uid = "patient", role = Role.PATIENT, person = patient)
  private val aliceProfile = profile(uid = "alice", role = Role.CAREGIVER, person = alice)
  private val bobProfile = profile(uid = "bob", role = Role.CAREGIVER, person = bob)

  private val circle =
      CareCircle(
          id = CIRCLE_ID,
          name = CIRCLE_NAME,
          patientId = "patient",
          memberIds = listOf("patient", "alice", "bob"),
          people = mapOf("carol-id" to carol),
      )

  @Before
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
      mockkStatic(Log::class)
    every { Log.e(any(), any(), any()) } returns 0

    profileRepository = mockk()
    circleRepository = mockk()
    activeCircleRepository = mockk()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
      unmockkAll()
  }

  // ---------------------------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------------------------

  private fun profile(uid: String, role: Role, person: Person) =
      UserProfile(uid = uid, role = role, person = person, circleIds = listOf(CIRCLE_ID))

  private fun createViewModel() =
      BoardOfPeopleViewModel(
          profileRepository = profileRepository,
          circleRepository = circleRepository,
          activeCircleRepository = activeCircleRepository,
      )

  private fun stubCurrentUser(user: UserProfile) {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(user)
  }

  private fun stubActiveCircle(user: UserProfile, flow: Flow<String?>) {
    every { activeCircleRepository.activeCircleId(user.uid, user.circleIds) } returns flow
  }

  private fun stubCircle(circle: CareCircle) {
    coEvery { circleRepository.getCircle(circle.id) } returns Result.success(circle)
  }

  private fun stubProfiles() {
    coEvery { profileRepository.getProfile("patient") } returns Result.success(patientProfile)
    coEvery { profileRepository.getProfile("alice") } returns Result.success(aliceProfile)
    coEvery { profileRepository.getProfile("bob") } returns Result.success(bobProfile)
  }

  /** Stubs a successful load of [circle] seen by [user]. */
  private fun stubHappyPath(user: UserProfile = aliceProfile, circle: CareCircle = this.circle) {
    stubCurrentUser(user)
    stubActiveCircle(user, flowOf(circle.id))
    stubCircle(circle)
    stubProfiles()
  }

  private fun BoardOfPeopleViewModel.content() = uiState.value as BoardOfPeopleUIState.Content

  /** A circle seen by a user, and the content expected on the screen. */
  private class ContentCase(
      val name: String,
      val user: UserProfile,
      val circle: CareCircle,
      val expectedPatient: Person?,
      val expectedCaregivers: List<Person>,
      val expectedOthers: List<Person>,
  )

  /** A circle seen by a user, and whether the current user is expected to be the patient. */
  private class IsPatientCase(
      val name: String,
      val user: UserProfile,
      val circle: CareCircle,
      val expectedIsPatient: Boolean,
  )

  // ---------------------------------------------------------------------------------------------
  // Loading
  // ---------------------------------------------------------------------------------------------

  @Test
  fun load_success_fillsTheContent() = runTest {
      stubHappyPath()

      val viewModel = createViewModel()
      // Nothing runs before the test scheduler advances.
      Assert.assertEquals(BoardOfPeopleUIState.Loading, viewModel.uiState.value)
      advanceUntilIdle()

      val state = viewModel.content()
      Assert.assertEquals(CIRCLE_NAME, state.careCircleName)
      Assert.assertEquals(patient, state.patient)
      Assert.assertEquals(listOf(alice, bob), state.caregivers)
      Assert.assertEquals(listOf(carol), state.others)
      // The patient is fetched once, and the current user's profile is not fetched again.
      coVerify(exactly = 1) { profileRepository.getCurrentProfile() }
      coVerify(exactly = 1) { profileRepository.getProfile("patient") }
      coVerify(exactly = 0) { profileRepository.getProfile("alice") }
  }

  @Test
  fun load_circleShapes_fillTheExpectedContent() = runTest {
      val cases =
          listOf(
              ContentCase(
                  name = "patient not joined yet, no people without account",
                  user = aliceProfile,
                  circle =
                      circle.copy(
                          patientId = "",
                          memberIds = listOf("alice", "bob"),
                          people = emptyMap(),
                      ),
                  expectedPatient = null,
                  expectedCaregivers = listOf(alice, bob),
                  expectedOthers = emptyList(),
              ),
              ContentCase(
                  name = "only the patient as member",
                  user = patientProfile,
                  circle = circle.copy(memberIds = listOf("patient")),
                  expectedPatient = patient,
                  expectedCaregivers = emptyList(),
                  expectedOthers = listOf(carol),
              ),
              ContentCase(
                  name = "no members at all",
                  user = aliceProfile,
                  circle = circle.copy(patientId = "", memberIds = emptyList()),
                  expectedPatient = null,
                  expectedCaregivers = emptyList(),
                  expectedOthers = listOf(carol),
              ),
              ContentCase(
                  name = "several people without account",
                  user = aliceProfile,
                  circle = circle.copy(people = mapOf("carol-id" to carol, "dave-id" to dave)),
                  expectedPatient = patient,
                  expectedCaregivers = listOf(alice, bob),
                  expectedOthers = listOf(carol, dave),
              ),
              ContentCase(
                  name = "the current user is the patient",
                  user = patientProfile,
                  circle = circle,
                  expectedPatient = patient,
                  expectedCaregivers = listOf(alice, bob),
                  expectedOthers = listOf(carol),
              ),
          )

      for (case in cases) {
          stubHappyPath(user = case.user, circle = case.circle)

          val viewModel = createViewModel()
          advanceUntilIdle()

          val state = viewModel.content()
          Assert.assertEquals(case.name, case.expectedPatient, state.patient)
          Assert.assertEquals(case.name, case.expectedCaregivers, state.caregivers)
          Assert.assertEquals(case.name, case.expectedOthers, state.others)
      }
  }

  @Test
  fun load_missingCaregiverProfile_isSkipped() = runTest {
      stubHappyPath()
      coEvery { profileRepository.getProfile("bob") } returns Result.success(null)

      val viewModel = createViewModel()
      advanceUntilIdle()

      Assert.assertEquals(listOf(alice), viewModel.content().caregivers)
  }

  @Test
  fun load_missingPatientProfile_showsNoPatient() = runTest {
      stubHappyPath()
      coEvery { profileRepository.getProfile("patient") } returns Result.success(null)

      val viewModel = createViewModel()
      advanceUntilIdle()

      val state = viewModel.content()
      Assert.assertNull(state.patient)
      Assert.assertEquals(listOf(alice, bob), state.caregivers)
  }

  @Test
  fun load_isPatient_followsTheRoleOfTheCurrentUser() = runTest {
      val cases =
          listOf(
              IsPatientCase("the user is the patient", patientProfile, circle, true),
              IsPatientCase("the user is a caregiver", aliceProfile, circle, false),
              // The role of the profile decides, not the patientId of the circle
              IsPatientCase(
                  "the user is a patient and the circle has no patient yet",
                  patientProfile,
                  circle.copy(patientId = ""),
                  true,
              ),
          )

      for (case in cases) {
          stubHappyPath(user = case.user, circle = case.circle)

          val viewModel = createViewModel()
          advanceUntilIdle()

          Assert.assertEquals(case.name, case.expectedIsPatient, viewModel.content().isPatient)
      }
  }

  @Test
  fun load_profileFailure_neverAsksTheActiveCircle() = runTest {
      stubHappyPath()
      coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))

      createViewModel()
      advanceUntilIdle()

      verify(exactly = 0) { activeCircleRepository.activeCircleId(any(), any()) }
  }

  @Test
  fun load_circleFailure_neverFetchesMembers() = runTest {
      stubHappyPath()
      coEvery { circleRepository.getCircle(CIRCLE_ID) } returns Result.failure(Exception("boom"))

      createViewModel()
      advanceUntilIdle()

      coVerify(exactly = 0) { profileRepository.getProfile(any()) }
  }

  // ---------------------------------------------------------------------------------------------
  // Errors and empty state
  // ---------------------------------------------------------------------------------------------

  @Test
  fun load_failure_isABlockingErrorWithTheMatchingMessage() = runTest {
      val boom = Result.failure<Nothing>(Exception("boom"))
      val cases =
          listOf<Triple<String, () -> Unit, Int>>(
              Triple(
                  "no current profile",
                  { coEvery { profileRepository.getCurrentProfile() } returns Result.success(null) },
                  R.string.boardOfPeopleErrorNoProfile,
              ),
              Triple(
                  "current profile failure",
                  { coEvery { profileRepository.getCurrentProfile() } returns boom },
                  R.string.boardOfPeopleErrorLoadProfile,
              ),
              Triple(
                  "circle failure",
                  { coEvery { circleRepository.getCircle(CIRCLE_ID) } returns boom },
                  R.string.boardOfPeopleErrorLoadCircle,
              ),
              Triple(
                  "patient profile failure",
                  { coEvery { profileRepository.getProfile("patient") } returns boom },
                  R.string.boardOfPeopleErrorLoadMembers,
              ),
              Triple(
                  "caregiver profile failure",
                  { coEvery { profileRepository.getProfile("bob") } returns boom },
                  R.string.boardOfPeopleErrorLoadMembers,
              ),
          )

      for ((name, stubFailure, expectedMessage) in cases) {
          stubHappyPath()
          stubFailure()

          val viewModel = createViewModel()
          advanceUntilIdle()

          Assert.assertEquals(
              name,
              BoardOfPeopleUIState.BlockingError(expectedMessage),
              viewModel.uiState.value,
          )
      }
  }

  @Test
  fun load_noActiveCircle_isEmptyWithTheRoleOfTheCurrentUser() = runTest {
      val cases =
          listOf(
              Triple("the user is a caregiver", aliceProfile, false),
              Triple("the user is the patient", patientProfile, true),
          )

      for ((name, user, expectedIsPatient) in cases) {
          stubCurrentUser(user)
          stubActiveCircle(user, flowOf(null))

          val viewModel = createViewModel()
          advanceUntilIdle()

          Assert.assertEquals(
              name,
              BoardOfPeopleUIState.Empty(isPatient = expectedIsPatient),
              viewModel.uiState.value,
          )
      }
      coVerify(exactly = 0) { circleRepository.getCircle(any()) }
  }

  @Test
  fun load_afterAnError_loadsTheContent() = runTest {
      coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
      val viewModel = createViewModel()
      advanceUntilIdle()
      Assert.assertTrue(viewModel.uiState.value is BoardOfPeopleUIState.BlockingError)

      stubHappyPath()
      viewModel.load()

      Assert.assertEquals(BoardOfPeopleUIState.Loading, viewModel.uiState.value)
      advanceUntilIdle()
      Assert.assertEquals(CIRCLE_NAME, viewModel.content().careCircleName)
  }

  // ---------------------------------------------------------------------------------------------
  // Active circle changes
  // ---------------------------------------------------------------------------------------------

  @Test
  fun activeCircleChange_followsTheNewCircle() = runTest {
      val otherCircle =
          CareCircle(
              id = OTHER_CIRCLE_ID,
              name = OTHER_CIRCLE_NAME,
              patientId = "",
              memberIds = listOf("alice"),
          )
      val activeCircleId = MutableStateFlow<String?>(CIRCLE_ID)
      stubHappyPath()
      stubActiveCircle(aliceProfile, activeCircleId)
      stubCircle(otherCircle)

      val viewModel = createViewModel()
      advanceUntilIdle()
      Assert.assertEquals(CIRCLE_NAME, viewModel.content().careCircleName)

      // Switching to another circle replaces the whole content.
      activeCircleId.value = OTHER_CIRCLE_ID
      advanceUntilIdle()
      val state = viewModel.content()
      Assert.assertEquals(OTHER_CIRCLE_NAME, state.careCircleName)
      Assert.assertNull(state.patient)
      Assert.assertEquals(listOf(alice), state.caregivers)
      Assert.assertTrue(state.others.isEmpty())

      // Having no active circle anymore shows the empty state, with the role of the user (a
      // caregiver here).
      activeCircleId.value = null
      advanceUntilIdle()
      Assert.assertEquals(BoardOfPeopleUIState.Empty(isPatient = false), viewModel.uiState.value)
  }

  @Test
  fun activeCircleChange_showsLoadingWhileTheNewCircleLoads() = runTest {
      val otherCircle =
          CareCircle(id = OTHER_CIRCLE_ID, name = OTHER_CIRCLE_NAME, memberIds = listOf("alice"))
      val gate = CompletableDeferred<Unit>()
      val activeCircleId = MutableStateFlow<String?>(CIRCLE_ID)
      stubHappyPath()
      stubActiveCircle(aliceProfile, activeCircleId)
      coEvery { circleRepository.getCircle(OTHER_CIRCLE_ID) } coAnswers
              {
                  gate.await()
                  Result.success(otherCircle)
              }

      val viewModel = createViewModel()
      advanceUntilIdle()
      Assert.assertEquals(CIRCLE_NAME, viewModel.content().careCircleName)

      activeCircleId.value = OTHER_CIRCLE_ID
      runCurrent()

      // The previous circle must not stay visible while the new one is loading.
      Assert.assertEquals(BoardOfPeopleUIState.Loading, viewModel.uiState.value)

      gate.complete(Unit)
      advanceUntilIdle()
      Assert.assertEquals(OTHER_CIRCLE_NAME, viewModel.content().careCircleName)
  }

  // ---------------------------------------------------------------------------------------------
  // UI states (generated data-class code)
  // ---------------------------------------------------------------------------------------------

  @Test
  fun content_defaultsCopyAndComponents() {
    val defaults = BoardOfPeopleUIState.Content()
      Assert.assertEquals("", defaults.careCircleName)
      Assert.assertNull(defaults.patient)
      Assert.assertTrue(defaults.caregivers.isEmpty())
      Assert.assertTrue(defaults.others.isEmpty())
      Assert.assertTrue(defaults.isPatient)

    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = CIRCLE_NAME,
            patient = patient,
            caregivers = listOf(alice),
            others = listOf(bob),
            isPatient = true,
        )
      Assert.assertEquals(CIRCLE_NAME, state.component1())
      Assert.assertEquals(patient, state.component2())
      Assert.assertEquals(listOf(alice), state.component3())
      Assert.assertEquals(listOf(bob), state.component4())
      Assert.assertTrue(state.component5())

      Assert.assertEquals(state, state.copy())
      Assert.assertEquals(
          defaults,
          state.copy(
              careCircleName = "",
              patient = null,
              caregivers = emptyList(),
              others = emptyList(),
              isPatient = true,
          ),
      )
  }

  @Test
  fun content_equalsHashCodeAndToString_followEveryField() {
    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = CIRCLE_NAME,
            patient = patient,
            caregivers = listOf(alice),
            others = listOf(bob),
        )
    val sameState = state.copy()

      Assert.assertTrue(state == state)
      Assert.assertEquals(state, sameState)
      Assert.assertEquals(state.hashCode(), sameState.hashCode())
      Assert.assertFalse(state.equals(null))
      Assert.assertFalse(state.equals(CIRCLE_NAME))

    val differentStates =
        listOf(
            state.copy(careCircleName = OTHER_CIRCLE_NAME),
            state.copy(patient = alice),
            state.copy(patient = null),
            state.copy(caregivers = listOf(bob)),
            state.copy(caregivers = emptyList()),
            state.copy(others = listOf(alice)),
            state.copy(others = emptyList()),
            state.copy(isPatient = false),
        )
    differentStates.forEach { Assert.assertNotEquals(state, it) }

    val text = state.toString()
    listOf(CIRCLE_NAME, "Arthur", "Alice", "Bob").forEach { Assert.assertTrue(text.contains(it)) }
  }

  @Test
  fun empty_defaultsCopyEqualsAndToString() {
    val defaults = BoardOfPeopleUIState.Empty()
    val caregiverState = BoardOfPeopleUIState.Empty(isPatient = false)

      Assert.assertTrue(defaults.isPatient)
      Assert.assertTrue(defaults.component1())
      Assert.assertFalse(caregiverState.isPatient)

      Assert.assertTrue(defaults == defaults)
      Assert.assertEquals(defaults, BoardOfPeopleUIState.Empty(isPatient = true))
      Assert.assertEquals(
          defaults.hashCode(),
          BoardOfPeopleUIState.Empty(isPatient = true).hashCode()
      )
      Assert.assertEquals(defaults, defaults.copy())
      Assert.assertEquals(caregiverState, defaults.copy(isPatient = false))
      Assert.assertNotEquals(defaults, caregiverState)
      Assert.assertFalse(defaults.equals(null))
      Assert.assertFalse(defaults.equals("Empty"))
      Assert.assertEquals("Empty(isPatient=true)", defaults.toString())
      Assert.assertEquals("Empty(isPatient=false)", caregiverState.toString())
  }

  @Test
  fun blockingError_keepsEqualsCopyAndToString() {
    val state = BoardOfPeopleUIState.BlockingError(errorMsgRes = 42)
    val sameState = BoardOfPeopleUIState.BlockingError(errorMsgRes = 42)

      Assert.assertEquals(42, state.errorMsgRes)
      Assert.assertEquals(42, state.component1())
      Assert.assertTrue(state == state)
      Assert.assertEquals(state, sameState)
      Assert.assertEquals(state.hashCode(), sameState.hashCode())
      Assert.assertEquals(state, state.copy())
      Assert.assertEquals(2, state.copy(errorMsgRes = 2).errorMsgRes)
      Assert.assertNotEquals(state, state.copy(errorMsgRes = 2))
      Assert.assertNotEquals(state, BoardOfPeopleUIState.Empty())
      Assert.assertFalse(state.equals(null))
      Assert.assertFalse(state.equals("42"))
      Assert.assertTrue(state.toString().contains("42"))
  }

  @Test
  fun loading_isASingletonDistinctFromTheOtherStates() {
      Assert.assertSame(BoardOfPeopleUIState.Loading, BoardOfPeopleUIState.Loading)
      Assert.assertEquals(
          BoardOfPeopleUIState.Loading.hashCode(),
          BoardOfPeopleUIState.Loading.hashCode()
      )
      Assert.assertEquals("Loading", BoardOfPeopleUIState.Loading.toString())
      Assert.assertFalse(BoardOfPeopleUIState.Loading.equals(null))

    val others =
        listOf(
            BoardOfPeopleUIState.Empty(),
            BoardOfPeopleUIState.Content(),
            BoardOfPeopleUIState.BlockingError(1),
        )
    others.forEach { Assert.assertNotEquals(BoardOfPeopleUIState.Loading, it) }
      Assert.assertNotEquals(BoardOfPeopleUIState.Empty(), BoardOfPeopleUIState.Content())
  }

  private companion object {
    const val CIRCLE_ID = "circle-1"
    const val CIRCLE_NAME = "Family circle"
    const val OTHER_CIRCLE_ID = "circle-2"
    const val OTHER_CIRCLE_NAME = "Other circle"
  }
}