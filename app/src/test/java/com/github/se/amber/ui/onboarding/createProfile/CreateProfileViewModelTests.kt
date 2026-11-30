// Written by Alaabrine with the aid of an AI coding agent
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.createProfile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.media.picture.capturedPictures
import com.github.se.amber.data.media.picture.reader
import com.github.se.amber.data.profile.ProfileCreationError
import com.github.se.amber.data.profile.ProfileReadError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileUpdateError
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.model.validation.InputValidation
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileUIState
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileViewModel
import com.github.se.amber.ui.onboarding.createProfile.PROFILE_LOAD_TIMEOUT
import com.github.se.amber.ui.utils.UiText
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Unit tests for [CreateProfileViewModel] with a mocked [ProfileRepository].
 *
 * Repository Firebase/emulator coverage lives in FirebaseProfileRepositoryTest and related emulator
 * suites; this class only verifies ViewModel validation and UI-state transitions.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateProfileViewModelTests {

  private val testDispatcher = StandardTestDispatcher()
  private lateinit var profileRepository: ProfileRepository
  private var successCount = 0
  private var lastSuccessRole: Role? = null
  private lateinit var viewModel: CreateProfileViewModel
  private val onSuccess: (Role) -> Unit = { role ->
    successCount++
    lastSuccessRole = role
  }

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    profileRepository = mockk()
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)
    successCount = 0
    lastSuccessRole = null
    viewModel = CreateProfileViewModel(profileRepository = profileRepository)
    // the start-up read finds no saved profile, so each test starts from the empty form
    testDispatcher.scheduler.advanceUntilIdle()
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    unmockkAll()
  }

  // ---------- Initial state ----------

  @Test
  fun withNoSavedProfile_theFormStartsEmptyWithNoErrors() {
    assertEquals(CreateProfileUIState(), viewModel.uiState.value)
    assertNull(viewModel.uiState.value.nameError)
    assertNull(viewModel.uiState.value.surnameError)
    assertNull(viewModel.uiState.value.nicknameError)
  }

  // ---------- Saved profile read on start ----------

  @Test
  fun aSavedProfileFillsTheFormAndOnlyAChangedRoleIsWritten() = runTest {
    // e.g. after a relaunch: the profile was saved before the app was closed
    val saved = savedProfile(role = Role.PATIENT, nickname = NICKNAME)
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns Result.success(Unit)
    val relaunched = viewModelLoading { Result.success(saved) }
    advanceUntilIdle()

    val state = relaunched.uiState.value
    assertEquals(saved.person.firstName, state.name)
    assertEquals(saved.person.lastName, state.surname)
    assertEquals(NICKNAME, state.nickname)
    assertFalse(state.isLoading)
    assertTrue(state.canSubmit)

    // the same role with unchanged details only navigates
    relaunched.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()
    assertEquals(Role.PATIENT, lastSuccessRole)
    coVerify(exactly = 0) { profileRepository.updateOnboardingProfile(any(), any()) }

    // another role updates the saved profile
    relaunched.onRoleSelected(Role.CAREGIVER, onSuccess)
    advanceUntilIdle()
    assertEquals(Role.CAREGIVER, lastSuccessRole)
    coVerify(exactly = 1) {
      profileRepository.updateOnboardingProfile(
          person =
              Person(
                  firstName = saved.person.firstName,
                  lastName = saved.person.lastName,
                  nickname = NICKNAME,
              ),
          role = Role.CAREGIVER,
      )
    }
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  @Test
  fun whileTheSavedProfileLoads_rolesAreIgnoredAndOnlyTheUntouchedFieldsAreFilled() = runTest {
    val saved = savedProfile(role = Role.PATIENT, nickname = NICKNAME)
    val load = CompletableDeferred<Result<UserProfile?>>()
    val loading = viewModelLoading { load.await() }
    runCurrent()
    val typed = "Grace"
    loading.onNameChange(typed)

    assertTrue(loading.uiState.value.isLoading)
    assertFalse(loading.uiState.value.canSubmit)
    loading.onRoleSelected(Role.PATIENT, onSuccess)
    runCurrent()
    assertNull(lastSuccessRole)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }

    load.complete(Result.success(saved))
    advanceUntilIdle()

    // the typed name is kept; the surname and nickname the user didn't touch are still filled
    val state = loading.uiState.value
    assertEquals(typed, state.name)
    assertEquals(SURNAME, state.surname)
    assertEquals(NICKNAME, state.nickname)
    assertFalse(state.isLoading)
    assertTrue(state.canSubmit)

    // Only a nickname typed: kept, and the names are filled
    val nicknameLoad = CompletableDeferred<Result<UserProfile?>>()
    val nicknameFirst = viewModelLoading { nicknameLoad.await() }
    runCurrent()
    nicknameFirst.onNicknameChange(typed)
    nicknameLoad.complete(Result.success(saved))
    advanceUntilIdle()
    assertEquals(NAME, nicknameFirst.uiState.value.name)
    assertEquals(SURNAME, nicknameFirst.uiState.value.surname)
    assertEquals(typed, nicknameFirst.uiState.value.nickname)

    // Typed, then deleted: the user cleared those fields, so the saved values don't come back
    val clearedLoad = CompletableDeferred<Result<UserProfile?>>()
    val cleared = viewModelLoading { clearedLoad.await() }
    runCurrent()
    cleared.onSurnameChange(typed)
    cleared.onSurnameChange("")
    cleared.onNicknameChange(typed)
    cleared.onNicknameChange("")
    clearedLoad.complete(Result.success(saved))
    advanceUntilIdle()
    assertEquals(NAME, cleared.uiState.value.name)
    assertEquals("", cleared.uiState.value.surname)
    assertEquals("", cleared.uiState.value.nickname)
  }

  @Test
  fun aFailedLoadClearsTheLoadingFlagAndTheEmptyFormStillCreatesTheProfile() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    val offline = viewModelLoading { Result.failure(ProfileReadError.Network) }
    advanceUntilIdle()

    // no error for the read: the form works as if there were no profile
    assertEquals(CreateProfileUIState(), offline.uiState.value)

    offline.fillValidNameAndSurname()
    offline.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(Role.PATIENT, lastSuccessRole)
    coVerify(exactly = 1) {
      profileRepository.createProfile(
          person = Person(firstName = NAME, lastName = SURNAME),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun aLoadThatNeverAnswersStopsWaitingAfterTheTimeout() = runTest {
    val stuck = viewModelLoading { awaitCancellation() }
    runCurrent()
    assertTrue(stuck.uiState.value.isLoading)

    // still waiting just before the timeout, so it really waits for PROFILE_LOAD_TIMEOUT
    advanceTimeBy(PROFILE_LOAD_TIMEOUT - 1.milliseconds)
    runCurrent()
    assertTrue(stuck.uiState.value.isLoading)

    advanceTimeBy(1.milliseconds)
    runCurrent()

    // not loading anymore, and the form is empty as if there were no profile
    assertEquals(CreateProfileUIState(), stuck.uiState.value)
  }

  @Test
  fun closingTheScreenWhileTheProfileLoadsClearsTheLoadingFlag() = runTest {
    val closed = viewModelLoading { awaitCancellation() }
    runCurrent()
    assertTrue(closed.uiState.value.isLoading)

    clear(closed)
    runCurrent()

    assertFalse(closed.uiState.value.isLoading)
  }

  // ---------- Name format ----------

  @Test
  fun nameWithDigitsOrSymbols_showsFormatErrorAtOnceAndDisablesRoles() {
    viewModel.onNameChange("Ada2")
    viewModel.onSurnameChange("Love!ace")

    val state = viewModel.uiState.value
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), state.nameError)
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), state.surnameError)
    assertFalse(state.canSubmit)

    // A valid name isn't enough while the surname is refused
    viewModel.onNameChange(NAME)
    assertFalse(viewModel.uiState.value.canSubmit)
  }

  @Test
  fun typingStopsAtNameMaxLength() {
    viewModel.onNameChange("A".repeat(InputValidation.NAME_MAX_LENGTH + 20))

    assertEquals(InputValidation.NAME_MAX_LENGTH, viewModel.uiState.value.name.length)
  }

  @Test
  fun onRoleSelected_unfinishedName_showsErrorWithoutCallingRepository() = runTest {
    viewModel.onNameChange("Anne-")
    viewModel.onSurnameChange("Hopper")
    assertNull(viewModel.uiState.value.nameError) // may still become "Anne-Marie"

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), viewModel.uiState.value.nameError)
    assertEquals(0, successCount)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  // ---------- onNameChange / onSurnameChange ----------

  @Test
  fun onNameChange_updatesNameInState() {
    viewModel.onNameChange(NAME)

    assertEquals(NAME, viewModel.uiState.value.name)
  }

  @Test
  fun onSurnameChange_updatesSurnameInState() {
    viewModel.onSurnameChange(SURNAME)

    assertEquals(SURNAME, viewModel.uiState.value.surname)
  }

  @Test
  fun onNicknameChange_updatesNicknameAndStopsAtNameMaxLength() {
    viewModel.onNicknameChange(NICKNAME)

    assertEquals(NICKNAME, viewModel.uiState.value.nickname)

    viewModel.onNicknameChange("A".repeat(InputValidation.NAME_MAX_LENGTH + 20))

    assertEquals(InputValidation.NAME_MAX_LENGTH, viewModel.uiState.value.nickname.length)
  }

  @Test
  fun onNameChange_clearsDerivedNameErrorWhenValueIsNonBlank() {
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    assertEquals(UiText.Resource(R.string.createProfileFillOut), viewModel.uiState.value.nameError)

    viewModel.onNameChange(NAME)

    assertNull(viewModel.uiState.value.nameError)
    assertEquals(NAME, viewModel.uiState.value.name)
  }

  @Test
  fun onSurnameChange_clearsDerivedSurnameErrorWhenValueIsNonBlank() {
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    assertEquals(
        UiText.Resource(R.string.createProfileFillOut),
        viewModel.uiState.value.surnameError,
    )

    viewModel.onSurnameChange(SURNAME)

    assertNull(viewModel.uiState.value.surnameError)
    assertEquals(SURNAME, viewModel.uiState.value.surname)
  }

  @Test
  fun onNameChange_keepsDerivedNameErrorWhenValueIsStillBlank() {
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    assertEquals(UiText.Resource(R.string.createProfileFillOut), viewModel.uiState.value.nameError)

    viewModel.onNameChange("   ")

    assertEquals(UiText.Resource(R.string.createProfileFillOut), viewModel.uiState.value.nameError)
  }

  // ---------- Validation (no repository call) ----------

  @Test
  fun onRoleSelected_blankFields_setsDerivedErrorsAndDoesNotCallRepository() = runTest {
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertTrue(state.validationAttempted)
    assertEquals(UiText.Resource(R.string.createProfileFillOut), state.nameError)
    assertEquals(UiText.Resource(R.string.createProfileFillOut), state.surnameError)
    assertEquals("", state.name)
    assertEquals("", state.surname)
    assertFalse(state.isSaving)
    assertNull(state.errorMsgRes)
    assertEquals(0, successCount)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_whitespaceOnlyFields_treatedAsBlankAndDoesNotCallRepository() = runTest {
    viewModel.onNameChange("   ")
    viewModel.onSurnameChange("\t")

    viewModel.onRoleSelected(Role.CAREGIVER, onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(UiText.Resource(R.string.createProfileFillOut), state.nameError)
    assertEquals(UiText.Resource(R.string.createProfileFillOut), state.surnameError)
    assertEquals("", state.name)
    assertEquals("", state.surname)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_blankNameOnly_setsNameErrorAndDoesNotCallRepository() = runTest {
    viewModel.onSurnameChange(SURNAME)

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertEquals(UiText.Resource(R.string.createProfileFillOut), state.nameError)
    assertNull(state.surnameError)
    assertEquals(SURNAME, state.surname)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_blankSurnameOnly_setsSurnameErrorAndDoesNotCallRepository() = runTest {
    viewModel.onNameChange(NAME)

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertNull(state.nameError)
    assertEquals(UiText.Resource(R.string.createProfileFillOut), state.surnameError)
    assertEquals(NAME, state.name)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  // ---------- Successful create (mocked repository) ----------

  @Test
  fun onRoleSelected_patientSuccess_invokesOnSuccessAndClearsSaving() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    viewModel.onNameChange("  Ada  ")
    viewModel.onSurnameChange("  Lovelace  ")

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isSaving)
    assertNull(state.errorMsgRes)
    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
    assertEquals(NAME, state.name)
    assertEquals(SURNAME, state.surname)
    coVerify(exactly = 1) {
      profileRepository.createProfile(
          person = Person(firstName = NAME, lastName = SURNAME),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_withNickname_sendsTrimmedNickname() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    viewModel.onNameChange(NAME)
    viewModel.onSurnameChange(SURNAME)
    viewModel.onNicknameChange("  $NICKNAME  ")

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(NICKNAME, viewModel.uiState.value.nickname)
    assertEquals(1, successCount)
    coVerify(exactly = 1) {
      profileRepository.createProfile(
          person = Person(firstName = NAME, lastName = SURNAME, nickname = NICKNAME),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_blankNickname_staysValidAndSendsNull() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    viewModel.onNameChange(NAME)
    viewModel.onSurnameChange(SURNAME)
    viewModel.onNicknameChange("   ")

    assertNull(viewModel.uiState.value.nicknameError)
    assertTrue(viewModel.uiState.value.canSubmit)

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals("", viewModel.uiState.value.nickname)
    coVerify(exactly = 1) {
      profileRepository.createProfile(
          person = Person(firstName = NAME, lastName = SURNAME, nickname = null),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_invalidNickname_showsFormatErrorAndDoesNotCallRepository() = runTest {
    viewModel.onNameChange(NAME)
    viewModel.onSurnameChange(SURNAME)
    viewModel.onNicknameChange("Ada2")

    val state = viewModel.uiState.value
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), state.nicknameError)
    assertFalse(state.canSubmit)

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(0, successCount)
    coVerify(exactly = 0) { profileRepository.createProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_caregiverSuccess_invokesOnSuccess() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    viewModel.onNameChange("Grace")
    viewModel.onSurnameChange("Hopper")

    viewModel.onRoleSelected(Role.CAREGIVER, onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(Role.CAREGIVER, lastSuccessRole)
    coVerify(exactly = 1) {
      profileRepository.createProfile(
          person = Person(firstName = "Grace", lastName = "Hopper"),
          role = Role.CAREGIVER,
      )
    }
  }

  // ---------- Repository failures ----------

  @Test
  fun onRoleSelected_invalidPersonDetails_setsMappedSubmitError() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.InvalidPersonDetails)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(
        R.string.createProfileErrorInvalidName,
        viewModel.uiState.value.errorMsgRes,
    )
    assertEquals(0, successCount)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun onRoleSelected_profileAlreadyInACircle_keepsTheExistingRoleMessage() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(savedProfile(role = Role.CAREGIVER, circleIds = listOf("circle-1")))
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    val state = viewModel.uiState.value
    assertFalse(state.isSaving)
    assertEquals(0, successCount)
    assertEquals(R.string.createProfileErrorExists, state.errorMsgRes)
    coVerify(exactly = 0) { profileRepository.updateOnboardingProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_existingProfileWithNoCircle_writesTheNewlySelectedRole() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    // A blank circle id is no circle
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(savedProfile(role = Role.CAREGIVER, circleIds = listOf("")))
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns Result.success(Unit)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
    coVerify(exactly = 1) {
      profileRepository.updateOnboardingProfile(
          person = Person(firstName = NAME, lastName = SURNAME),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_existingProfileAlreadyMatching_navigatesWithoutAnotherWrite() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(savedProfile(role = Role.PATIENT))
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
    coVerify(exactly = 0) { profileRepository.updateOnboardingProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_missingProfileAfterAlreadyExists_keepsTheExistingProfileMessage() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(0, successCount)
    assertEquals(
        R.string.createProfileErrorExists,
        viewModel.uiState.value.errorMsgRes,
    )
    coVerify(exactly = 0) { profileRepository.updateOnboardingProfile(any(), any()) }
  }

  @Test
  fun onRoleSelected_existingProfileUpdateFails_showsTheAlreadyInCircleMessage() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(savedProfile(role = Role.CAREGIVER))
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns
        Result.failure(ProfileUpdateError.AlreadyInCareCircle)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(0, successCount)
    assertEquals(
        R.string.createProfileErrorAlreadyInCircle,
        viewModel.uiState.value.errorMsgRes,
    )
  }

  @Test
  fun onRoleSelected_unreadableExistingProfile_showsTheSessionError() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.failure(ProfileReadError.NotAuthenticated)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(0, successCount)
    assertEquals(
        R.string.createProfileErrorSessionExpired,
        viewModel.uiState.value.errorMsgRes,
    )
  }

  @Test
  fun onRoleSelected_networkError_setsMappedOfflineSubmitError() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.Network)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.CAREGIVER, onSuccess)
    advanceUntilIdle()

    assertEquals(
        R.string.createProfileErrorOffline,
        viewModel.uiState.value.errorMsgRes,
    )
    assertEquals(0, successCount)
  }

  @Test
  fun onRoleSelected_genericFailure_usesFallbackMessage() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(IllegalStateException("boom"))
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(
        R.string.createProfileErrorUnknown,
        viewModel.uiState.value.errorMsgRes,
    )
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun onRoleSelected_clearsPreviousSubmitErrorBeforeRetry() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returnsMany
        listOf(
            Result.failure(ProfileCreationError.Network),
            Result.success(Unit),
        )
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()
    assertEquals(
        R.string.createProfileErrorOffline,
        viewModel.uiState.value.errorMsgRes,
    )

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertNull(viewModel.uiState.value.errorMsgRes)
    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
  }

  // ---------- Concurrent save guard ----------

  @Test
  fun onRoleSelected_whileSaving_ignoresSecondCall() = runTest {
    val pending = CompletableDeferred<Result<Unit>>()
    coEvery { profileRepository.createProfile(any(), any()) } coAnswers { pending.await() }
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    runCurrent()
    assertTrue(viewModel.uiState.value.isSaving)

    viewModel.onRoleSelected(Role.CAREGIVER, onSuccess)
    runCurrent()

    coVerify(exactly = 1) { profileRepository.createProfile(any(), any()) }

    pending.complete(Result.success(Unit))
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
    assertFalse(viewModel.uiState.value.isSaving)
  }

  @Test
  fun onRoleSelected_sameRoleAgain_navigatesWithoutAnotherWrite() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()
    assertEquals(1, successCount)

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    coVerify(exactly = 1) { profileRepository.createProfile(any(), any()) }
    coVerify(exactly = 0) { profileRepository.updateOnboardingProfile(any(), any()) }
    assertEquals(2, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
  }

  @Test
  fun onRoleSelected_differentRoleAfterCreate_updatesTheStoredRole() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns Result.success(Unit)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    viewModel.onRoleSelected(Role.CAREGIVER, onSuccess)
    advanceUntilIdle()

    coVerify(exactly = 1) { profileRepository.createProfile(any(), Role.PATIENT) }
    coVerify(exactly = 1) {
      profileRepository.updateOnboardingProfile(
          person = Person(firstName = NAME, lastName = SURNAME),
          role = Role.CAREGIVER,
      )
    }
    assertEquals(2, successCount)
    assertEquals(Role.CAREGIVER, lastSuccessRole)
    assertNull(viewModel.uiState.value.errorMsgRes)
  }

  @Test
  fun onRoleSelected_updateRejectedBecauseTheUserJoined_showsTheAlreadyInCircleMessage() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns
        Result.failure(ProfileUpdateError.AlreadyInCareCircle)
    fillValidNameAndSurname()

    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()
    viewModel.onRoleSelected(Role.CAREGIVER, onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertEquals(Role.PATIENT, lastSuccessRole)
    assertEquals(
        R.string.createProfileErrorAlreadyInCircle,
        viewModel.uiState.value.errorMsgRes,
    )
  }

  @Test
  fun onRoleSelected_everyUpdateOrReadFailure_showsItsOwnMessage() = runTest {
    val updateFailures =
        mapOf(
            ProfileUpdateError.InvalidPersonDetails to R.string.createProfileErrorInvalidName,
            ProfileUpdateError.NotAuthenticated to R.string.createProfileErrorSessionExpired,
            ProfileUpdateError.PermissionDenied to R.string.createProfileErrorPermissionDenied,
            ProfileUpdateError.Network to R.string.createProfileErrorOffline,
        )
    val readFailures =
        mapOf(
            ProfileReadError.PermissionDenied to R.string.createProfileErrorPermissionDenied,
            ProfileReadError.Network to R.string.createProfileErrorOffline,
        )
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)

    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(savedProfile(role = Role.CAREGIVER))
    updateFailures.forEach { (error, message) ->
      coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns
          Result.failure(error)
      assertEquals(error.toString(), message, failedMessageOfAFreshScreen())
    }
    readFailures.forEach { (error, message) ->
      coEvery { profileRepository.getCurrentProfile() } returns Result.failure(error)
      assertEquals(error.toString(), message, failedMessageOfAFreshScreen())
    }
    assertEquals(0, successCount)
  }

  @Test
  fun onRoleSelected_existingProfileWithSameRoleButOtherName_writesTheTypedName() = runTest {
    val otherNames =
        listOf(
            Person(id = "uid", firstName = "Grace", lastName = SURNAME),
            Person(id = "uid", firstName = NAME, lastName = "Byron"),
        )
    coEvery { profileRepository.createProfile(any(), any()) } returns
        Result.failure(ProfileCreationError.ProfileAlreadyExists)
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns Result.success(Unit)

    otherNames.forEach { stored ->
      coEvery { profileRepository.getCurrentProfile() } returns
          Result.success(savedProfile(role = Role.PATIENT).copy(person = stored))
      viewModel = CreateProfileViewModel(profileRepository = profileRepository)
      // the role buttons wait for the start-up read of the saved profile
      advanceUntilIdle()
      fillValidNameAndSurname()
      viewModel.onRoleSelected(Role.PATIENT, onSuccess)
      advanceUntilIdle()
    }

    assertEquals(otherNames.size, successCount)
    coVerify(exactly = otherNames.size) {
      profileRepository.updateOnboardingProfile(
          person = Person(firstName = NAME, lastName = SURNAME),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_sameRoleAfterEditingAName_savesTheEditedName() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns Result.success(Unit)
    fillValidNameAndSurname()
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    viewModel.onNameChange("Grace")
    viewModel.onRoleSelected(Role.PATIENT)
    advanceUntilIdle()
    viewModel.onSurnameChange("Hopper")
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(2, successCount)
    coVerify(exactly = 1) {
      profileRepository.updateOnboardingProfile(
          person = Person(firstName = "Grace", lastName = SURNAME),
          role = Role.PATIENT,
      )
    }
    coVerify(exactly = 1) {
      profileRepository.updateOnboardingProfile(
          person = Person(firstName = "Grace", lastName = "Hopper"),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_sameRoleAfterEditingNickname_savesTheEditedNickname() = runTest {
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns Result.success(Unit)
    fillValidNameAndSurname()
    viewModel.onNicknameChange(NICKNAME)
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    viewModel.onNicknameChange(NAME)
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(2, successCount)
    coVerify(exactly = 1) {
      profileRepository.updateOnboardingProfile(
          person = Person(firstName = NAME, lastName = SURNAME, nickname = NAME),
          role = Role.PATIENT,
      )
    }
  }

  @Test
  fun onRoleSelected_existingProfileWithSameRoleButOtherNickname_writesTheTypedNickname() =
      runTest {
        coEvery { profileRepository.createProfile(any(), any()) } returns
            Result.failure(ProfileCreationError.ProfileAlreadyExists)
        coEvery { profileRepository.getCurrentProfile() } returns
            Result.success(savedProfile(role = Role.PATIENT, nickname = "Old"))
        coEvery { profileRepository.updateOnboardingProfile(any(), any()) } returns
            Result.success(Unit)
        fillValidNameAndSurname()
        viewModel.onNicknameChange(NICKNAME)

        viewModel.onRoleSelected(Role.PATIENT, onSuccess)
        advanceUntilIdle()

        assertEquals(1, successCount)
        coVerify(exactly = 1) {
          profileRepository.updateOnboardingProfile(
              person = Person(firstName = NAME, lastName = SURNAME, nickname = NICKNAME),
              role = Role.PATIENT,
          )
        }
      }

  @Test
  fun onRoleSelected_existingProfileAlreadyMatchingIncludingNickname_navigatesWithoutWrite() =
      runTest {
        coEvery { profileRepository.createProfile(any(), any()) } returns
            Result.failure(ProfileCreationError.ProfileAlreadyExists)
        coEvery { profileRepository.getCurrentProfile() } returns
            Result.success(savedProfile(role = Role.PATIENT, nickname = NICKNAME))
        fillValidNameAndSurname()
        viewModel.onNicknameChange(NICKNAME)

        viewModel.onRoleSelected(Role.PATIENT, onSuccess)
        advanceUntilIdle()

        assertEquals(1, successCount)
        coVerify(exactly = 0) { profileRepository.updateOnboardingProfile(any(), any()) }
      }

  // ---------- Profile photo ----------

  @Test
  fun aGalleryFileIsSavedAndTheStateKeepsItsPath() = runTest {
    val file = tempPhoto("gallery")
    val photos = FakePersonPhotoRepository()
    val screen = photoScreen(photos, galleryFile(file))
    screen.selectPicture("content://gallery/1")
    awaitNotBusy(screen)

    assertEquals(listOf("savePendingPhoto"), photos.calls)
    assertSame(file, photos.pendingPhoto)
    assertEquals(file.path, screen.uiState.value.photoPreviewPath)
    assertNull(screen.uiState.value.photoErrorRes)
  }

  @Test
  fun aCameraFileIsSavedAndTheStateKeepsItsPath() = runTest {
    val file = tempPhoto("camera")
    val photos = FakePersonPhotoRepository()
    val camera = CameraFiles(file)
    val screen = photoScreen(photos, camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()
    screen.onPictureCaptured(camera.uri)
    awaitNotBusy(screen)

    assertEquals(listOf("savePendingPhoto"), photos.calls)
    assertSame(file, photos.pendingPhoto)
    assertEquals(file.path, screen.uiState.value.photoPreviewPath)
    assertNull(screen.uiState.value.photoErrorRes)
  }

  @Test
  fun aFailedSaveSetsCannotPreparePhotoAndKeepsThePreviousPath() = runTest {
    val first = tempPhoto("first")
    val second = tempPhoto("second")
    val queued = ArrayDeque(listOf(first, second))
    val photos = FakePersonPhotoRepository()
    val screen =
        photoScreen(
            photos,
            SelectedPictureReader {
              PickedImage(queued.removeFirst(), REJECTED_EDGE, REJECTED_EDGE)
            },
        )
    screen.selectPicture("content://gallery/1")
    awaitNotBusy(screen)

    photos.error = PersonPhotoError.CannotPreparePhoto
    screen.selectPicture("content://gallery/2")
    awaitNotBusy(screen)

    assertEquals(first.path, screen.uiState.value.photoPreviewPath)
    assertEquals(
        R.string.createProfileErrorCannotPreparePhoto,
        screen.uiState.value.photoErrorRes,
    )
    assertSame(first, photos.pendingPhoto)
    assertEquals(listOf("savePendingPhoto", "savePendingPhoto"), photos.calls)
  }

  @Test
  fun anyOtherPhotoErrorSetsTheGenericMessage() = runTest {
    val errors =
        listOf(
            PersonPhotoError.NotAuthenticated,
            PersonPhotoError.NoStorageBucket,
            PersonPhotoError.PermissionDenied,
            PersonPhotoError.Network,
            PersonPhotoError.Unknown(IllegalStateException("photo")),
        )
    val files = mutableListOf<File>()
    try {
      errors.forEach { error ->
        val file = tempPhoto("rejected")
        files += file
        val photos = FakePersonPhotoRepository().apply { this.error = error }
        val screen = photoScreen(photos, galleryFile(file))
        screen.selectPicture("content://gallery/rejected")
        awaitNotBusy(screen)
        assertEquals(
            error.toString(),
            R.string.createProfileErrorPhoto,
            screen.uiState.value.photoErrorRes,
        )
        assertNull(screen.uiState.value.photoPreviewPath)
        assertEquals(listOf("savePendingPhoto"), photos.calls)
        assertNull(photos.pendingPhoto)
      }
    } finally {
      files.forEach { it.delete() }
    }
  }

  @Test
  fun aCancelledReadSetsNoErrorAndSavesNothing() = runTest {
    val photos = FakePersonPhotoRepository()
    val screen =
        photoScreen(photos, SelectedPictureReader { throw CancellationException("stopped") })
    screen.selectPicture("content://gallery/cancel")
    awaitNotBusy(screen)

    assertNull(screen.uiState.value.photoErrorRes)
    assertNull(screen.uiState.value.photoPreviewPath)
    assertTrue(photos.calls.isEmpty())
    assertFalse(screen.uiState.value.isPhotoBusy)
  }

  @Test
  fun clearingTheViewModelDiscardsTheSessionPreviewFile() = runTest {
    val file = tempPhoto("session")
    val photos = FakePersonPhotoRepository()
    val screen = photoScreen(photos, galleryFile(file))
    screen.selectPicture("content://gallery/session")
    awaitNotBusy(screen)
    assertTrue(file.exists())

    clear(screen)
    testDispatcher.scheduler.advanceUntilIdle()

    assertFalse(file.exists())
    assertSame(file, photos.pendingPhoto)
  }

  @Test
  fun aPhotoSaveInProgressDoesNotBlockOrLoseTheProfileSave() = runTest {
    val gate = CompletableDeferred<Unit>()
    val file = tempPhoto("during-save")
    val photos = FakePersonPhotoRepository().apply { beforeSave = { gate.await() } }
    coEvery { profileRepository.createProfile(any(), any()) } returns Result.success(Unit)
    val screen = photoScreen(photos, galleryFile(file))
    screen.selectPicture("content://gallery/during")
    runCurrent()
    assertTrue(screen.uiState.value.isPhotoBusy)

    screen.onNameChange(NAME)
    screen.onSurnameChange(SURNAME)
    screen.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    assertEquals(1, successCount)
    assertTrue(photos.calls.isEmpty())
    gate.complete(Unit)
    awaitNotBusy(screen)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
    assertEquals(file.path, screen.uiState.value.photoPreviewPath)
    file.delete()
  }

  @Test
  fun aSecondGalleryPhotoDeletesThePreviousPreviewFile() = runTest {
    val first = tempPhoto("first-kept")
    val second = tempPhoto("second-kept")
    try {
      val queued = ArrayDeque(listOf(first, second))
      val photos = FakePersonPhotoRepository()
      val screen =
          photoScreen(
              photos,
              SelectedPictureReader {
                PickedImage(queued.removeFirst(), GALLERY_WIDTH, GALLERY_HEIGHT)
              },
          )
      screen.selectPicture("content://gallery/1")
      awaitNotBusy(screen)
      screen.selectPicture("content://gallery/2")
      awaitNotBusy(screen)

      assertFalse(first.exists())
      assertTrue(second.exists())
      assertEquals(second.path, screen.uiState.value.photoPreviewPath)
    } finally {
      first.delete()
      second.delete()
    }
  }

  @Test
  fun aSecondPickWhileASaveIsInProgressIsDropped() = runTest {
    val gate = CompletableDeferred<Unit>()
    val first = tempPhoto("first-busy")
    val second = tempPhoto("second-busy")
    try {
      val photos = FakePersonPhotoRepository().apply { beforeSave = { gate.await() } }
      val queued = ArrayDeque(listOf(first, second))
      val screen =
          photoScreen(
              photos,
              SelectedPictureReader {
                PickedImage(queued.removeFirst(), GALLERY_WIDTH, GALLERY_HEIGHT)
              },
          )
      screen.selectPicture("content://gallery/1")
      runCurrent()
      screen.selectPicture("content://gallery/2")
      gate.complete(Unit)
      awaitNotBusy(screen)

      assertEquals(listOf("savePendingPhoto"), photos.calls)
      assertEquals(first.path, screen.uiState.value.photoPreviewPath)
      assertTrue(second.exists())
    } finally {
      first.delete()
      second.delete()
    }
  }

  @Test
  fun aCancelledCaptureClearsTheBusyFlagAndDiscardsTheFile() = runTest {
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()
    assertTrue(screen.uiState.value.isPhotoBusy)

    screen.onCaptureCancelled(camera.uri)
    advanceUntilIdle()

    assertFalse(screen.uiState.value.isPhotoBusy)
    assertEquals(listOf(camera.uri), discarded)
    assertNull(screen.uiState.value.photoPreviewPath)
  }

  @Test
  fun aCameraThatCannotOpenSetsTheCameraMessageAndClearsTheBusyFlag() = runTest {
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()

    screen.onCameraUnavailable(camera.uri)
    advanceUntilIdle()

    assertEquals(R.string.createProfileErrorCamera, screen.uiState.value.photoErrorRes)
    assertFalse(screen.uiState.value.isPhotoBusy)
    assertEquals(listOf(camera.uri), discarded)
  }

  @Test
  fun aCameraResultWithNoUriClearsAWaitingCaptureAndNotASave() = runTest {
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()

    screen.onCameraResultLost()
    advanceUntilIdle()

    assertFalse(screen.uiState.value.isPhotoBusy)
    assertEquals(listOf(camera.uri), discarded)

    val gate = CompletableDeferred<Unit>()
    val file = tempPhoto("lost-during-save")
    val photos = FakePersonPhotoRepository().apply { beforeSave = { gate.await() } }
    val saving = photoScreen(photos, galleryFile(file))
    saving.selectPicture("content://gallery/lost")
    runCurrent()
    saving.onCameraResultLost()
    assertTrue(saving.uiState.value.isPhotoBusy)
    gate.complete(Unit)
    awaitNotBusy(saving)
    assertEquals(file.path, saving.uiState.value.photoPreviewPath)
    file.delete()
  }

  @Test
  fun aSecondTakeWhileBusyIsIgnored() = runTest {
    var created = 0
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?): String {
            created++
            return "content://capture/$created"
          }

          override suspend fun read(uri: String) = error("not saved")

          override suspend fun discard(uri: String) = Unit
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    screen.onTakePicture()
    advanceUntilIdle()

    assertEquals(1, created)
    assertTrue(screen.uiState.value.isPhotoBusy)
  }

  @Test
  fun aCaptureWhileTheProfileIsSavingIsDiscarded() = runTest {
    val gate = CompletableDeferred<Unit>()
    coEvery { profileRepository.createProfile(any(), any()) } coAnswers
        {
          gate.await()
          Result.success(Unit)
        }
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val photos = FakePersonPhotoRepository()
    val screen = photoScreen(photos, camera = camera)
    screen.onNameChange(NAME)
    screen.onSurnameChange(SURNAME)
    screen.onTakePicture()
    advanceUntilIdle()
    screen.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()
    assertTrue(screen.uiState.value.isSaving)

    screen.onPictureCaptured(camera.uri)
    advanceUntilIdle()

    assertEquals(listOf(camera.uri), discarded)
    assertTrue(photos.calls.isEmpty())
    assertNull(screen.uiState.value.photoPreviewPath)
    assertFalse(screen.uiState.value.isPhotoBusy)
    gate.cancel()
  }

  @Test
  fun takingAPhotoWhileTheProfileIsSavingDoesNothing() = runTest {
    val gate = CompletableDeferred<Unit>()
    coEvery { profileRepository.createProfile(any(), any()) } coAnswers
        {
          gate.await()
          Result.success(Unit)
        }
    var created = 0
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?): String {
            created++
            return "content://capture/$created"
          }

          override suspend fun read(uri: String) = error("not saved")

          override suspend fun discard(uri: String) = Unit
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onNameChange(NAME)
    screen.onSurnameChange(SURNAME)
    screen.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()

    screen.onTakePicture()
    advanceUntilIdle()

    assertEquals(0, created)
    assertFalse(screen.uiState.value.isPhotoBusy)
    gate.cancel()
  }

  @Test
  fun aCaptureFileThatCannotBeCreatedSetsAnErrorAndEmitsNothing() = runTest {
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?) = throw IOException("full")

          override suspend fun read(uri: String) = error("unused")

          override suspend fun discard(uri: String) = Unit
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    val requests = mutableListOf<String>()
    val collecting = launch { screen.cameraRequests.collect { requests += it } }
    screen.onTakePicture()
    advanceUntilIdle()

    assertEquals(R.string.createProfileErrorPhoto, screen.uiState.value.photoErrorRes)
    assertFalse(screen.uiState.value.isPhotoBusy)
    assertTrue(requests.isEmpty())
    collecting.cancel()
  }

  @Test
  fun aCancelledCapturePreparationClearsTheBusyFlag() = runTest {
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?) =
              throw CancellationException("stopped")

          override suspend fun read(uri: String) = error("unused")

          override suspend fun discard(uri: String) = Unit
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()

    assertNull(screen.uiState.value.photoErrorRes)
    assertFalse(screen.uiState.value.isPhotoBusy)
  }

  @Test
  fun aCapturedPhotoThatCannotBeReadIsDiscarded() = runTest {
    val discarded = mutableListOf<String>()
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/unreadable"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String): PickedImage = throw IOException("unreadable")

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()
    screen.onPictureCaptured(camera.uri)
    awaitNotBusy(screen)

    assertEquals(listOf(camera.uri), discarded)
    assertEquals(R.string.createProfileErrorPhoto, screen.uiState.value.photoErrorRes)
    assertNull(screen.uiState.value.photoPreviewPath)
  }

  @Test
  fun aSecondCaptureDiscardsTheFirst() = runTest {
    val discarded = mutableListOf<String>()
    val files = listOf(tempPhoto("first-capture"), tempPhoto("second-capture"))
    var created = 0
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?) = "content://capture/${created++}"

          override suspend fun read(uri: String): PickedImage {
            val index = uri.substringAfterLast('/').toInt()
            return PickedImage(files[index], CAMERA_WIDTH, CAMERA_HEIGHT)
          }

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    try {
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured("content://capture/0")
      awaitNotBusy(screen)
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured("content://capture/1")
      awaitNotBusy(screen)

      assertEquals(listOf("content://capture/0"), discarded)
      assertEquals(files[1].path, screen.uiState.value.photoPreviewPath)
    } finally {
      files.forEach { it.delete() }
    }
  }

  @Test
  fun clearingTheScreenDiscardsAPendingCapture() = runTest {
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()
    assertTrue(screen.uiState.value.isPhotoBusy)

    clear(screen)
    testDispatcher.scheduler.advanceUntilIdle()

    assertEquals(listOf(camera.uri), discarded)
  }

  @Test
  fun aTakePictureWhoseRequestCannotBeSentDiscardsThePreparedFile() = runTest {
    val discarded = mutableListOf<String>()
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/closed"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String) = error("not saved")

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.closeCameraRequests()

    screen.onTakePicture()
    advanceUntilIdle()

    assertEquals(listOf(camera.uri), discarded)
    assertEquals(R.string.createProfileErrorPhoto, screen.uiState.value.photoErrorRes)
    assertFalse(screen.uiState.value.isPhotoBusy)
    assertNull(screen.uiState.value.photoPreviewPath)
  }

  @Test
  fun aGalleryPickWhileTheProfileIsSavingIsDropped() = runTest {
    val gate = CompletableDeferred<Unit>()
    coEvery { profileRepository.createProfile(any(), any()) } coAnswers
        {
          gate.await()
          Result.success(Unit)
        }
    val file = tempPhoto("during-role")
    val photos = FakePersonPhotoRepository()
    try {
      val screen = photoScreen(photos, galleryFile(file))
      screen.onNameChange(NAME)
      screen.onSurnameChange(SURNAME)
      screen.onRoleSelected(Role.PATIENT, onSuccess)
      advanceUntilIdle()
      assertTrue(screen.uiState.value.isSaving)

      screen.selectPicture("content://gallery/during-role")
      advanceUntilIdle()

      assertTrue(photos.calls.isEmpty())
      assertNull(screen.uiState.value.photoPreviewPath)
    } finally {
      gate.cancel()
      file.delete()
    }
  }

  @Test
  fun aCaptureResultForAnotherFileWhileBusyIsDiscarded() = runTest {
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()

    screen.onPictureCaptured("content://capture/other")
    advanceUntilIdle()

    assertEquals(listOf("content://capture/other"), discarded)
    assertTrue(screen.uiState.value.isPhotoBusy)
    assertNull(screen.uiState.value.photoPreviewPath)
  }

  @Test
  fun aCaptureResultWhenNothingIsWaitingIsSaved() = runTest {
    val file = tempPhoto("late-capture")
    val photos = FakePersonPhotoRepository()
    val camera = CameraFiles(file)
    try {
      val screen = photoScreen(photos, camera = camera)
      screen.onPictureCaptured(camera.uri)
      awaitNotBusy(screen)

      assertEquals(file.path, screen.uiState.value.photoPreviewPath)
      assertEquals(listOf("savePendingPhoto"), photos.calls)
    } finally {
      file.delete()
    }
  }

  @Test
  fun cancellingADifferentCaptureStillReleasesTheBusyFlag() = runTest {
    val discarded = mutableListOf<String>()
    val camera = recordingCamera(discarded)
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    screen.onTakePicture()
    advanceUntilIdle()

    screen.onCaptureCancelled("content://capture/other")
    advanceUntilIdle()

    assertEquals(listOf("content://capture/other"), discarded)
    assertFalse(screen.uiState.value.isPhotoBusy)
    assertNull(screen.uiState.value.photoPreviewPath)
  }

  @Test
  fun clearingTheScreenDiscardsAPendingCaptureThatMatchesTheSavedOneOnce() = runTest {
    val discarded = mutableListOf<String>()
    val file = tempPhoto("same-pending")
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/same"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String) = PickedImage(file, CAMERA_WIDTH, CAMERA_HEIGHT)

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    try {
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured(camera.uri)
      awaitNotBusy(screen)
      screen.onTakePicture()
      advanceUntilIdle()

      clear(screen)
      testDispatcher.scheduler.advanceUntilIdle()

      assertEquals(listOf(camera.uri), discarded)
      assertTrue(file.exists())
    } finally {
      file.delete()
    }
  }

  @Test
  fun clearingAScreenWithNoPhotoHasNothingToDelete() = runTest {
    val screen = photoScreen(FakePersonPhotoRepository())

    clear(screen)
    testDispatcher.scheduler.advanceUntilIdle()

    assertNull(screen.uiState.value.photoPreviewPath)
    assertFalse(screen.uiState.value.isPhotoBusy)
  }

  @Test
  fun aFailedCameraSaveDiscardsTheCapture() = runTest {
    val discarded = mutableListOf<String>()
    val file = tempPhoto("failed-capture")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/failed"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String) = PickedImage(file, CAMERA_WIDTH, CAMERA_HEIGHT)

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val screen = photoScreen(photos, camera = camera)
    try {
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured(camera.uri)
      awaitNotBusy(screen)

      assertEquals(listOf(camera.uri), discarded)
      assertEquals(R.string.createProfileErrorPhoto, screen.uiState.value.photoErrorRes)
      assertNull(screen.uiState.value.photoPreviewPath)
      assertNull(photos.pendingPhoto)
    } finally {
      file.delete()
    }
  }

  @Test
  fun aFailedSaveOfTheCurrentPreviewKeepsThatFile() = runTest {
    val file = tempPhoto("same-preview")
    val photos = FakePersonPhotoRepository()
    try {
      val screen = photoScreen(photos, galleryFile(file))
      screen.selectPicture("content://gallery/1")
      awaitNotBusy(screen)
      photos.error = PersonPhotoError.Network
      screen.selectPicture("content://gallery/2")
      awaitNotBusy(screen)

      assertTrue(file.exists())
      assertEquals(file.path, screen.uiState.value.photoPreviewPath)
      assertEquals(R.string.createProfileErrorPhoto, screen.uiState.value.photoErrorRes)
    } finally {
      file.delete()
    }
  }

  @Test
  fun aGalleryFileThatCannotBeReadSetsThePhotoError() = runTest {
    val photos = FakePersonPhotoRepository()
    val screen = photoScreen(photos, SelectedPictureReader { throw IOException("unreadable") })
    screen.selectPicture("content://gallery/unreadable")
    awaitNotBusy(screen)

    assertEquals(R.string.createProfileErrorPhoto, screen.uiState.value.photoErrorRes)
    assertNull(screen.uiState.value.photoPreviewPath)
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun aSecondCaptureOfTheSameFileDoesNotDiscardIt() = runTest {
    val discarded = mutableListOf<String>()
    val file = tempPhoto("repeat-capture")
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/repeat"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String) = PickedImage(file, CAMERA_WIDTH, CAMERA_HEIGHT)

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val screen = photoScreen(FakePersonPhotoRepository(), camera = camera)
    try {
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured(camera.uri)
      awaitNotBusy(screen)
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured(camera.uri)
      awaitNotBusy(screen)

      assertTrue(discarded.isEmpty())
      assertEquals(file.path, screen.uiState.value.photoPreviewPath)
    } finally {
      file.delete()
    }
  }

  @Test
  fun aSecondPickOfTheSameFileKeepsIt() = runTest {
    val file = tempPhoto("repeat-gallery")
    try {
      val screen = photoScreen(FakePersonPhotoRepository(), galleryFile(file))
      screen.selectPicture("content://gallery/1")
      awaitNotBusy(screen)
      screen.selectPicture("content://gallery/2")
      awaitNotBusy(screen)

      assertTrue(file.exists())
      assertEquals(file.path, screen.uiState.value.photoPreviewPath)
    } finally {
      file.delete()
    }
  }

  @Test
  fun aScreenWithNoPhotoDependenciesUsesTheAppOnes() = runTest {
    val file = tempPhoto("defaults")
    val photos = FakePersonPhotoRepository()
    val camera = CameraFiles(file)
    mockkObject(PersonPhotoRepositoryProvider.default)
    every { PersonPhotoRepositoryProvider.default.repository } returns photos
    mockkStatic(
        "com.github.se.amber.data.media.picture.SelectedPictureReaderKt",
        "com.github.se.amber.data.media.picture.CapturedPictureSourceKt",
    )
    every { reader } returns galleryFile(file)
    every { capturedPictures } returns camera
    try {
      val screen =
          CreateProfileViewModel(
              profileRepository = profileRepository,
              ioDispatcher = testDispatcher,
          )
      advanceUntilIdle()
      screen.selectPicture("content://gallery/default")
      awaitNotBusy(screen)
      screen.onTakePicture()
      advanceUntilIdle()
      screen.onPictureCaptured(camera.uri)
      awaitNotBusy(screen)

      assertEquals(file.path, screen.uiState.value.photoPreviewPath)
      assertEquals(listOf("savePendingPhoto", "savePendingPhoto"), photos.calls)
    } finally {
      file.delete()
    }
  }

  /** Picks Patient on a new screen with a valid name and returns the message it shows. */
  private fun TestScope.failedMessageOfAFreshScreen(): Int? {
    viewModel = CreateProfileViewModel(profileRepository = profileRepository)
    // the role buttons wait for the start-up read of the saved profile
    advanceUntilIdle()
    fillValidNameAndSurname()
    viewModel.onRoleSelected(Role.PATIENT, onSuccess)
    advanceUntilIdle()
    return viewModel.uiState.value.errorMsgRes
  }

  /**
   * A screen whose photo reads and saves stay in memory. The start-up profile read is already idle.
   */
  private fun TestScope.photoScreen(
      photos: FakePersonPhotoRepository,
      reader: SelectedPictureReader = SelectedPictureReader { error("no gallery file") },
      camera: CapturedPictureSource = UnusedCamera,
  ): CreateProfileViewModel {
    val screen =
        CreateProfileViewModel(
            profileRepository = profileRepository,
            photoRepository = photos,
            pictureReader = reader,
            capturedPictureSource = camera,
            ioDispatcher = testDispatcher,
        )
    advanceUntilIdle()
    return screen
  }

  /** Waits until a photo attempt has finished, including a delete on [testDispatcher]. */
  private fun TestScope.awaitNotBusy(screen: CreateProfileViewModel) {
    advanceUntilIdle()
    testDispatcher.scheduler.advanceUntilIdle()
    assertFalse(screen.uiState.value.isPhotoBusy)
  }

  private fun galleryFile(file: File) = SelectedPictureReader {
    PickedImage(file, GALLERY_WIDTH, GALLERY_HEIGHT)
  }

  @Suppress("UNCHECKED_CAST")
  private fun CreateProfileViewModel.closeCameraRequests() {
    val field = CreateProfileViewModel::class.java.getDeclaredField("_cameraRequests")
    field.isAccessible = true
    (field.get(this) as Channel<String>).close()
  }

  private fun recordingCamera(discarded: MutableList<String>) =
      object : CapturedPictureSource {
        val uri = "content://capture/recorded"

        override suspend fun newCaptureUri(keeping: String?) = uri

        override suspend fun read(uri: String) = error("not saved")

        override suspend fun discard(uri: String) {
          discarded += uri
        }
      }

  private fun tempPhoto(name: String) = File.createTempFile("profile-$name-", ".jpg")

  /** A new ViewModel whose start-up read of the saved profile answers with [load]. */
  private fun viewModelLoading(load: suspend () -> Result<UserProfile?>): CreateProfileViewModel {
    coEvery { profileRepository.getCurrentProfile() } coAnswers { load() }
    return CreateProfileViewModel(profileRepository = profileRepository)
  }

  /** Clears [vm] the way Android does when its screen is gone: its store is cleared. */
  private fun clear(vm: CreateProfileViewModel) {
    val store = ViewModelStore()
    ViewModelProvider(
        store,
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
        },
    )[CreateProfileViewModel::class.java]
    store.clear()
  }

  private fun fillValidNameAndSurname() = viewModel.fillValidNameAndSurname()

  private fun CreateProfileViewModel.fillValidNameAndSurname() {
    onNameChange(NAME)
    onSurnameChange(SURNAME)
  }

  private fun savedProfile(
      role: Role,
      circleIds: List<String> = emptyList(),
      nickname: String? = null,
  ) =
      UserProfile(
          uid = "uid",
          role = role,
          person = Person(id = "uid", firstName = NAME, lastName = SURNAME, nickname = nickname),
          circleIds = circleIds,
      )

  private companion object {
    /** The valid name [fillValidNameAndSurname] types, which [savedProfile] also holds. */
    const val NAME = "Ada"
    const val SURNAME = "Lovelace"
    const val NICKNAME = "Nana"
    const val GALLERY_WIDTH = 2
    const val GALLERY_HEIGHT = 2
    const val REJECTED_EDGE = 1
  }
}

/** Camera files for one capture. [read] returns [file]. */
private class CameraFiles(private val file: File) : CapturedPictureSource {
  val uri = "content://capture/${file.name}"

  override suspend fun newCaptureUri(keeping: String?) = uri

  override suspend fun read(uri: String) = PickedImage(file, CAMERA_WIDTH, CAMERA_HEIGHT)

  override suspend fun discard(uri: String) = Unit
}

private const val CAMERA_WIDTH = 4
private const val CAMERA_HEIGHT = 6

private object UnusedCamera : CapturedPictureSource {
  override suspend fun newCaptureUri(keeping: String?) = error("no camera")

  override suspend fun read(uri: String) = error("no camera")

  override suspend fun discard(uri: String) = Unit
}
