// Written by Yuhan YANG, with assistance from Cursor
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by MeiliV, with assistance from OpenAI Codex
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.parameters.createIntivation

import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.invitation.InvitationCreationError
import com.github.se.amber.data.invitation.InvitationCreationRepository
import com.github.se.amber.data.invitation.InvitationCreationRepositoryProvider
import com.github.se.amber.data.invitation.InvitationLookupRepository
import com.github.se.amber.data.invitation.InvitationLookupRepositoryProvider
import com.github.se.amber.data.invitation.InvitationStatus
import com.github.se.amber.data.invitation.InvitationSummary
import com.github.se.amber.data.profile.ProfileReadError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationUIState
import com.github.se.amber.ui.caregiver.parameters.createInvitation.CreateInvitationViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Tests [CreateInvitationViewModel] with in-memory repositories.
 *
 * Covers the active circle, invitation loading, creation failures, a second click while a creation
 * is still running, and an unexpected creation exception. No test talks to Firebase.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateInvitationViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private lateinit var profiles: FakeProfileRepository
  private lateinit var lookup: FakeLookupRepository
  private lateinit var creation: FakeCreationRepository
  private lateinit var circles: FakeCareCircleRepository
  private val activeCircleRepository = mockk<ActiveCircleRepository>()
  private val connectivity = FakeConnectivityMonitor(online = true)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    profiles = FakeProfileRepository(Result.success(profile("circle-1")))
    lookup = FakeLookupRepository()
    creation = FakeCreationRepository()
    circles = FakeCareCircleRepository()
    every { activeCircleRepository.activeCircleId(any(), any()) } answers
        {
          flowOf(secondArg<List<String>>().firstOrNull { it.isNotBlank() })
        }
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun noCareCircleSetsErrorAndDoesNotLoadInvitations() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile())

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(
            R.string.createInvitationErrorNoCircle,
            viewModel.uiState.value.errorMsgRes,
        )
        assertNull(viewModel.uiState.value.selectedCircleId)
        assertEquals(emptyList<String>(), lookup.requestedCircleIds)
        assertEquals(emptyList<String>(), creation.requestedCircleIds)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun blankCircleIdsDoNotSelectOrLoadACircle() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("", "  "))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(R.string.createInvitationErrorNoCircle, viewModel.uiState.value.errorMsgRes)
        assertNull(viewModel.uiState.value.selectedCircleId)
        assertEquals(emptyList<String>(), lookup.requestedCircleIds)
        assertEquals(emptyList<String>(), creation.requestedCircleIds)
      }

  @Test
  fun blankCircleIdsAreFilteredWhenAUsableCircleExists() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile(" ", "circle-1", ""))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertEquals(listOf("circle-1"), lookup.requestedCircleIds)
      }

  @Test
  fun nullActiveCircleShowsErrorDespiteUsableCircleIds() =
      runTest(dispatcher) {
        every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(null)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.selectedCircleId)
        assertEquals(R.string.createInvitationErrorNoCircle, viewModel.uiState.value.errorMsgRes)
        assertTrue(lookup.requestedCircleIds.isEmpty())
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun createAfterProfileRecoversButActiveCircleIsNullShowsError() =
      runTest(dispatcher) {
        profiles.result = Result.failure(ProfileReadError.Network)
        val viewModel = viewModel()
        advanceUntilIdle()
        profiles.result = Result.success(profile("circle-1"))
        every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(null)

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals(R.string.createInvitationErrorNoCircle, viewModel.uiState.value.errorMsgRes)
        assertNull(viewModel.uiState.value.selectedCircleId)
        assertFalse(viewModel.uiState.value.isCreating)
        assertTrue(creation.requestedCircleIds.isEmpty())
      }

  @Test
  fun createAfterProfileLoadFailedDoesNotShowTheFullScreenSpinner() =
      runTest(dispatcher) {
        profiles.result = Result.failure(ProfileReadError.Network)
        val viewModel = viewModel()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)

        profiles.result = Result.success(profile("circle-1"))
        circles.gates["circle-1"] = CompletableDeferred()
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        runCurrent()

        // Creating a code after a failed first load must not bring the full-screen spinner back
        assertTrue(viewModel.uiState.value.isCreating)
        assertFalse(viewModel.uiState.value.isLoadingCircle)
        assertFalse(viewModel.uiState.value.isLoading)

        circles.gates.getValue("circle-1").complete(Unit)
        advanceUntilIdle()
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun missingProfileSetsNotFound() =
      runTest(dispatcher) {
        profiles.result = Result.success(null)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(
            R.string.createInvitationErrorProfileNotFound,
            viewModel.uiState.value.errorMsgRes,
        )
        assertNull(viewModel.uiState.value.selectedCircleId)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun profileReadErrorShowsAFixedMessage() =
      runTest(dispatcher) {
        profiles.result = Result.failure(ProfileReadError.Network)

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(
            R.string.createInvitationErrorLoadProfile,
            viewModel.uiState.value.errorMsgRes,
        )
        assertEquals(emptyList<String>(), lookup.requestedCircleIds)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun aMissingOrBlankCircleNameShowsTheLoadError() =
      runTest(dispatcher) {
        lookup.results =
            mapOf(
                "circle-1" to
                    Result.success(
                        listOf(
                            invitation("STILL123"),
                            invitation("USED1234", InvitationStatus.USED),
                        ),
                    ),
            )
        circles.failure = IllegalStateException("denied")

        val failed = viewModel()
        advanceUntilIdle()

        assertEquals("circle-1", failed.uiState.value.selectedCircleId)
        assertNull(failed.uiState.value.circleName)
        assertEquals(
            R.string.createInvitationErrorLoadCircle,
            failed.uiState.value.errorMsgRes,
        )
        assertEquals(listOf(invitation("STILL123")), failed.uiState.value.invitations)

        circles.failure = null
        circles.names = mapOf("circle-1" to "   ")
        val blank = viewModel()
        advanceUntilIdle()

        assertNull(blank.uiState.value.circleName)
        assertEquals(R.string.createInvitationErrorLoadCircle, blank.uiState.value.errorMsgRes)
      }

  @Test
  fun initialStateSkipsAutomaticLoading() =
      runTest(dispatcher) {
        val prepared =
            CreateInvitationUIState(circleName = "Grandma's circle", generatedCode = "AB12CD34")
        val viewModel =
            CreateInvitationViewModel(
                initialState = prepared,
                profileRepository = profiles,
                creationRepository = creation,
                lookupRepository = lookup,
                activeCircleRepository = activeCircleRepository,
                circleRepository = circles,
                connectivityMonitor = connectivity,
            )
        advanceUntilIdle()

        assertEquals(prepared, viewModel.uiState.value)
        assertTrue(lookup.requestedCircleIds.isEmpty())
        assertTrue(creation.requestedCircleIds.isEmpty())
      }

  @Test
  fun defaultRepositoriesComeFromProviders() =
      runTest(dispatcher) {
        mockkObject(
            ProfileRepositoryProvider.default,
            InvitationCreationRepositoryProvider.default,
            InvitationLookupRepositoryProvider.default,
            ActiveCircleRepositoryProvider.default,
            CareCircleRepositoryProvider.default,
            ConnectivityMonitorProvider,
        )
        try {
          every { ProfileRepositoryProvider.default.repository } returns profiles
          every { InvitationCreationRepositoryProvider.default.repository } returns creation
          every { InvitationLookupRepositoryProvider.default.repository } returns lookup
          every { ActiveCircleRepositoryProvider.default.repository } returns activeCircleRepository
          every { CareCircleRepositoryProvider.default.repository } returns circles
          every { ConnectivityMonitorProvider.default.monitor } returns connectivity

          val prepared =
              CreateInvitationUIState(circleName = "Grandma's circle", generatedCode = "AB12CD34")
          val viewModel = CreateInvitationViewModel(initialState = prepared)
          advanceUntilIdle()

          assertEquals(prepared, viewModel.uiState.value)
          assertTrue(lookup.requestedCircleIds.isEmpty())
        } finally {
          unmockkObject(
              ProfileRepositoryProvider.default,
              InvitationCreationRepositoryProvider.default,
              InvitationLookupRepositoryProvider.default,
              ActiveCircleRepositoryProvider.default,
              CareCircleRepositoryProvider.default,
              ConnectivityMonitorProvider,
          )
        }
      }

  @Test
  fun usedInvitationsAreLeftOutOfTheList() =
      runTest(dispatcher) {
        lookup.results =
            mapOf(
                "circle-1" to
                    Result.success(
                        listOf(
                            invitation("STILL123"),
                            invitation("USED1234", InvitationStatus.USED),
                            invitation("EXP12345", InvitationStatus.EXPIRED),
                        ),
                    ),
            )

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals(
            listOf(
                invitation("STILL123"),
                invitation("EXP12345", InvitationStatus.EXPIRED),
            ),
            viewModel.uiState.value.invitations,
        )

        lookup.results =
            mapOf(
                "circle-1" to Result.success(listOf(invitation("ONLYUSED", InvitationStatus.USED))),
            )
        val onlyUsed = viewModel()
        advanceUntilIdle()

        assertEquals(emptyList<InvitationSummary>(), onlyUsed.uiState.value.invitations)
      }

  @Test
  fun loadsTheActiveCircleInvitations() =
      runTest(dispatcher) {
        val stored = invitation("OLD12345")
        lookup.results = mapOf("circle-1" to Result.success(listOf(stored)))

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertEquals("Circle circle-1", viewModel.uiState.value.circleName)
        assertEquals(listOf(stored), viewModel.uiState.value.invitations)
        assertNull(viewModel.uiState.value.errorMsgRes)
        assertNull(viewModel.uiState.value.generatedCode)
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun loadingLastsUntilTheNameAndTheInvitationsHaveLoaded() =
      runTest(dispatcher) {
        circles.gates["circle-1"] = CompletableDeferred()
        lookup.gates["circle-1"] = CompletableDeferred()

        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.isLoadingCircle)
        runCurrent()
        assertTrue(viewModel.uiState.value.isLoading)

        circles.gates.getValue("circle-1").complete(Unit)
        runCurrent()
        // The name is there, but "no active code" must still wait for the invitations
        assertEquals("Circle circle-1", viewModel.uiState.value.circleName)
        assertFalse(viewModel.uiState.value.isLoadingCircle)
        assertTrue(viewModel.uiState.value.isLoadingInvitations)
        assertTrue(viewModel.uiState.value.isLoading)

        lookup.gates.getValue("circle-1").complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun switchingCircleLoadsAgainUntilTheNewInvitationsArrive() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        val active = MutableStateFlow("circle-1")
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns active
        val viewModel = viewModel()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
        lookup.gates["circle-2"] = CompletableDeferred()

        active.value = "circle-2"
        runCurrent()
        assertTrue(viewModel.uiState.value.isLoadingInvitations)
        assertTrue(viewModel.uiState.value.isLoading)

        lookup.gates.getValue("circle-2").complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
      }

  @Test
  fun refreshAfterCreateDoesNotLoadAgain() =
      runTest(dispatcher) {
        val existing = invitation("OLD12345")
        lookup.results = mapOf("circle-1" to Result.success(listOf(existing)))
        val viewModel = viewModel()
        advanceUntilIdle()
        lookup.gates["circle-1"] = CompletableDeferred()

        viewModel.createInvitation()
        runCurrent()

        // The list being refreshed stays on screen, with the new code
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(listOf(existing), viewModel.uiState.value.invitations)
        assertFalse(viewModel.uiState.value.isLoading)
        lookup.gates.getValue("circle-1").complete(Unit)
        advanceUntilIdle()
      }

  @Test
  fun startsWithTheActiveCircleWhenItIsSecond() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns flowOf("circle-2")

        val viewModel = viewModel()
        advanceUntilIdle()

        assertEquals("circle-2", viewModel.uiState.value.selectedCircleId)
        assertEquals(listOf("circle-2"), lookup.requestedCircleIds)
      }

  @Test
  fun circleNameFollowsTheActiveCircle() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        val active = MutableStateFlow("circle-1")
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns active
        circles.names = mapOf("circle-1" to "Grandma's circle", "circle-2" to "Arthur's family")
        lookup.results =
            mapOf(
                "circle-1" to Result.success(listOf(invitation("OLD12345"))),
                "circle-2" to Result.success(listOf(invitation("NEW12345"))),
            )
        val viewModel = viewModel()
        advanceUntilIdle()
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals("Grandma's circle", viewModel.uiState.value.circleName)
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)

        active.value = "circle-2"
        advanceUntilIdle()

        assertEquals("circle-2", viewModel.uiState.value.selectedCircleId)
        assertEquals("Arthur's family", viewModel.uiState.value.circleName)
        assertNull(viewModel.uiState.value.generatedCode)
        assertEquals(listOf(invitation("NEW12345")), viewModel.uiState.value.invitations)
      }

  @Test
  fun sameCircleEmittedAgainWhileTheNameIsMissingLoadsTheName() =
      runTest(dispatcher) {
        val active = MutableSharedFlow<String?>(replay = 1, extraBufferCapacity = 1)
        every { activeCircleRepository.activeCircleId(any(), any()) } returns active
        circles.failure = IllegalStateException("denied")
        lookup.results = mapOf("circle-1" to Result.success(listOf(invitation("OLD12345"))))

        val viewModel = viewModel()
        active.emit("circle-1")
        advanceUntilIdle()

        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertNull(viewModel.uiState.value.circleName)
        assertEquals(
            R.string.createInvitationErrorLoadCircle,
            viewModel.uiState.value.errorMsgRes,
        )

        circles.failure = null
        circles.names = mapOf("circle-1" to "Grandma's circle")
        active.emit("circle-1")
        advanceUntilIdle()

        assertEquals("Grandma's circle", viewModel.uiState.value.circleName)
        assertNull(viewModel.uiState.value.errorMsgRes)
        assertEquals(listOf(invitation("OLD12345")), viewModel.uiState.value.invitations)
      }

  @Test
  fun sameCircleEmittedAgainAfterTheNameLoadedDoesNotReload() =
      runTest(dispatcher) {
        val active = MutableSharedFlow<String?>(replay = 1, extraBufferCapacity = 1)
        every { activeCircleRepository.activeCircleId(any(), any()) } returns active
        circles.names = mapOf("circle-1" to "Grandma's circle")
        lookup.results = mapOf("circle-1" to Result.success(listOf(invitation("OLD12345"))))

        val viewModel = viewModel()
        active.emit("circle-1")
        advanceUntilIdle()
        val loaded = viewModel.uiState.value
        lookup.requestedCircleIds.clear()

        active.emit("circle-1")
        advanceUntilIdle()

        assertEquals(loaded, viewModel.uiState.value)
        assertTrue(lookup.requestedCircleIds.isEmpty())
      }

  @Test
  fun createStoresCodeAndRefreshedInvitations() =
      runTest(dispatcher) {
        lookup.results = mapOf("circle-1" to Result.success(listOf(invitation("OLD12345"))))
        val viewModel = viewModel()
        advanceUntilIdle()
        val created = invitation("AB12CD34")
        lookup.results = mapOf("circle-1" to Result.success(listOf(created)))
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(listOf(created), viewModel.uiState.value.invitations)
        assertNull(viewModel.uiState.value.errorMsgRes)
        assertEquals(listOf("circle-1"), creation.requestedCircleIds)
        assertTrue(!viewModel.uiState.value.isCreating)
      }

  @Test
  fun creationFailuresUseTheirOwnMessagesAndKeepTheList() =
      runTest(dispatcher) {
        val existing = invitation("OLD12345")
        lookup.results = mapOf("circle-1" to Result.success(listOf(existing)))
        val viewModel = viewModel()
        advanceUntilIdle()
        val cases =
            listOf(
                InvitationCreationError.NotAuthenticated to
                    R.string.createInvitationErrorNotAuthenticated,
                InvitationCreationError.PermissionDenied to
                    R.string.createInvitationErrorPermissionDenied,
                InvitationCreationError.Network to R.string.errorServerUnreachable,
                InvitationCreationError.InvalidExpiry to
                    R.string.createInvitationErrorInvalidExpiry,
                InvitationCreationError.CodesTaken to R.string.createInvitationErrorCodesTaken,
                InvitationCreationError.Unknown(IllegalStateException(" ")) to
                    R.string.createInvitationErrorSave,
                InvitationCreationError.Unknown(IllegalStateException("quota exceeded")) to
                    R.string.createInvitationErrorSave,
            )

        cases.forEach { (error, messageRes) ->
          creation.result = Result.failure(error)
          viewModel.createInvitation()
          advanceUntilIdle()

          assertEquals(messageRes, viewModel.uiState.value.errorMsgRes)
          assertNull(viewModel.uiState.value.generatedCode)
          assertEquals(listOf(existing), viewModel.uiState.value.invitations)
        }
        assertEquals(List(cases.size) { "circle-1" }, creation.requestedCircleIds)
      }

  @Test
  fun aNetworkFailureSaysOfflineOnlyWhileThePhoneIsOffline() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        creation.result = Result.failure(InvitationCreationError.Network)

        connectivity.isOnline.value = false
        viewModel.createInvitation()
        advanceUntilIdle()
        assertEquals(R.string.errorOffline, viewModel.uiState.value.errorMsgRes)

        // Online, the same failure is a timeout or a server that didn't answer
        connectivity.isOnline.value = true
        viewModel.createInvitation()
        advanceUntilIdle()
        assertEquals(R.string.errorServerUnreachable, viewModel.uiState.value.errorMsgRes)
      }

  @Test
  fun lookupFailureShowsAFixedMessage() =
      runTest(dispatcher) {
        lookup.results =
            mapOf(
                "circle-1" to
                    Result.failure(IllegalStateException("Invitation bad has an invalid format")),
            )
        val withMessage = viewModel()
        advanceUntilIdle()
        assertEquals(
            R.string.createInvitationErrorLoadInvitations,
            withMessage.uiState.value.errorMsgRes,
        )
        // The invitations failed, so they are no longer awaited
        assertFalse(withMessage.uiState.value.isLoading)

        lookup.results = mapOf("circle-1" to Result.failure(IllegalStateException(" ")))
        val withoutMessage = viewModel()
        advanceUntilIdle()
        assertEquals(
            R.string.createInvitationErrorLoadInvitations,
            withoutMessage.uiState.value.errorMsgRes,
        )
      }

  @Test
  fun listRefreshFailureAfterCreateKeepsTheCode() =
      runTest(dispatcher) {
        val existing = invitation("OLD12345")
        lookup.results = mapOf("circle-1" to Result.success(listOf(existing)))
        val viewModel = viewModel()
        advanceUntilIdle()
        lookup.results = mapOf("circle-1" to Result.failure(IllegalStateException(" ")))
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(listOf(existing), viewModel.uiState.value.invitations)
        assertEquals(
            R.string.createInvitationErrorRefreshAfterCreate,
            viewModel.uiState.value.errorMsgRes,
        )
      }

  @Test
  fun secondCreateWhileRunningIsIgnored() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        creation.pause = true

        viewModel.createInvitation()
        runCurrent()
        viewModel.createInvitation()
        runCurrent()

        assertEquals(listOf("circle-1"), creation.requestedCircleIds)
        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertTrue(viewModel.uiState.value.isCreating)

        creation.release.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("circle-1"), creation.requestedCircleIds)
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertTrue(!viewModel.uiState.value.isCreating)
      }

  @Test
  fun cancelledCreationClearsCreatingWithoutShowingAnError() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        creation.thrown = CancellationException("cancelled")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals(listOf("circle-1"), creation.requestedCircleIds)
        assertTrue(!viewModel.uiState.value.isCreating)
        assertNull(viewModel.uiState.value.errorMsgRes)
      }

  @Test
  fun createInvitationThrowSetsErrorAndClearsCreating() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        creation.thrown = IllegalStateException("firestore exploded")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals(R.string.createInvitationErrorCreate, viewModel.uiState.value.errorMsgRes)
        assertTrue(!viewModel.uiState.value.isCreating)
      }

  @Test
  fun createWithoutACircleDoesNotCallTheServer() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile())
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.createInvitation()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.selectedCircleId)
        assertEquals(R.string.createInvitationErrorNoCircle, viewModel.uiState.value.errorMsgRes)
        assertEquals(emptyList<String>(), creation.requestedCircleIds)
        assertTrue(!viewModel.uiState.value.isCreating)
      }

  @Test
  fun createLoadsACircleThatAppearsAfterTheScreenOpened() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile())
        val viewModel = viewModel()
        advanceUntilIdle()
        profiles.result = Result.success(profile("circle-1"))
        lookup.results = mapOf("circle-1" to Result.success(emptyList()))
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(listOf("circle-1"), creation.requestedCircleIds)
        assertEquals(listOf("circle-1"), lookup.requestedCircleIds)
        assertNull(viewModel.uiState.value.errorMsgRes)
      }

  @Test
  fun createFiltersBlankCircleIdsWhenLoadingTheActiveCircle() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile())
        val viewModel = viewModel()
        advanceUntilIdle()
        profiles.result = Result.success(profile(" ", "circle-1", ""))
        lookup.results = mapOf("circle-1" to Result.success(emptyList()))
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(listOf("circle-1"), creation.requestedCircleIds)
      }

  @Test
  fun createLoadsAnActiveCircleEvenWhenItsNameIsMissing() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile())
        val viewModel = viewModel()
        advanceUntilIdle()
        profiles.result = Result.success(profile("circle-1"))
        circles.failure = IllegalStateException("denied")
        lookup.results = mapOf("circle-1" to Result.success(emptyList()))
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        advanceUntilIdle()

        assertEquals("circle-1", viewModel.uiState.value.selectedCircleId)
        assertNull(viewModel.uiState.value.circleName)
        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(
            R.string.createInvitationErrorLoadCircle,
            viewModel.uiState.value.errorMsgRes,
        )
      }

  @Test
  fun createWhileLoadingCircleIsIgnored() =
      runTest(dispatcher) {
        val viewModel =
            CreateInvitationViewModel(
                initialState =
                    CreateInvitationUIState(
                        selectedCircleId = "circle-1",
                        circleName = "Grandma's circle",
                        isLoadingCircle = true,
                    ),
                profileRepository = profiles,
                creationRepository = creation,
                lookupRepository = lookup,
                activeCircleRepository = activeCircleRepository,
                circleRepository = circles,
                connectivityMonitor = connectivity,
            )

        viewModel.createInvitation()
        advanceUntilIdle()

        assertTrue(creation.requestedCircleIds.isEmpty())
        assertFalse(viewModel.uiState.value.isCreating)
        assertTrue(viewModel.uiState.value.isLoadingCircle)
      }

  @Test
  fun activeCircleBecomingNullClearsPreviousCircleData() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        val active = MutableStateFlow<String?>("circle-1")
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns active
        circles.names = mapOf("circle-1" to "Grandma's circle")
        lookup.results = mapOf("circle-1" to Result.success(listOf(invitation("OLD12345"))))
        val viewModel = viewModel()
        advanceUntilIdle()
        lookup.results = mapOf("circle-1" to Result.success(listOf(invitation("AB12CD34"))))
        creation.result = Result.success("AB12CD34")
        viewModel.createInvitation()
        advanceUntilIdle()
        viewModel.copyCode("AB12CD34")

        assertEquals("AB12CD34", viewModel.uiState.value.generatedCode)
        assertEquals(listOf(invitation("AB12CD34")), viewModel.uiState.value.invitations)
        assertEquals("AB12CD34", viewModel.uiState.value.codeToCopy)

        active.value = null
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.selectedCircleId)
        assertNull(viewModel.uiState.value.circleName)
        assertNull(viewModel.uiState.value.generatedCode)
        assertEquals(emptyList<InvitationSummary>(), viewModel.uiState.value.invitations)
        assertNull(viewModel.uiState.value.codeToCopy)
        assertNull(viewModel.uiState.value.copiedMessageRes)
        assertEquals(R.string.createInvitationErrorNoCircle, viewModel.uiState.value.errorMsgRes)
      }

  @Test
  fun createResultForAPreviousCircleDoesNotOverwriteTheNewCircle() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        val active = MutableStateFlow("circle-1")
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns active
        circles.names = mapOf("circle-1" to "Grandma's circle", "circle-2" to "Arthur's family")
        lookup.results =
            mapOf(
                "circle-1" to Result.success(listOf(invitation("OLD12345"))),
                "circle-2" to Result.success(listOf(invitation("NEW12345"))),
            )
        val viewModel = viewModel()
        advanceUntilIdle()
        creation.pause = true
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        runCurrent()
        assertTrue(viewModel.uiState.value.isCreating)

        active.value = "circle-2"
        advanceUntilIdle()
        assertEquals("circle-2", viewModel.uiState.value.selectedCircleId)
        assertNull(viewModel.uiState.value.generatedCode)

        creation.release.complete(Unit)
        advanceUntilIdle()

        assertEquals("circle-2", viewModel.uiState.value.selectedCircleId)
        assertEquals("Arthur's family", viewModel.uiState.value.circleName)
        assertNull(viewModel.uiState.value.generatedCode)
        assertEquals(listOf(invitation("NEW12345")), viewModel.uiState.value.invitations)
      }

  @Test
  fun staleInvitationRefreshAfterCreateDoesNotOverwriteTheNewCircle() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        val active = MutableStateFlow("circle-1")
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns active
        circles.names = mapOf("circle-1" to "Grandma's circle", "circle-2" to "Arthur's family")
        lookup.results =
            mapOf(
                "circle-1" to Result.success(listOf(invitation("OLD12345"))),
                "circle-2" to Result.success(listOf(invitation("NEW12345"))),
            )
        val viewModel = viewModel()
        advanceUntilIdle()

        lookup.gates["circle-1"] = CompletableDeferred()
        lookup.ignoreCancellationFor += "circle-1"
        lookup.results =
            mapOf(
                "circle-1" to Result.success(listOf(invitation("STALE123"))),
                "circle-2" to Result.success(listOf(invitation("NEW12345"))),
            )
        creation.pause = true
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        runCurrent()
        active.value = "circle-2"
        advanceUntilIdle()
        assertEquals(listOf(invitation("NEW12345")), viewModel.uiState.value.invitations)

        creation.release.complete(Unit)
        runCurrent()
        assertTrue(lookup.requestedCircleIds.count { it == "circle-1" } >= 2)

        lookup.gates.getValue("circle-1").complete(Unit)
        advanceUntilIdle()

        assertEquals("circle-2", viewModel.uiState.value.selectedCircleId)
        assertEquals(listOf(invitation("NEW12345")), viewModel.uiState.value.invitations)
        assertNull(viewModel.uiState.value.generatedCode)
      }

  @Test
  fun staleInvitationRefreshFailureAfterCreateDoesNotShowOnTheNewCircle() =
      runTest(dispatcher) {
        profiles.result = Result.success(profile("circle-1", "circle-2"))
        val active = MutableStateFlow("circle-1")
        every {
          activeCircleRepository.activeCircleId("caregiver-1", listOf("circle-1", "circle-2"))
        } returns active
        circles.names = mapOf("circle-1" to "Grandma's circle", "circle-2" to "Arthur's family")
        lookup.results =
            mapOf(
                "circle-1" to Result.success(listOf(invitation("OLD12345"))),
                "circle-2" to Result.success(listOf(invitation("NEW12345"))),
            )
        val viewModel = viewModel()
        advanceUntilIdle()

        lookup.gates["circle-1"] = CompletableDeferred()
        lookup.ignoreCancellationFor += "circle-1"
        lookup.results =
            mapOf(
                "circle-1" to Result.failure(IllegalStateException("stale")),
                "circle-2" to Result.success(listOf(invitation("NEW12345"))),
            )
        creation.pause = true
        creation.result = Result.success("AB12CD34")

        viewModel.createInvitation()
        runCurrent()
        active.value = "circle-2"
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMsgRes)

        creation.release.complete(Unit)
        runCurrent()
        lookup.gates.getValue("circle-1").complete(Unit)
        advanceUntilIdle()

        assertEquals("circle-2", viewModel.uiState.value.selectedCircleId)
        assertEquals(listOf(invitation("NEW12345")), viewModel.uiState.value.invitations)
        assertNull(viewModel.uiState.value.errorMsgRes)
      }

  @Test
  fun copyCodeExposesTheCodeAndTheMessageUntilCleared() =
      runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.copyCode("SECOND12")

        assertEquals("SECOND12", viewModel.uiState.value.codeToCopy)
        assertEquals(
            R.string.createInvitationCodeCopied,
            viewModel.uiState.value.copiedMessageRes,
        )

        viewModel.clearCopiedCode()

        assertNull(viewModel.uiState.value.codeToCopy)
        assertNull(viewModel.uiState.value.copiedMessageRes)
      }

  private fun viewModel() =
      CreateInvitationViewModel(
          profileRepository = profiles,
          creationRepository = creation,
          lookupRepository = lookup,
          activeCircleRepository = activeCircleRepository,
          circleRepository = circles,
          connectivityMonitor = connectivity,
      )

  private fun profile(vararg circleIds: String) =
      UserProfile(
          uid = "caregiver-1",
          role = Role.CAREGIVER,
          person = Person(id = "caregiver-1", firstName = "Ada"),
          circleIds = circleIds.toList(),
      )

  private fun invitation(code: String, status: InvitationStatus = InvitationStatus.ACTIVE) =
      InvitationSummary(
          code = code,
          createdAt = 1_700_000_000_000L,
          expiresAt = 1_700_000_000_000L + 86_400_000L,
          status = status,
      )
}

