// Written by Lou-Anne Maier and +, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver

import android.util.Log
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(private val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) :
    TestWatcher() {
  override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

  override fun finished(description: Description) = Dispatchers.resetMain()
}

class CaregiverHomeViewModelTest {
  @get:Rule val mainRule = MainDispatcherRule()

  private lateinit var profileRepo: ProfileRepository
  private lateinit var circleRepo: CareCircleRepository
  private val activeCircleRepository = mockk<ActiveCircleRepository>()

  private val caregiver =
      UserProfile(uid = "cg1", role = Role.CAREGIVER, circleIds = listOf("circle1"))
  private val patient = UserProfile(uid = "p1", role = Role.PATIENT)
  private val circle = CareCircle(id = "circle1", patientId = "p1")

  @Before
  fun setup() {
    profileRepo = mockk()
    circleRepo = mockk()
    every { activeCircleRepository.activeCircleId(any(), any()) } answers
        {
          flowOf(secondArg<List<String>>().firstOrNull { it.isNotBlank() })
        }
    mockkStatic(Log::class)
    every { Log.e(any(), any(), any()) } returns 0
  }

  @After fun tearDown() = unmockkAll()

  // The ViewModel loads in init, so stubs must be set before creating it.
  private fun createVm(photoRepository: PersonPhotoRepository = FakePersonPhotoRepository()) =
      CaregiverHomeViewModel(
          profileRepo,
          circleRepo,
          activeCircleRepository,
          photoRepository,
      )

  @Test
  fun load_success_fillsCaregiverCircleAndPatient() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { profileRepo.getProfile("p1") } returns Result.success(patient)

    val state = createVm().uiState.value

