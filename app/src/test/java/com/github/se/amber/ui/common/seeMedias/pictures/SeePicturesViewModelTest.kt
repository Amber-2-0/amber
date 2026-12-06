package com.github.se.amber.ui.common.seeMedias.pictures

import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MediaRepository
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
import org.junit.Assert
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SeePicturesViewModelTest {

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

  private val picture1 = MediaItem.Picture(id = "p1", width = 400, height = 300)
  private val picture2 = MediaItem.Picture(id = "p2", width = 300, height = 400)
  private val audio = MediaItem.Audio(id = "a1")
  private val text = MediaItem.Text(id = "t1")

  @Before
  fun setUp() {
    // Unconfined: the coroutines launched in init run immediately, no need to advance time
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
      SeePicturesViewModel(
          mediaRepository,
          circleRepository,
          profileRepository,
          activeCircleRepository,
      )

  // ---------------------------------------------------------------------------------------------
  // Content / Empty
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `loads the profile into the content state`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(profile, state.userProfile)
      Assert.assertNull(state.errorMsgRes)
  }

  @Test
  fun `loads the care circle into the content state`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(circle, state.careCircle)
  }

  @Test
  fun `keeps only the pictures in repository order`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
            flowOf(listOf(picture1, audio, picture2, text))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(listOf(picture1, picture2), state.items)
  }

  @Test
  fun `state is Empty when there is no media`() {
    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Empty
      Assert.assertEquals(profile, state.userProfile)
      Assert.assertEquals(circle, state.careCircle)
      Assert.assertNull(state.errorMsgRes)
  }

  @Test
  fun `state is Empty when there is media but no picture`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(audio, text))

    val viewModel = createViewModel()

      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun `state is Loading until the first media list arrives`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }

    val viewModel = createViewModel()

      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Loading)
  }

  @Test
  fun `media updates are reflected live`() {
    val media = MutableStateFlow<List<MediaItem>>(emptyList())
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()
      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)

    media.value = listOf(picture1)
      Assert.assertEquals(
          listOf(picture1),
          (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
      )

    media.value = listOf(picture1, picture2)
      Assert.assertEquals(
          listOf(picture1, picture2),
          (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
      )

    media.value = emptyList()
      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
  }

  // ---------------------------------------------------------------------------------------------
  // Active care circle
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `uses the active circle of the user, not the first circle of the profile`() {
    val circle2 = CareCircle(id = "circle2")
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = listOf("circle1", "circle2")))
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle2")
    coEvery { circleRepository.getCircle("circle2") } returns Result.success(circle2)
    coEvery { mediaRepository.observeApprovedMedia("circle2") } returns flowOf(listOf(picture2))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(circle2, state.careCircle)
      Assert.assertEquals(listOf(picture2), state.items)
      verify(exactly = 1) {
          activeCircleRepository.activeCircleId("patient", listOf("circle1", "circle2"))
      }
      coVerify(exactly = 0) { circleRepository.getCircle("circle1") }
      coVerify(exactly = 0) { mediaRepository.observeApprovedMedia("circle1") }
  }

  @Test
  fun `switching the active circle loads the medias of the new circle`() {
    val activeCircleId = MutableStateFlow<String?>("circle1")
    val circle2 = CareCircle(id = "circle2")
    every { activeCircleRepository.activeCircleId(any(), any()) } returns activeCircleId
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    coEvery { circleRepository.getCircle("circle2") } returns Result.success(circle2)
    coEvery { mediaRepository.observeApprovedMedia("circle2") } returns flowOf(listOf(picture2))
    val viewModel = createViewModel()
      Assert.assertEquals(
          listOf(picture1),
          (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
      )

    activeCircleId.value = "circle2"

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(circle2, state.careCircle)
      Assert.assertEquals(listOf(picture2), state.items)
  }

  // ---------------------------------------------------------------------------------------------
  // Blocking errors
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `blocking error when no profile is found`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorNoProfile, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the profile fails to load`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorLoadProfile, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the user has no active circle`() {
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = emptyList()))
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(null)

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorNoCircle, state.errorMsgRes)
      coVerify(exactly = 0) { circleRepository.getCircle(any()) }
      coVerify(exactly = 0) { mediaRepository.observeApprovedMedia(any()) }
  }

  @Test
  fun `blocking error when the active circle id is blank`() {
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("  ")

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorNoCircle, state.errorMsgRes)
      coVerify(exactly = 0) { circleRepository.getCircle(any()) }
  }

  @Test
  fun `blocking error when the care circle fails to load`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.failure(Exception("circle error"))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorLoadCircle, state.errorMsgRes)
      coVerify(exactly = 0) { mediaRepository.observeApprovedMedia(any()) }
  }

  @Test
  fun `blocking error when the media flow fails before anything is displayed`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
            flow { throw RuntimeException("media error") }

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorLoadMedia, state.errorMsgRes)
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
      Assert.assertEquals(listOf(picture1), state.items)
      Assert.assertEquals(R.string.seePicturesErrorLoadMedia, state.errorMsgRes)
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
      Assert.assertEquals(R.string.seePicturesErrorLoadMedia, state.errorMsgRes)
  }

  @Test
  fun `clearErrorMsg resets the error on Content`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
            flow {
                emit(listOf(picture1))
                throw RuntimeException("media error")
            }
    val viewModel = createViewModel()
      Assert.assertEquals(
          R.string.seePicturesErrorLoadMedia,
          (viewModel.uiState.value as SeeGeneralMediasUIState.Content).errorMsgRes,
      )

    viewModel.clearErrorMsg()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertNull(state.errorMsgRes)
      Assert.assertEquals(listOf(picture1), state.items)
  }

  @Test
  fun `clearErrorMsg resets the error on Empty`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
            flow {
                emit(emptyList())
                throw RuntimeException("media error")
            }
    val viewModel = createViewModel()
      Assert.assertEquals(
          R.string.seePicturesErrorLoadMedia,
          (viewModel.uiState.value as SeeGeneralMediasUIState.Empty).errorMsgRes,
      )

    viewModel.clearErrorMsg()

      Assert.assertNull((viewModel.uiState.value as SeeGeneralMediasUIState.Empty).errorMsgRes)
  }

  @Test
  fun `clearErrorMsg does not change a blocking error`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)
    val viewModel = createViewModel()

    viewModel.clearErrorMsg()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
      Assert.assertEquals(R.string.seePicturesErrorNoProfile, state.errorMsgRes)
  }

  // ---------------------------------------------------------------------------------------------
  // retry / refresh
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `retry reloads everything after a failure`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
    val viewModel = createViewModel()
      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.BlockingError)

    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    viewModel.retry()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(circle, state.careCircle)
      Assert.assertEquals(listOf(picture1), state.items)
  }

  @Test
  fun `retry goes back to Loading while reloading`() {
    val viewModel = createViewModel()
      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    viewModel.retry()

      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Loading)
  }

  @Test
  fun `refreshUIState keeps the current content while reloading`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    val viewModel = createViewModel()
      Assert.assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Content)

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    viewModel.refreshUIState()

    // no flash of the loading screen: the old content is still displayed
    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(listOf(picture1), state.items)
  }

  @Test
  fun `refreshUIState updates the pictures with the new media`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(picture1))
    val viewModel = createViewModel()

    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
            flowOf(listOf(picture1, picture2))
    viewModel.refreshUIState()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
      Assert.assertEquals(listOf(picture1, picture2), state.items)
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
      Assert.assertEquals(listOf(picture2), state.items)
  }
}