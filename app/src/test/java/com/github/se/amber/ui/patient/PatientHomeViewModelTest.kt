// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.patient

import android.util.Log
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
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

class PatientHomeViewModelTest {

  @get:Rule val mainRule = MainDispatcherRule()

  private lateinit var profileRepo: ProfileRepository

  @Before
  fun setup() {
    profileRepo = mockk()
    mockkStatic(Log::class)
    every { Log.e(any(), any(), any()) } returns 0
  }

  @After fun tearDown() = unmockkAll()

  private val profile =
      UserProfile(
          uid = "123",
          role = Role.PATIENT,
          person = Person(firstName = "Alice"),
          circleIds = emptyList(),
      )

  @Test
  fun `success updates the profile`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(profile)

    val vm = PatientHomeViewModel(profileRepo) // init lance getProfile()

    assertEquals(profile, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun `null profile sets error`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(null)

    val vm = PatientHomeViewModel(profileRepo)

    assertEquals(R.string.patientHomeErrorNoProfile, vm.uiState.value.errorMsgRes)
  }

  @Test
  fun `failure sets the load profile error`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.failure(Exception("boom"))

    val vm = PatientHomeViewModel(profileRepo)

    assertEquals(R.string.patientHomeErrorLoadProfile, vm.uiState.value.errorMsgRes)
  }

  @Test
  fun `clearErrorMsg resets the error`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.failure(Exception("boom"))

    val vm = PatientHomeViewModel(profileRepo)
    assertEquals(R.string.patientHomeErrorLoadProfile, vm.uiState.value.errorMsgRes)

    vm.clearErrorMsg()

    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun `initial state is the default state while the profile is loading`() = runTest {
    val deferred = CompletableDeferred<Result<UserProfile?>>()
    coEvery { profileRepo.getCurrentProfile() } coAnswers { deferred.await() }

    val vm = PatientHomeViewModel(profileRepo)

    assertEquals(PatientHomeUIState(), vm.uiState.value)

    deferred.complete(Result.success(profile))

    assertEquals(profile, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun `init fetches the profile exactly once`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(profile)

    PatientHomeViewModel(profileRepo)

    coVerify(exactly = 1) { profileRepo.getCurrentProfile() }
  }

  @Test
  fun `null profile keeps the default profile`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(null)

    val vm = PatientHomeViewModel(profileRepo)

    assertEquals(PatientHomeUIState().patientProfile, vm.uiState.value.patientProfile)
  }

  @Test
  fun `failure keeps the default profile`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.failure(Exception("boom"))

    val vm = PatientHomeViewModel(profileRepo)

    assertEquals(PatientHomeUIState().patientProfile, vm.uiState.value.patientProfile)
  }

  @Test
  fun `failure logs the error`() = runTest {
    val error = Exception("boom")
    coEvery { profileRepo.getCurrentProfile() } returns Result.failure(error)

    PatientHomeViewModel(profileRepo)

    verify { Log.e("PatientHomeViewModel", "Error fetching profile", error) }
  }

  @Test
  fun `success does not log an error`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(profile)

    PatientHomeViewModel(profileRepo)

    verify(exactly = 0) { Log.e(any(), any(), any()) }
  }

  @Test
  fun `clearErrorMsg without error does nothing`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(profile)
    val vm = PatientHomeViewModel(profileRepo)

    vm.clearErrorMsg()

    assertNull(vm.uiState.value.errorMsgRes)
    assertEquals(profile, vm.uiState.value.patientProfile)
  }

  @Test
  fun `clearErrorMsg keeps the profile`() = runTest {
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(null)
    val vm = PatientHomeViewModel(profileRepo)
    assertEquals(R.string.patientHomeErrorNoProfile, vm.uiState.value.errorMsgRes)

    vm.clearErrorMsg()

    assertNull(vm.uiState.value.errorMsgRes)
    assertEquals(PatientHomeUIState().patientProfile, vm.uiState.value.patientProfile)
  }

  @Test
  fun `one circle uploads the pending photo`() = runTest {
    val photos = FakePersonPhotoRepository()
    val circles = mockk<CareCircleRepository>()
    val signedIn = profile.copy(circleIds = listOf("circle1"))
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(signedIn)
    coEvery { circles.getCircle("circle1") } returns Result.success(CareCircle(id = "circle1"))

    val vm = PatientHomeViewModel(profileRepo, circles, photos)

    assertEquals(listOf("uploadPendingPhoto circle1"), photos.calls)
    assertEquals(signedIn, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
  }

  @Test
  fun `no circle uploads nothing`() = runTest {
    val photos = FakePersonPhotoRepository()
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(profile)

    PatientHomeViewModel(profileRepo, mockk(), photos)

    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun `two circles upload nothing`() = runTest {
    val photos = FakePersonPhotoRepository()
    val circles = mockk<CareCircleRepository>()
    coEvery { profileRepo.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = listOf("circle1", "circle2")))

    val vm = PatientHomeViewModel(profileRepo, circles, photos)

    assertTrue(photos.calls.isEmpty())
    assertNull(vm.uiState.value.errorMsgRes)
    coVerify(exactly = 0) { circles.getCircle(any()) }
  }

  @Test
  fun `a circle that cannot be loaded is logged and home still opens`() = runTest {
    val error = IllegalStateException("down")
    val photos = FakePersonPhotoRepository()
    val circles = mockk<CareCircleRepository>()
    val signedIn = profile.copy(circleIds = listOf("circle1"))
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(signedIn)
    coEvery { circles.getCircle("circle1") } returns Result.failure(error)

    val vm = PatientHomeViewModel(profileRepo, circles, photos)

    assertEquals(signedIn, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
    verify { Log.e("PatientHomeViewModel", "Couldn't upload the pending photo", error) }
  }

  @Test
  fun `a failed upload is logged and home still opens`() = runTest {
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val circles = mockk<CareCircleRepository>()
    val signedIn = profile.copy(circleIds = listOf("circle1"))
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(signedIn)
    coEvery { circles.getCircle("circle1") } returns Result.success(CareCircle(id = "circle1"))

    val vm = PatientHomeViewModel(profileRepo, circles, photos)

    assertEquals(listOf("uploadPendingPhoto circle1"), photos.calls)
    assertEquals(signedIn, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
    verify {
      Log.e("PatientHomeViewModel", "Couldn't upload the pending photo", PersonPhotoError.Network)
    }
  }

  @Test
  fun `an upload that throws is logged and home still opens`() = runTest {
    val failure = IllegalStateException("down")
    val photos = FakePersonPhotoRepository().apply { uploadFailure = failure }
    val circles = mockk<CareCircleRepository>()
    val signedIn = profile.copy(circleIds = listOf("circle1"))
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(signedIn)
    coEvery { circles.getCircle("circle1") } returns Result.success(CareCircle(id = "circle1"))

    val vm = PatientHomeViewModel(profileRepo, circles, photos)

    assertEquals(signedIn, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
    verify { Log.e("PatientHomeViewModel", "Couldn't upload the pending photo", failure) }
  }

  @Test
  fun `a cancelled upload uses the app repositories and is not shown`() = runTest {
    val failure = CancellationException("stopped")
    var uploaded = false
    val photos =
        object : PersonPhotoRepository by FakePersonPhotoRepository() {
          override suspend fun uploadPendingPhoto(circle: CareCircle): Result<Unit> {
            uploaded = true
            throw failure
          }
        }
    val circles = mockk<CareCircleRepository>()
    mockkObject(PersonPhotoRepositoryProvider.default, CareCircleRepositoryProvider.default)
    every { PersonPhotoRepositoryProvider.default.repository } returns photos
    every { CareCircleRepositoryProvider.default.repository } returns circles
    val signedIn = profile.copy(circleIds = listOf("circle1"))
    coEvery { profileRepo.getCurrentProfile() } returns Result.success(signedIn)
    coEvery { circles.getCircle("circle1") } returns Result.success(CareCircle(id = "circle1"))

    val vm = PatientHomeViewModel(profileRepo)

    assertTrue(uploaded)
    assertEquals(signedIn, vm.uiState.value.patientProfile)
    assertNull(vm.uiState.value.errorMsgRes)
    verify(exactly = 0) {
      Log.e("PatientHomeViewModel", "Couldn't upload the pending photo", failure)
    }
  }
}
