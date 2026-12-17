// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createCareCircle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.circle.RecordingActiveCircle
import com.github.se.amber.data.media.picture.FakeCurrentUser
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.onboarding.OnboardingError
import com.github.se.amber.data.onboarding.OnboardingRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkAll
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** Exercises onboarding behavior with a local repository; no Firebase service is contacted. */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateCareCircleViewModelTest {
  private val createdCircle = CareCircle(id = "circle-1", name = "Family")
  private val photos = FakePersonPhotoRepository()
  private val circles = mockk<CareCircleRepository>()
  private val activeCircles = RecordingActiveCircle()
  private lateinit var repository: FakeOnboardingRepository
  private lateinit var viewModel: CreateCareCircleViewModel

  @Before
  fun setUp() {
    Dispatchers.setMain(StandardTestDispatcher())
    repository = FakeOnboardingRepository(Result.success(createdCircle))
    photos.calls.clear()
    photos.photos.clear()
    photos.files.clear()
    photos.pendingPhoto = null
    photos.uploadGate = null
    // createInitialCareCircle returns the circle before its bucket exists.
    coEvery { circles.getCircle(any()) } returns
        Result.success(createdCircle.copy(storageBucket = "bucket"))
    activeCircles.stored.clear()
    viewModel = createViewModel(CoroutineScope(Dispatchers.Main))
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    unmockkAll()
  }

  @Test
  fun initialStateIsEmptyAndIdle() {
    assertEquals(CreateCareCircleUIState(), viewModel.uiState.value)
  }

  @Test
  fun typingStoresTheExactNameAndClearsValidationError() {
    viewModel.onNameChange(" ")
    assertEquals(
        UiText.Resource(R.string.createCareCircleNameRequired),
        viewModel.uiState.value.nameError,
    )

    viewModel.onNameChange("  Family  ")
    assertEquals("  Family  ", viewModel.uiState.value.name)
    assertNull(viewModel.uiState.value.nameError)
  }

  @Test
  fun typingStopsAtMaxLengthAndDropsControlCharacters() {
    viewModel.onNameChange("Fam\u0000ily\n" + "a".repeat(100))

    val name = viewModel.uiState.value.name
    assertEquals(InputValidation.SHORT_TEXT_MAX_LENGTH, name.length)
    assertTrue(name.startsWith("Familya"))
  }

  @Test
  fun blankSubmissionDisablesCreateUntilANameIsTyped() = runTest {
    viewModel.createCareCircle()
    advanceUntilIdle()
    assertFalse(viewModel.uiState.value.canCreate)

    viewModel.onNameChange("Family")
    assertTrue(viewModel.uiState.value.canCreate)
  }

  @Test
  fun blankSubmissionShowsFieldErrorWithoutCallingRepository() = runTest {
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertEquals(
        UiText.Resource(R.string.createCareCircleNameRequired),
        viewModel.uiState.value.nameError,
    )
    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(repository.submittedNames.isEmpty())
  }

  @Test
  fun submissionTrimsNameBeforeCreatingCircle() = runTest {
    viewModel.onNameChange("  Family  ")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertEquals(listOf("Family"), repository.submittedNames)
    assertTrue(viewModel.uiState.value.isCreated)
  }

  @Test
  fun successfulCreationEmitsEventAndDisablesFurtherEdits() = runTest {
    val file = File("pending.jpg")
    photos.pendingPhoto = file
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertEquals(Unit, viewModel.successEvents.first())
    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(listOf("uploadPendingPhoto circle-1"), photos.calls)
    assertEquals(file, photos.files.values.single())
    assertNull(photos.pendingPhoto)
    assertTrue(viewModel.uiState.value.isCreated)
    viewModel.onNameChange("Other")
    viewModel.createCareCircle()
    advanceUntilIdle()
    assertEquals("Family", viewModel.uiState.value.name)
    assertEquals(listOf("Family"), repository.submittedNames)
  }

  @Test
  fun theUploadContinuesAfterTheViewModelIsCleared() = runTest {
    val file = File("pending.jpg")
    photos.pendingPhoto = file
    photos.uploadGate = CompletableDeferred()
    val scoped = createViewModel(uploadScope = this)
    scoped.onNameChange("Family")
    scoped.createCareCircle()
    advanceUntilIdle()

    assertTrue(scoped.uiState.value.isCreated)
    assertTrue(photos.calls.isEmpty())

    clear(scoped)
    photos.uploadGate?.complete(Unit)
    advanceUntilIdle()

    assertEquals(file, photos.files.values.single())
    assertNull(photos.pendingPhoto)
  }

  @Test
  fun thePhotoUploadDoesNotHoldTheSpinner() = runTest {
    photos.uploadGate = CompletableDeferred()
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isCreated)
    assertFalse(viewModel.uiState.value.isLoading)
    assertTrue(photos.calls.isEmpty())

    photos.uploadGate?.complete(Unit)
    advanceUntilIdle()
    assertEquals(listOf("uploadPendingPhoto circle-1"), photos.calls)
  }

  @Test
  fun loadingBlocksDuplicateSubmissionAndEditing() = runTest {
    val pending = CompletableDeferred<Result<CareCircle>>()
    repository.pending = pending
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    runCurrent()

    viewModel.onNameChange("Other")
    viewModel.createCareCircle()
    assertTrue(viewModel.uiState.value.isLoading)
    assertEquals("Family", viewModel.uiState.value.name)
    assertEquals(listOf("Family"), repository.submittedNames)

    pending.complete(Result.success(createdCircle))
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isCreated)
  }

  @Test
  fun networkFailureLeavesFormReadyForRetry() = runTest {
    repository.result = Result.failure(OnboardingError.Network)
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertFalse(viewModel.uiState.value.isCreated)
    assertEquals("Family", viewModel.uiState.value.name)
    assertEquals(
        R.string.errorOffline,
        viewModel.errorEvents.first(),
    )

    repository.result = Result.success(createdCircle)
    viewModel.createCareCircle()
    advanceUntilIdle()
    assertTrue(viewModel.uiState.value.isCreated)
  }

  @Test
  fun thrownRepositoryExceptionShowsGenericRetryMessage() = runTest {
    repository.thrown = IllegalStateException("internal detail")
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertFalse(viewModel.uiState.value.isLoading)
    assertEquals(
        R.string.createCareCircleErrorUnknown,
        viewModel.errorEvents.first(),
    )
  }

  @Test
  fun authenticationFailureExplainsHowToRecover() = runTest {
    repository.result = Result.failure(OnboardingError.NotAuthenticated)
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertEquals(
        R.string.createCareCircleErrorSessionExpired,
        viewModel.errorEvents.first(),
    )
  }

  @Test
  fun permissionFailurePreservesEnteredNameAndEmitsError() = runTest {
    repository.result = Result.failure(OnboardingError.PermissionDenied)
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertEquals("Family", viewModel.uiState.value.name)
    assertFalse(viewModel.uiState.value.isCreated)
    assertFalse(viewModel.uiState.value.isLoading)

    assertEquals(
        R.string.createCareCircleErrorPermissionDenied,
        viewModel.errorEvents.first(),
    )
  }

  @Test
  fun everyOtherRepositoryFailureShowsItsOwnMessage() = runTest {
    val messages =
        mapOf(
            OnboardingError.InvalidCircleName to R.string.createCareCircleErrorInvalidName,
            OnboardingError.ProfileMissing to R.string.createCareCircleErrorProfileMissing,
            OnboardingError.InvalidProfile to R.string.createCareCircleErrorProfileMissing,
            OnboardingError.NotCaregiver to R.string.createCareCircleErrorNotCaregiver,
            OnboardingError.CareCircleAlreadyExists to R.string.createCareCircleErrorAlreadyExists,
        )
    viewModel.onNameChange("Family")

    messages.forEach { (error, message) ->
      repository.result = Result.failure(error)
      viewModel.createCareCircle()
      advanceUntilIdle()

      assertEquals(error.toString(), message, viewModel.errorEvents.first())
      assertFalse(viewModel.uiState.value.isCreated)
    }
  }

  @Test
  fun successfulCreationMakesTheNewCircleActive() = runTest {
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertEquals(listOf(UID to "circle-1"), activeCircles.stored)
  }

  @Test
  fun failedCreationLeavesTheActiveCircleUnchanged() = runTest {
    repository.result = Result.failure(OnboardingError.Network)
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertTrue(activeCircles.stored.isEmpty())
  }

  @Test
  fun creationSucceedsEvenWhenTheActiveCircleCannotBeStored() = runTest {
    activeCircles.failure = IllegalStateException("disk full")
    viewModel.onNameChange("Family")
    viewModel.createCareCircle()
    advanceUntilIdle()

    assertTrue(viewModel.uiState.value.isCreated)
  }

  @Test
  fun withoutRepositoriesGiven_theDefaultProvidersMakeTheNewCircleActive() = runTest {
    val defaultActiveCircles = useDefaultProviders()
    val defaults = viewModelWithDefaultRepositories()
    defaults.onNameChange("Family")
    defaults.createCareCircle()
    advanceUntilIdle()

    assertEquals(listOf(UID to "circle-1"), defaultActiveCircles.stored)
  }

  @Test
  fun withoutRepositoriesGiven_theDefaultCircleProviderSendsThePendingPhoto() = runTest {
    useDefaultProviders()
    val defaults = viewModelWithDefaultRepositories()
    defaults.onNameChange("Family")
    defaults.createCareCircle()
    advanceUntilIdle()

    assertEquals(listOf("uploadPendingPhoto circle-1"), photos.calls)
  }

  /**
   * Replaces the app-wide providers the ViewModel falls back on: circles come from [circles], [UID]
   * is signed in, and the returned store records the active circle. No Firebase is opened.
   */
  private fun useDefaultProviders(): RecordingActiveCircle {
    val defaultActiveCircles = RecordingActiveCircle()
    mockkObject(CareCircleRepositoryProvider.Companion)
    every { CareCircleRepositoryProvider.default } returns CareCircleRepositoryProvider { circles }
    mockkObject(ActiveCircleRepositoryProvider.Companion)
    every { ActiveCircleRepositoryProvider.default } returns
        ActiveCircleRepositoryProvider { defaultActiveCircles }
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns FakeCurrentUser(UID)
    return defaultActiveCircles
  }

  /** A ViewModel given no circle, active-circle or auth repository: it uses the providers. */
  private fun viewModelWithDefaultRepositories() =
      CreateCareCircleViewModel(repository, photos, uploadScope = CoroutineScope(Dispatchers.Main))

  /** The ViewModel under test, with [UID] signed in and every repository faked. */
  private fun createViewModel(uploadScope: CoroutineScope) =
      CreateCareCircleViewModel(
          repository,
          photos,
          circles,
          uploadScope,
          activeCircleRepository = activeCircles,
          authRepository = FakeCurrentUser(UID),
      )

  /** Clears [vm] the way Android does when its screen is gone: its store is cleared. */
  private fun clear(vm: CreateCareCircleViewModel) {
    val store = ViewModelStore()
    ViewModelProvider(
        store,
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
        },
    )[CreateCareCircleViewModel::class.java]
    store.clear()
  }

  private class FakeOnboardingRepository(var result: Result<CareCircle>) : OnboardingRepository {
    val submittedNames = mutableListOf<String>()
    var pending: CompletableDeferred<Result<CareCircle>>? = null
    var thrown: Exception? = null

    override suspend fun createInitialCareCircle(name: String): Result<CareCircle> {
      submittedNames += name
      thrown?.let { throw it }
      return pending?.await() ?: result
    }
  }

  private companion object {
    const val UID = "user-1"
  }
}