private class FakeProfileRepository(var result: Result<UserProfile?>) : ProfileRepository {
  override suspend fun createProfile(person: Person, role: Role): Result<Unit> = error("not used")

  override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> =
      error("not used")

  override suspend fun getCurrentProfile(): Result<UserProfile?> = result

  override suspend fun getProfile(uid: String): Result<UserProfile?> = result
}

private class FakeCareCircleRepository : CareCircleRepository {
  var names: Map<String, String> = emptyMap()
  var failure: Throwable? = null
  val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
  val ignoreCancellationFor = mutableSetOf<String>()

  override fun newId(): String = "new-id"

  override suspend fun getCircle(circleId: String): Result<CareCircle> {
    if (circleId in ignoreCancellationFor) {
      withContext(NonCancellable) { gates[circleId]?.await() }
    } else {
      gates[circleId]?.await()
    }
    failure?.let {
      return Result.failure(it)
    }
    return Result.success(CareCircle(id = circleId, name = names[circleId] ?: "Circle $circleId"))
  }

  override suspend fun addPerson(circleId: String, person: Person): Result<Person> =
      error("not used")
}

private class FakeLookupRepository : InvitationLookupRepository {
  val requestedCircleIds = mutableListOf<String>()
  var results: Map<String, Result<List<InvitationSummary>>> = emptyMap()
  val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
  val ignoreCancellationFor = mutableSetOf<String>()

  override suspend fun getInvitations(selectedCircleId: String): Result<List<InvitationSummary>> {
    requestedCircleIds += selectedCircleId
    if (selectedCircleId in ignoreCancellationFor) {
      withContext(NonCancellable) { gates[selectedCircleId]?.await() }
    } else {
      gates[selectedCircleId]?.await()
    }
    return results[selectedCircleId] ?: Result.success(emptyList())
  }
}

private class FakeCreationRepository : InvitationCreationRepository {
  val requestedCircleIds = mutableListOf<String>()
  var result: Result<String> = Result.success("AB12CD34")
  var pause = false
  var thrown: Exception? = null
  val release = CompletableDeferred<Unit>()

  override suspend fun createInvitation(selectedCircleId: String): Result<String> {
    requestedCircleIds += selectedCircleId
    if (pause) release.await()
    thrown?.let { throw it }
    return result
  }
}
