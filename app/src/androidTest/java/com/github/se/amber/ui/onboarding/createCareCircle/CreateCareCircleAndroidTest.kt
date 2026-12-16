// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.credentials.Credential
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.onboarding.OnboardingError
import com.github.se.amber.data.onboarding.OnboardingRepository
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.caregiver.DisplayCaregiverButtonTestTags
import com.github.se.amber.ui.onboarding.createCareCircle.CreateCareCircleScreen
import com.github.se.amber.ui.onboarding.createCareCircle.CreateCareCircleTestTags
import com.github.se.amber.ui.onboarding.createCareCircle.CreateCareCircleViewModel
import com.github.se.amber.ui.theme.AmberAppTheme
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real Compose screen and ViewModel with a local repository on Android. */
@RunWith(AndroidJUnit4::class)
class CreateCareCircleInstrumentedTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  private lateinit var repository: FakeOnboardingRepository
  private lateinit var viewModel: CreateCareCircleViewModel
  private val createdCount = AtomicInteger(0)

  @Before
  fun setUp() {
    repository = FakeOnboardingRepository()
    viewModel =
        CreateCareCircleViewModel(
            repository,
            UnusedPhotos,
            ReadyCircles,
            // Nobody signed in: the new circle is not stored as active, and Firebase is not used
            activeCircleRepository = NoActiveCircle,
            authRepository = SignedOutAuth,
        )
    createdCount.set(0)
    composeTestRule.setContent {
      AmberAppTheme(darkTheme = false, dynamicColor = false) {
        CreateCareCircleScreen(
            onCreated = { createdCount.incrementAndGet() },
            viewModel = viewModel,
        )
      }
    }
  }

  @Test
  fun blankSubmissionShowsSupportingError() {
    submitBlankName()
    composeTestRule
        .onNodeWithTag(CreateCareCircleTestTags.NAME_ERROR, useUnmergedTree = true)
        .assertIsDisplayed()
  }

  @Test
  fun loadingDisablesCreateButton() {
    submitPendingName()
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).assertIsNotEnabled()
  }

  @Test
  fun successEmitsOneCallback() {
    val gate = submitPendingName()
    gate.complete(Unit)
    composeTestRule.waitUntil { viewModel.uiState.value.isCreated }
    composeTestRule.waitForIdle()
    assertEquals(1, createdCount.get())
  }

  @Test
  fun failureAllowsRetryAndThenEmitsSuccess() {
    submitWithNetworkFailure()
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
    composeTestRule.waitUntil { viewModel.uiState.value.isCreated }
    composeTestRule.waitForIdle()
    assertEquals(1, createdCount.get())
  }

  private fun submitBlankName() {
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
  }

  private fun submitName(name: String = "Family") {
    composeTestRule.onNodeWithTag(CreateCareCircleTestTags.NAME_FIELD).performTextInput(name)
    composeTestRule.onNodeWithTag(DisplayCaregiverButtonTestTags.BUTTON).performClick()
  }

  private fun submitPendingName(): CompletableDeferred<Unit> {
    val gate = CompletableDeferred<Unit>()
    repository.gate = gate
    submitName()
    composeTestRule.waitUntil { repository.submittedNames.size == 1 }
    return gate
  }

  private fun submitWithNetworkFailure() {
    repository.results.add(Result.failure(OnboardingError.Network))
    submitName()
    composeTestRule.waitUntil {

      /*
        Checks that the first request completed
        Relying only on repository.submittedNames.size == 1 would check that the request is being
        sent, not that it indeed failed
      */
      repository.completedRequests.get() == 1 && !viewModel.uiState.value.isLoading
    }
  }

  private object UnusedPhotos : PersonPhotoRepository {
    override suspend fun setPhoto(circle: CareCircle, personId: String, file: File) =
        Result.success(Unit)

    override suspend fun getPhotoFile(circle: CareCircle, storagePath: String) = error("unused")

    override suspend fun savePendingPhoto(file: File) = Result.success(file)

    override suspend fun uploadPendingPhoto(circle: CareCircle) = Result.success(Unit)

    override suspend fun pendingPhoto(): File? = null

    override suspend fun removePendingPhoto() = Result.success(Unit)

    override suspend fun clearLocalPhotos() = Unit
  }

  /** Stores no active circle: this test does not check the switch to the new circle. */
  private object NoActiveCircle : ActiveCircleRepository {
    override fun activeCircleId(uid: String, circleIds: List<String>): Flow<String?> = flowOf(null)

    override suspend fun setActiveCircle(uid: String, id: String) = Unit

    override suspend fun clear(uid: String) = Unit
  }

  /** Nobody is signed in, so the new circle is never stored as active. */
  private object SignedOutAuth : AuthRepository {
    override val currentUser: AuthUser? = null

    override suspend fun signInWithGoogle(credential: Credential): Result<AuthUser> =
        error("Not used by this test")

    override suspend fun reauthenticateWithGoogle(credential: Credential): Result<Unit> =
        error("Not used by this test")

    override suspend fun signOut(): Result<Unit> = error("Not used by this test")
  }

  /** A circle that already has a bucket, so the pending-photo upload path can finish. */
  private object ReadyCircles : CareCircleRepository {
    override fun newId() = "circle-1"

    override suspend fun getCircle(circleId: String) =
        Result.success(CareCircle(id = circleId, storageBucket = "bucket"))

    override suspend fun addPerson(circleId: String, person: Person) = error("unused")
  }

  private class FakeOnboardingRepository : OnboardingRepository {
    val submittedNames = ConcurrentLinkedQueue<String>()
    val results = ConcurrentLinkedQueue<Result<CareCircle>>()
    val completedRequests = AtomicInteger(0)
    @Volatile var gate: CompletableDeferred<Unit>? = null

    override suspend fun createInitialCareCircle(name: String): Result<CareCircle> {
      submittedNames.add(name)
      gate?.await()
      val result = results.poll() ?: Result.success(CareCircle(id = "circle-1", name = name))

      completedRequests.incrementAndGet()
      return result
    }
  }
}
