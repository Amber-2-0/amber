// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.patient.seeMedias.pictures

import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.patient.seeMedias.medias.SeeGeneralMediasUIState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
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
class SeePicturesViewModelTest {

  private val mediaRepository = mockk<MediaRepository>()
  private val circleRepository = mockk<CareCircleRepository>()
  private val profileRepository = mockk<ProfileRepository>()

  private val profile =
      UserProfile(
          uid = "patient",
          role = Role.PATIENT,
          person = Person(),
          circleIds = listOf("circle1"),
      )
  private val circle = CareCircle(id = "circle1")

  private val picture1 = MediaItem.Picture(id = "p1", width = 400, height = 300)
  private val picture2 = MediaItem.Picture(id = "p2", width = 300, height = 400)
  private val audio = MediaItem.Audio(id = "a1")
  private val text = MediaItem.Text(id = "t1")

  @Before
  fun setUp() {
    // Unconfined: the coroutines launched in init run immediately, no need to advance time
    Dispatchers.setMain(UnconfinedTestDispatcher())
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    coEvery { circleRepository.getCircle("circle1") } returns Result.success(circle)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(emptyList())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel() =
      SeePicturesViewModel(mediaRepository, circleRepository, profileRepository)

  // ---------------------------------------------------------------------------------------------
  // Content / Empty
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `loads the profile into the content state`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(profile, state.patientProfile)
    assertNull(state.errorMsgRes)
  }

  @Test
  fun `loads the care circle into the content state`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(circle, state.careCircle)
  }

  @Test
  fun `keeps only the pictures in repository order`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(picture1, audio, picture2, text))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(picture1, picture2), state.items)
  }

  @Test
  fun `state is Empty when there is no media`() {
    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Empty
    assertEquals(profile, state.patientProfile)
    assertEquals(circle, state.careCircle)
    assertNull(state.errorMsgRes)
  }

  @Test
  fun `state is Empty when there is media but no picture`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(audio, text))

    val viewModel = createViewModel()

    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun `state is Loading until the first media list arrives`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }

    val viewModel = createViewModel()

    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Loading)
  }

  @Test
  fun `media updates are reflected live`() {
    val media = MutableStateFlow<List<MediaItem>>(emptyList())
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)

    media.value = listOf(picture1)
    assertEquals(
        listOf(picture1),
        (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
    )

    media.value = listOf(picture1, picture2)
    assertEquals(
        listOf(picture1, picture2),
        (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
    )

    media.value = emptyList()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
  }

  // ---------------------------------------------------------------------------------------------
  // Blocking errors
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `blocking error when no profile is found`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorNoProfile, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the profile fails to load`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorLoadProfile, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the profile has no circle`() {
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = emptyList()))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorNoCircle, state.errorMsgRes)
    coVerify(exactly = 0) { circleRepository.getCircle(any()) }
    coVerify(exactly = 0) { mediaRepository.observeApprovedMedia(any()) }
  }

  @Test
  fun `blocking error when the profile only has blank circle ids`() {
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = listOf("", "  ")))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorNoCircle, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the care circle fails to load`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.failure(Exception("circle error"))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorLoadCircle, state.errorMsgRes)
    coVerify(exactly = 0) { mediaRepository.observeApprovedMedia(any()) }
  }

  @Test
  fun `blocking error when the media flow fails before anything is displayed`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow { throw RuntimeException("media error") }

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorLoadMedia, state.errorMsgRes)
  }

  @Test
  fun `uses the first non-blank circle id`() {
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = listOf("", "circle1")))

    val viewModel = createViewModel()

    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
    coVerify { circleRepository.getCircle("circle1") }
  }

  // ---------------------------------------------------------------------------------------------
  // Non-blocking errors
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `non-blocking error keeps the pictures when the media flow fails after content`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow {
          emit(listOf(picture1))
          throw RuntimeException("media error")
        }

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(picture1), state.items)
    assertEquals(R.string.seePicturesErrorLoadMedia, state.errorMsgRes)
  }

  @Test
  fun `non-blocking error is attached to Empty when the media flow fails after an empty list`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow {
          emit(emptyList())
          throw RuntimeException("media error")
        }

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Empty
    assertEquals(R.string.seePicturesErrorLoadMedia, state.errorMsgRes)
  }

  @Test
  fun `clearErrorMsg resets the error on Content`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow {
          emit(listOf(picture1))
          throw RuntimeException("media error")
        }
    val viewModel = createViewModel()
    assertEquals(
        R.string.seePicturesErrorLoadMedia,
        (viewModel.uiState.value as SeeGeneralMediasUIState.Content).errorMsgRes,
    )

    viewModel.clearErrorMsg()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertNull(state.errorMsgRes)
    assertEquals(listOf(picture1), state.items)
  }

  @Test
  fun `clearErrorMsg resets the error on Empty`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow {
          emit(emptyList())
          throw RuntimeException("media error")
        }
    val viewModel = createViewModel()
    assertEquals(
        R.string.seePicturesErrorLoadMedia,
        (viewModel.uiState.value as SeeGeneralMediasUIState.Empty).errorMsgRes,
    )

    viewModel.clearErrorMsg()

    assertNull((viewModel.uiState.value as SeeGeneralMediasUIState.Empty).errorMsgRes)
  }

  @Test
  fun `clearErrorMsg does not change a blocking error`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)
    val viewModel = createViewModel()

    viewModel.clearErrorMsg()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seePicturesErrorNoProfile, state.errorMsgRes)
  }

  // ---------------------------------------------------------------------------------------------
  // retry / refresh
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `retry reloads everything after a failure`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.BlockingError)

    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    viewModel.retry()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(circle, state.careCircle)
    assertEquals(listOf(picture1), state.items)
  }

  @Test
  fun `retry goes back to Loading while reloading`() {
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    viewModel.retry()

    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Loading)
  }

  @Test
  fun `refreshUIState keeps the current content while reloading`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Content)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    viewModel.refreshUIState()

    // no flash of the loading screen: the old content is still displayed
    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(picture1), state.items)
  }

  @Test
  fun `refreshUIState updates the pictures with the new media`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    val viewModel = createViewModel()

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(picture1, picture2))
    viewModel.refreshUIState()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(picture1, picture2), state.items)
  }

  @Test
  fun `retry stops observing the previous media flow`() {
    val oldMedia = MutableStateFlow<List<MediaItem>>(listOf(picture1))
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns oldMedia
    val viewModel = createViewModel()

    val newMedia = MutableStateFlow<List<MediaItem>>(listOf(picture2))
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns newMedia
    viewModel.retry()

    oldMedia.value = listOf(picture1, audio) // must be ignored
    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(listOf(picture2), state.items)
  }
}
