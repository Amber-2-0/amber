// Written by Alaabrine with the aid of an AI coding agent
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.invitationRedemption

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.RecordingActiveCircle
import com.github.se.amber.data.invitation.InvitationError
import com.github.se.amber.data.invitation.InvitationRedemptionRepository
import com.github.se.amber.data.invitation.InvitationRedemptionResult
import com.github.se.amber.data.media.picture.FakeCurrentUser
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.onboarding.invitationRedemption.InvitationRedemptionUIState
import com.github.se.amber.ui.onboarding.invitationRedemption.InvitationRedemptionViewModel
import com.github.se.amber.ui.onboarding.invitationRedemption.errorMessage
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for
 * [com.github.se.amber.ui.onboarding.invitationRedemption.InvitationRedemptionViewModel] with a
 * mocked [InvitationRedemptionRepository].
 *
 * Repository Firebase/Functions coverage lives in FirebaseInvitationRedemptionRepositoryTest; this
 * class only verifies ViewModel validation and UI-state transitions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InvitationRedemptionViewModelTest {

  private lateinit var invitationRedemptionRepository: InvitationRedemptionRepository
  private val circles = mockk<CareCircleRepository>()
  private val photos = FakePersonPhotoRepository()
  private val activeCircles = RecordingActiveCircle()
  private var successCount = 0
  private var lastSuccessResult: InvitationRedemptionResult? = null
  private lateinit var viewModel: InvitationRedemptionViewModel
  private val onSuccess: (InvitationRedemptionResult) -> Unit = { result ->
    successCount++
    lastSuccessResult = result
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
    invitationRedemptionRepository = mockk()
    photos.calls.clear()
    photos.files.clear()
    photos.pendingPhoto = null
    photos.uploadGate = null
    activeCircles.stored.clear()
    activeCircles.gate = null
    coEvery { circles.getCircle(any()) } returns
        Result.success(CareCircle(id = "circle-1", storageBucket = "bucket"))
    successCount = 0
    lastSuccessResult = null
    viewModel =
        InvitationRedemptionViewModel(
            invitationRedemptionRepository = invitationRedemptionRepository,
            circleRepository = circles,
            photoRepository = photos,
            uploadScope = CoroutineScope(Dispatchers.Main),
            activeCircleRepository = activeCircles,
            authRepository = FakeCurrentUser(UID),
        )
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    unmockkAll()
  }

  // ---------- Initial state ----------

  @Test
  fun initialState_hasEmptyCodeAndNoErrors() {
    assertEquals(InvitationRedemptionUIState(), viewModel.uiState.value)
    assertNull(viewModel.uiState.value.errorMessage)
  }

  // ---------- onInviteCodeChange ----------

  @Test
  fun onInviteCodeChange_storesCodeInCapitalsWithoutSpacesCutAtCodeLength() {
    viewModel.onInviteCodeChange(" abcd 2345 xyz")

    assertEquals("ABCD2345", viewModel.uiState.value.inviteCode)
  }

  @Test
  fun onInviteCodeChange_characterCodesNeverUse_showsErrorAtOnceAndDisablesSubmit() {
    viewModel.onInviteCodeChange("AB0")

    val state = viewModel.uiState.value
    assertEquals(UiText.Resource(R.string.inputErrorInvitationCodeFormat), state.errorMessage)
    assertFalse(state.canSubmit)
  }

  @Test
  fun onSubmit_incompleteCode_setsErrorAndDoesNotCallRepository() = runTest {
    viewModel.onInviteCodeChange("ABCD")
    assertNull(viewModel.uiState.value.errorMessage) // still being typed

    viewModel.onSubmit()
    advanceUntilIdle()

    assertEquals(
        UiText.Plural(R.plurals.inputErrorIncomplete, InputValidation.INVITATION_CODE_LENGTH),
        viewModel.uiState.value.errorMessage,
    )
    coVerify(exactly = 0) { invitationRedemptionRepository.redeemInvitation(any()) }
  }

  @Test
  fun onInviteCodeChange_clearsRedemptionError() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.failure(InvitationError.InvalidCode)
    viewModel.onInviteCodeChange("BADC2345")
    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()
    assertEquals(
        UiText.Resource(InvitationError.InvalidCode.errorMessage()),
        viewModel.uiState.value.errorMessage,
    )

    viewModel.onInviteCodeChange("ABCD2345")

    assertNull(viewModel.uiState.value.errorMsgRes)
    assertNull(viewModel.uiState.value.errorMessage)
    assertEquals("ABCD2345", viewModel.uiState.value.inviteCode)
  }

  // ---------- Validation (no repository call) ----------

  @Test
  fun onSubmit_blankCode_setsDerivedErrorAndDoesNotCallRepository() = runTest {
    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.validationAttempted)
    assertEquals(UiText.Resource(R.string.invitationRedemptionCodeRequired), state.errorMessage)
    assertEquals("", state.inviteCode)
    assertFalse(state.isRedeeming)
    assertEquals(0, successCount)
    coVerify(exactly = 0) { invitationRedemptionRepository.redeemInvitation(any()) }
  }

  @Test
  fun onSubmit_whitespaceOnlyCode_treatedAsBlank() = runTest {
    viewModel.onInviteCodeChange("   ")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(UiText.Resource(R.string.invitationRedemptionCodeRequired), state.errorMessage)
    assertEquals("", state.inviteCode)
    coVerify(exactly = 0) { invitationRedemptionRepository.redeemInvitation(any()) }
  }

  // ---------- Successful redeem (mocked repository) ----------

  @Test
  fun onSubmit_patientSuccess_invokesOnSuccessAndClearsSaving() = runTest {
    val result = InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT)
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(result)
    viewModel.onInviteCodeChange("  abcd2345  ")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isRedeeming)
    assertNull(state.errorMessage)
    assertEquals(1, successCount)
    assertEquals(result, lastSuccessResult)
    assertEquals("ABCD2345", state.inviteCode)
    coVerify(exactly = 1) { invitationRedemptionRepository.redeemInvitation("ABCD2345") }
  }

  @Test
  fun onSubmit_caregiverSuccess_invokesOnSuccess() = runTest {
    val result = InvitationRedemptionResult(careCircleId = "circle-2", role = Role.CAREGIVER)
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(result)
    viewModel.onInviteCodeChange("CARE2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(result, lastSuccessResult)
    assertEquals(Role.CAREGIVER, lastSuccessResult?.role)
    coVerify(exactly = 1) { invitationRedemptionRepository.redeemInvitation("CARE2345") }
  }

  // ---------- Repository failures ----------

  @Test
  fun onSubmit_invalidCode_setsMappedError() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.failure(InvitationError.InvalidCode)
    viewModel.onInviteCodeChange("BADC2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isRedeeming)
    assertEquals(UiText.Resource(InvitationError.InvalidCode.errorMessage()), state.errorMessage)
    assertEquals(0, successCount)
  }

  @Test
  fun onSubmit_invitationNotFound_setsMappedError() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.failure(InvitationError.InvitationNotFound)
    viewModel.onInviteCodeChange("MSNG2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertEquals(
        UiText.Resource(InvitationError.InvitationNotFound.errorMessage()),
        viewModel.uiState.value.errorMessage,
    )
    assertEquals(0, successCount)
  }

  @Test
  fun onSubmit_networkError_setsMappedOfflineError() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.failure(InvitationError.Network)
    viewModel.onInviteCodeChange("NETW2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.errorOffline), viewModel.uiState.value.errorMessage)
    assertEquals(0, successCount)
    assertFalse(viewModel.uiState.value.isRedeeming)
  }

  @Test
  fun onSubmit_mapsEachInvitationErrorDistinctly() {
    val messages =
        listOf(
                InvitationError.InvalidCode,
                InvitationError.InvitationNotFound,
                InvitationError.InvitationExpired,
                InvitationError.InvitationAlreadyUsed,
                InvitationError.UserAlreadyBelongsToCircle,
                InvitationError.MissingOrInvalidUserProfile,
                InvitationError.InvalidOrUnavailableCareCircle,
                InvitationError.PatientSlotAlreadyOccupied,
                InvitationError.Network,
                InvitationError.Unknown(IllegalStateException("x")),
            )
            .map { it.errorMessage() }

    assertEquals(messages.size, messages.toSet().size)
  }

  @Test
  fun onSubmit_clearsPreviousErrorBeforeRetry() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returnsMany
        listOf(
            Result.failure(InvitationError.InvalidCode),
            Result.success(
                InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT),
            ),
        )
    viewModel.onInviteCodeChange("RTRY2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()
    assertEquals(
        UiText.Resource(InvitationError.InvalidCode.errorMessage()),
        viewModel.uiState.value.errorMessage,
    )

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMessage)
    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessResult?.role)
  }

  // ---------- Concurrent redeem guard ----------

  @Test
  fun onSubmit_whileRedeeming_ignoresSecondCall() = runTest {
    val pending = CompletableDeferred<Result<InvitationRedemptionResult>>()
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } coAnswers { pending.await() }
    viewModel.onInviteCodeChange("PEND2345")

    viewModel.onSubmit(onSuccess)
    runCurrent()
    assertTrue(viewModel.uiState.value.isRedeeming)

    viewModel.onSubmit(onSuccess)
    runCurrent()

    coVerify(exactly = 1) { invitationRedemptionRepository.redeemInvitation(any()) }

    pending.complete(
        Result.success(InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT)),
    )
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessResult?.role)
    assertFalse(viewModel.uiState.value.isRedeeming)
  }

  @Test
  fun onSubmit_afterSuccessfulRedeem_reinvokesOnSuccessWithoutRepository() = runTest {
    val result = InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT)
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(result)
    viewModel.onInviteCodeChange("CDEF2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()
    assertEquals(1, successCount)

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    coVerify(exactly = 1) { invitationRedemptionRepository.redeemInvitation(any()) }
    assertEquals(2, successCount)
    assertEquals(result, lastSuccessResult)
    assertEquals(listOf("uploadPendingPhoto circle-1"), photos.calls)
  }

  @Test
  fun onSubmit_uploadContinuesAfterTheViewModelIsCleared() = runTest {
    val file = File("pending.jpg")
    photos.pendingPhoto = file
    photos.uploadGate = CompletableDeferred()
    val scoped =
        InvitationRedemptionViewModel(
            invitationRedemptionRepository = invitationRedemptionRepository,
            circleRepository = circles,
            photoRepository = photos,
            uploadScope = this,
            activeCircleRepository = activeCircles,
            authRepository = FakeCurrentUser(UID),
        )
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT))
    scoped.onInviteCodeChange("CDEF2345")

    scoped.onSubmit(onSuccess)
    advanceUntilIdle()

    assertFalse(scoped.uiState.value.isRedeeming)
    assertEquals(1, successCount)
    assertTrue(photos.calls.isEmpty())

    clear(scoped)
    photos.uploadGate?.complete(Unit)
    advanceUntilIdle()

    assertEquals(file, photos.files.values.single())
    assertNull(photos.pendingPhoto)
  }

  @Test
  fun onSubmit_doesNotStayRedeemingWhileThePhotoUploads() = runTest {
    val file = File("pending.jpg")
    photos.pendingPhoto = file
    photos.uploadGate = CompletableDeferred()
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT))
    viewModel.onInviteCodeChange("CDEF2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isRedeeming)
    assertEquals(1, successCount)
    assertTrue(photos.calls.isEmpty())

    photos.uploadGate?.complete(Unit)
    advanceUntilIdle()
    assertEquals(listOf("uploadPendingPhoto circle-1"), photos.calls)
    assertEquals(file, photos.files.values.single())
  }

  @Test
  fun onSubmit_aMissingCircleStillRedeems() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(InvitationRedemptionResult(careCircleId = "circle-1", role = Role.PATIENT))
    coEvery { circles.getCircle(any()) } returns Result.failure(IllegalStateException("down"))
    viewModel.onInviteCodeChange("CDEF2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertTrue(photos.calls.isEmpty())
  }

  /** Clears [vm] the way Android does when its screen is gone: its store is cleared. */
  private fun clear(vm: InvitationRedemptionViewModel) {
    val store = ViewModelStore()
    ViewModelProvider(
        store,
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
        },
    )[InvitationRedemptionViewModel::class.java]
    store.clear()
  }

  // ---------- Active circle after a redeem ----------

  @Test
  fun onSubmit_caregiverSuccess_makesTheJoinedCircleActive() = runTest {
    redeem(Role.CAREGIVER)

    assertEquals(listOf(UID to "circle-2"), activeCircles.stored)
  }

  @Test
  fun onSubmit_caregiverSuccess_makesTheCircleActiveBeforeOnSuccess() = runTest {
    var storedAtSuccess: List<Pair<String, String>>? = null
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(InvitationRedemptionResult(careCircleId = "circle-2", role = Role.CAREGIVER))
    viewModel.onInviteCodeChange("ABCD2345")

    viewModel.onSubmit { storedAtSuccess = activeCircles.stored.toList() }
    advanceUntilIdle()

    assertEquals(listOf(UID to "circle-2"), storedAtSuccess)
  }

  @Test
  fun onSubmit_pressedAgainWhileTheCircleIsSwitched_doesNotCallOnSuccessYet() = runTest {
    activeCircles.gate = CompletableDeferred()
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(InvitationRedemptionResult(careCircleId = "circle-2", role = Role.CAREGIVER))
    viewModel.onInviteCodeChange("ABCD2345")
    viewModel.onSubmit(onSuccess)
    runCurrent()

    viewModel.onSubmit(onSuccess)
    runCurrent()

    assertEquals(0, successCount)
  }

  @Test
  fun onSubmit_patientSuccess_leavesTheActiveCircleUnchanged() = runTest {
    redeem(Role.PATIENT)

    assertTrue(activeCircles.stored.isEmpty())
  }

  @Test
  fun onSubmit_failure_leavesTheActiveCircleUnchanged() = runTest {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.failure(InvitationError.InvitationExpired)
    viewModel.onInviteCodeChange("ABCD2345")

    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()

    assertTrue(activeCircles.stored.isEmpty())
  }

  @Test
  fun onSubmit_caregiverSuccess_stillSucceedsWhenTheActiveCircleCannotBeStored() = runTest {
    activeCircles.failure = IllegalStateException("disk full")

    redeem(Role.CAREGIVER)

    assertEquals(1, successCount)
  }

  @Test
  fun onSubmit_withoutRepositoriesGiven_theDefaultProvidersMakeTheJoinedCircleActive() = runTest {
    val defaultActiveCircles = RecordingActiveCircle()
    mockkObject(ActiveCircleRepositoryProvider.Companion)
    every { ActiveCircleRepositoryProvider.default } returns
        ActiveCircleRepositoryProvider { defaultActiveCircles }
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns FakeCurrentUser(UID)
    viewModel =
        InvitationRedemptionViewModel(
            invitationRedemptionRepository = invitationRedemptionRepository,
            circleRepository = circles,
            photoRepository = photos,
            uploadScope = CoroutineScope(Dispatchers.Main),
        )

    redeem(Role.CAREGIVER)

    assertEquals(listOf(UID to "circle-2"), defaultActiveCircles.stored)
  }

  /** Redeems a valid code that joins "circle-2" with [role]. */
  private fun TestScope.redeem(role: Role) {
    coEvery { invitationRedemptionRepository.redeemInvitation(any()) } returns
        Result.success(InvitationRedemptionResult(careCircleId = "circle-2", role = role))
    viewModel.onInviteCodeChange("ABCD2345")
    viewModel.onSubmit(onSuccess)
    advanceUntilIdle()
  }

  private companion object {
    const val UID = "user-1"
  }
}