    assertEquals(caregiver, state.caregiver)
    assertEquals(circle, state.careCircle)
    assertEquals(patient, state.patient)
    assertEquals(Role.PATIENT, state.patient.role)
    assertNull(state.errorMsgRes)
  }

  @Test
  fun load_usesActiveCircleWhenItIsNotFirst() {
    val activeCircle = CareCircle(id = "circle2", patientId = "p2")
    val activePatient = UserProfile(uid = "p2", role = Role.PATIENT)
    coEvery { profileRepo.getCurrentProfile() } returns
        Result.success(caregiver.copy(circleIds = listOf("circle1", "circle2")))
    every { activeCircleRepository.activeCircleId("cg1", listOf("circle1", "circle2")) } returns
        flowOf("circle2")
    coEvery { circleRepo.getCircle("circle2") } returns Result.success(activeCircle)
    coEvery { profileRepo.getProfile("p2") } returns Result.success(activePatient)

    val state = createVm().uiState.value

    assertEquals(activeCircle, state.careCircle)
    assertEquals(activePatient, state.patient)
  }

  @Test
  fun activeCircleChange_replacesTheDisplayedPatient() {
    val caregiverWithTwoCircles = caregiver.copy(circleIds = listOf("circle1", "circle2"))
    val activeCircleId = MutableStateFlow<String?>("circle1")
    val secondCircle = CareCircle(id = "circle2", patientId = "p2")
    val secondPatient = UserProfile(uid = "p2", role = Role.PATIENT)
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiverWithTwoCircles)
    every {
      activeCircleRepository.activeCircleId("cg1", caregiverWithTwoCircles.circleIds)
    } returns activeCircleId
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { circleRepo.getCircle("circle2") } returns Result.success(secondCircle)
    coEvery { profileRepo.getProfile("p1") } returns Result.success(patient)
    coEvery { profileRepo.getProfile("p2") } returns Result.success(secondPatient)

    val viewModel = createVm()
    assertEquals(patient, viewModel.uiState.value.patient)

    activeCircleId.value = "circle2"

    assertEquals(secondCircle, viewModel.uiState.value.careCircle)
    assertEquals(secondPatient, viewModel.uiState.value.patient)
  }

  @Test
  fun load_profileNull_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(null)

    assertEquals(R.string.caregiverHomeErrorNoProfile, createVm().uiState.value.errorMsgRes)
  }

  @Test
  fun load_profileFailure_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.failure(Exception("boom"))

    assertEquals(R.string.caregiverHomeErrorLoadProfile, createVm().uiState.value.errorMsgRes)
  }

  @Test
  fun load_noCircleId_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns
        Result.success(caregiver.copy(circleIds = listOf("", " ")))

    val state = createVm().uiState.value

    assertEquals(R.string.caregiverHomeErrorNoCircle, state.errorMsgRes)
    assertEquals(caregiver.uid, "cg1") // sanity check on fixture
  }

  @Test
  fun load_circleFailure_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.failure(Exception("nope"))

    assertEquals(R.string.caregiverHomeErrorLoadCircle, createVm().uiState.value.errorMsgRes)
  }

  @Test
  fun load_blankPatientId_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle.copy(patientId = ""))

    assertEquals(
        R.string.caregiverHomeErrorNoPatient,
        createVm().uiState.value.errorMsgRes,
    )
  }

  @Test
  fun load_patientProfileNull_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { profileRepo.getProfile("p1") } returns Result.success(null)

    assertEquals(R.string.caregiverHomeErrorNoPatientProfile, createVm().uiState.value.errorMsgRes)
  }

  @Test
  fun load_patientProfileFailure_setsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { profileRepo.getProfile("p1") } returns Result.failure(Exception("down"))

    assertEquals(
        R.string.caregiverHomeErrorLoadPatientProfile,
        createVm().uiState.value.errorMsgRes,
    )
  }

  @Test
  fun clearErrorMsg_resetsError() {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(null)
    val vm = createVm()

    vm.clearErrorMsg()

    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun load_uploadsThePendingPhotoAfterGetCircleAndAFailedUploadDoesNotBlockHome() {
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } answers
        {
          assertTrue(photos.calls.isEmpty())
          Result.success(circle)
        }
    coEvery { profileRepo.getProfile("p1") } returns Result.success(patient)

    val state = createVm(photos).uiState.value

    assertEquals(listOf("uploadPendingPhoto circle1"), photos.calls)
    assertNull(state.errorMsgRes)
    assertEquals(patient, state.patient)
  }

  @Test
  fun load_aSuccessfulUploadClearsThePendingPhoto() {
    val photos = FakePersonPhotoRepository().apply { pendingPhoto = File("pending.jpg") }
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { profileRepo.getProfile("p1") } returns Result.success(patient)

    val state = createVm(photos).uiState.value

    assertEquals(listOf("uploadPendingPhoto circle1"), photos.calls)
    assertNull(photos.pendingPhoto)
    assertNull(state.errorMsgRes)
    assertEquals(patient, state.patient)
  }

  @Test
  fun load_anUploadThatThrowsDoesNotBlockHome() {
    val failure = IllegalStateException("down")
    val photos = FakePersonPhotoRepository().apply { uploadFailure = failure }
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { profileRepo.getProfile("p1") } returns Result.success(patient)

    val state = createVm(photos).uiState.value

    assertEquals(patient, state.patient)
    assertNull(state.errorMsgRes)
    verify { Log.e("CaregiverHomeViewModel", "Couldn't upload the pending photo", failure) }
  }

  @Test
  fun load_withNoPhotoRepository_aCancelledUploadIsNotLoggedAndHomeStillOpens() {
    val failure = CancellationException("stopped")
    var uploaded = false
    val photos =
        object : PersonPhotoRepository by FakePersonPhotoRepository() {
          override suspend fun uploadPendingPhoto(circle: CareCircle): Result<Unit> {
            uploaded = true
            throw failure
          }
        }
    mockkObject(PersonPhotoRepositoryProvider.default)
    every { PersonPhotoRepositoryProvider.default.repository } returns photos
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(caregiver)
    coEvery { circleRepo.getCircle("circle1") } returns Result.success(circle)
    coEvery { profileRepo.getProfile("p1") } returns Result.success(patient)

    val state =
        CaregiverHomeViewModel(profileRepo, circleRepo, activeCircleRepository).uiState.value

    assertTrue(uploaded)
    assertEquals(patient, state.patient)
    assertNull(state.errorMsgRes)
    verify(exactly = 0) {
      Log.e("CaregiverHomeViewModel", "Couldn't upload the pending photo", failure)
    }
  }
}
