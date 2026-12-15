// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common.seeMedias.texts

import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasUIState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeeTextsViewModelTest {

  private val mediaRepository = mockk<MediaRepository>()
  private val circleRepository = mockk<CareCircleRepository>()
  private val profileRepository = mockk<ProfileRepository>()
  private val activeCircleRepository = mockk<ActiveCircleRepository>()

  private val profile =
      UserProfile(
          uid = "patient",
          role = Role.PATIENT,
          person = Person(),
          circleIds = listOf("circle1"),
      )
  private val circle = CareCircle(id = "circle1")

  private val text1 = MediaItem.Text(id = "t1", title = "Market", text = "We went to the market.")
  private val text2 = MediaItem.Text(id = "t2", title = "Park", text = "A walk in the park.")
  private val picture = MediaItem.Picture(id = "p1")
  private val audio = MediaItem.Audio(id = "a1")

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle1")
    coEvery { circleRepository.getCircle("circle1") } returns Result.success(circle)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(emptyList())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel() =
      SeeTextsViewModel(
          mediaRepository,
          circleRepository,
          profileRepository,
          activeCircleRepository,
      )

  @Test
  fun keepsOnlyTextsInRepositoryOrder_andCoversLoadingEmptyContentStates() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    assertTrue(createViewModel().uiState.value is SeeGeneralMediasUIState.Loading)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(emptyList())
    val empty = createViewModel().uiState.value as SeeGeneralMediasUIState.Empty
    assertEquals(profile, empty.userProfile)
    assertEquals(circle, empty.careCircle)
    assertNull(empty.errorMsgRes)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(picture, text1, audio, text2))
    val content = createViewModel().uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(text1, text2), content.items)
    assertEquals(profile, content.userProfile)
    assertEquals(circle, content.careCircle)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(picture, audio))
    assertTrue(createViewModel().uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun mediaUpdatesAreReflectedLive_keepingOnlyTexts() {
    val media = MutableStateFlow<List<MediaItem>>(emptyList())
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)

    media.value = listOf(text1, picture)
    assertEquals(listOf(text1), (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items)

    media.value = listOf(text1, text2, audio)
    assertEquals(
        listOf(text1, text2),
        (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
    )

    media.value = emptyList()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun usesTheActiveCircleOfTheUser_andFollowsItsChanges() {
    val circle2 = CareCircle(id = "circle2")
    val activeCircleId = MutableStateFlow<String?>("circle2")
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(
            profile.copy(
                uid = "caregiver",
                role = Role.CAREGIVER,
                circleIds = listOf("circle1", "circle2"),
            )
        )
    every { activeCircleRepository.activeCircleId(any(), any()) } returns activeCircleId
    coEvery { circleRepository.getCircle("circle2") } returns Result.success(circle2)
    coEvery { mediaRepository.observeApprovedMedia("circle2") } returns
        flowOf(listOf(text2, picture))
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(text1))

    val viewModel = createViewModel()

    // The active circle is used, not the first circle of the profile
    val first = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(circle2, first.careCircle)
    assertEquals(listOf(text2), first.items)
    verify(exactly = 1) {
      activeCircleRepository.activeCircleId("caregiver", listOf("circle1", "circle2"))
    }
    coVerify(exactly = 0) { circleRepository.getCircle("circle1") }

    // Switching the active circle loads the texts of the new one
    activeCircleId.value = "circle1"

    val second = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(circle, second.careCircle)
    assertEquals(listOf(text1), second.items)
  }

  @Test
  fun blockingErrorsUseTextSpecificResources() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)
    assertEquals(
        R.string.seeMediasErrorNoProfile,
        (createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError).errorMsgRes,
    )

    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
    assertEquals(
        R.string.seeMediasErrorLoadProfile,
        (createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError).errorMsgRes,
    )

    // No active circle: the user is in no circle (or none is active)
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = emptyList()))
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(null)
    assertEquals(
        R.string.seeMediasErrorNoCircle,
        (createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError).errorMsgRes,
    )

    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle1")
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.failure(Exception("circle error"))
    assertEquals(
        R.string.seeMediasErrorLoadCircle,
        (createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError).errorMsgRes,
    )

    coEvery { circleRepository.getCircle("circle1") } returns Result.success(circle)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow { throw RuntimeException("media error") }
    assertEquals(
        R.string.seeMediasErrorLoadMedia,
        (createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError).errorMsgRes,
    )
  }

  @Test
  fun nonBlockingMediaError_andClearErrorMsg_andRetry() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow {
          emit(listOf(text1))
          throw RuntimeException("media error")
        }
    val viewModel = createViewModel()
    val withError = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(text1), withError.items)
    assertEquals(R.string.seeMediasErrorLoadMedia, withError.errorMsgRes)

    viewModel.clearErrorMsg()
    assertNull((viewModel.uiState.value as SeeGeneralMediasUIState.Content).errorMsgRes)

    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
    val failing = createViewModel()
    assertTrue(failing.uiState.value is SeeGeneralMediasUIState.BlockingError)
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(text2))
    failing.retry()
    assertEquals(
        listOf(text2),
        (failing.uiState.value as SeeGeneralMediasUIState.Content).items,
    )
  }
}
