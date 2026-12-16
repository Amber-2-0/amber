// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.common.seeMedias.medias.specificPerson

import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.media.audio.AudioPlayer
import com.github.se.amber.data.media.audio.AudioPlayerProvider
import com.github.se.amber.data.media.audio.AudioState
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.common.seeMedias.medias.SeeGeneralMediasUIState
import com.github.se.amber.ui.media.audio.AudioPlaybackState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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
class SeeMediasSpecificPersonViewModelTest {

  private val mediaRepository = mockk<MediaRepository>()
  private val circleRepository = mockk<CareCircleRepository>()
  private val profileRepository = mockk<ProfileRepository>()
  private val activeCircleRepository = mockk<ActiveCircleRepository>()
  private val playerState = MutableStateFlow(AudioState())
  private val audioPlayer =
      mockk<AudioPlayer>(relaxed = true) { every { state } returns playerState }
  private val testDispatcher = UnconfinedTestDispatcher()

  private val personId = "person1"
  private val otherId = "person2"

  private val profile =
      UserProfile(
          uid = "patient",
          role = Role.PATIENT,
          person = Person(),
          circleIds = listOf("circle1"),
      )

  // The person is a member without an account by default: it is in the circle
  private val circle =
      CareCircle(
          id = "circle1",
          people = mapOf(personId to Person(firstName = "Evangeline", nickname = "Eva")),
      )

  private val withPerson = MediaItem.Picture(id = "p1", shownIds = listOf(personId))
  private val withPerson2 = MediaItem.Picture(id = "p2", shownIds = listOf(otherId, personId))
  private val withoutPerson = MediaItem.Picture(id = "p3", shownIds = listOf(otherId))
  private val withNobody = MediaItem.Picture(id = "p4", shownIds = emptyList())
  private val audioWithPerson = MediaItem.Audio(id = "a1", shownIds = listOf(personId))
  private val audioWithoutPerson = MediaItem.Audio(id = "a2", shownIds = listOf(otherId))
  private val textWithPerson = MediaItem.Text(id = "t1", shownIds = listOf(personId))

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle1")
    coEvery { circleRepository.getCircle("circle1") } returns Result.success(circle)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(emptyList())
    coEvery { profileRepository.getProfile(any()) } returns Result.success(null)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun createViewModel(id: String = personId) =
      SeeMediasSpecificPersonViewModel(
          personId = id,
          mediaRepository = mediaRepository,
          circleRepository = circleRepository,
          profileRepository = profileRepository,
          activeCircleRepository = activeCircleRepository,
          audioPlayer = audioPlayer,
      )

  // ---------------------------------------------------------------------------------------------
  // Filtering
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `only the medias crediting the person are kept, whatever their type`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(
            listOf(
                withPerson,
                withoutPerson,
                audioWithPerson,
                audioWithoutPerson,
                withPerson2,
                withNobody,
                textWithPerson,
            )
        )

    val state = createViewModel().uiState.value as SeeGeneralMediasUIState.Content

    assertEquals(listOf(withPerson, audioWithPerson, withPerson2, textWithPerson), state.items)
    assertEquals(profile, state.userProfile)
    assertEquals(circle, state.careCircle)
    assertNull(state.errorMsgRes)
  }

  @Test
  fun `state is Empty when no media credits the person`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(withoutPerson, audioWithoutPerson, withNobody))

    assertTrue(createViewModel().uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun `state is Empty when there is no media at all`() {
    assertTrue(createViewModel().uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun `another person id keeps another list of medias`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(withPerson, withoutPerson))

    val state = createViewModel(otherId).uiState.value as SeeGeneralMediasUIState.Content

    assertEquals(listOf(withoutPerson), state.items)
  }

  @Test
  fun `media updates are reflected live`() {
    val media = MutableStateFlow<List<MediaItem>>(emptyList())
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)

    media.value = listOf(withPerson, withoutPerson)
    assertEquals(
        listOf(withPerson),
        (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
    )

    media.value = listOf(withoutPerson)
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Empty)
  }

  @Test
  fun `state is Loading until the first media list arrives`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }

    assertTrue(createViewModel().uiState.value is SeeGeneralMediasUIState.Loading)
  }

  // ---------------------------------------------------------------------------------------------
  // Active care circle
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `the medias and the name come from the active circle of the user`() {
    val circle2 =
        CareCircle(
            id = "circle2",
            people = mapOf(personId to Person(firstName = "Evangeline", nickname = "Vangie")),
        )
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(
            profile.copy(
                uid = "caregiver",
                role = Role.CAREGIVER,
                circleIds = listOf("circle1", "circle2"),
            )
        )
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle2")
    coEvery { circleRepository.getCircle("circle2") } returns Result.success(circle2)
    coEvery { mediaRepository.observeApprovedMedia("circle2") } returns flowOf(listOf(withPerson))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content
    assertEquals(circle2, state.careCircle)
    assertEquals(listOf(withPerson), state.items)
    assertEquals(PersonNameState.Loaded("Vangie"), viewModel.personName.value)
    coVerify(exactly = 0) { circleRepository.getCircle("circle1") }
  }

  // ---------------------------------------------------------------------------------------------
  // personName
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `personName is loading while the screen is loading`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }

    assertEquals(PersonNameState.Loading, createViewModel().personName.value)
  }

  @Test
  fun `personName is the nickname of a person of the circle`() {
    assertEquals(PersonNameState.Loaded("Eva"), createViewModel().personName.value)
    coVerify(exactly = 0) { profileRepository.getProfile(any()) }
  }

  @Test
  fun `personName falls back on the first name when the nickname is blank`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(
            circle.copy(
                people = mapOf(personId to Person(firstName = "Evangeline", nickname = " "))
            )
        )

    assertEquals(PersonNameState.Loaded("Evangeline"), createViewModel().personName.value)
  }

  @Test
  fun `personName falls back on the first name when there is no nickname`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(
            circle.copy(
                people = mapOf(personId to Person(firstName = "Evangeline", nickname = null))
            )
        )

    assertEquals(PersonNameState.Loaded("Evangeline"), createViewModel().personName.value)
  }

  @Test
  fun `personName comes from the profile when the person is a member of the circle`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(circle.copy(people = emptyMap()))
    coEvery { profileRepository.getProfile(personId) } returns
        Result.success(
            UserProfile(
                uid = personId,
                role = Role.CAREGIVER,
                person = Person(firstName = "Marc", nickname = "Marco"),
            )
        )

    assertEquals(PersonNameState.Loaded("Marco"), createViewModel().personName.value)
  }

  @Test
  fun `personName is loaded without a name when the person cannot be found anywhere`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(circle.copy(people = emptyMap()))
    coEvery { profileRepository.getProfile(personId) } returns Result.failure(Exception("boom"))

    assertEquals(PersonNameState.Loaded(null), createViewModel().personName.value)
  }

  @Test
  fun `personName is loaded without a name when the member profile does not exist`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(circle.copy(people = emptyMap()))
    coEvery { profileRepository.getProfile(personId) } returns Result.success(null)

    assertEquals(PersonNameState.Loaded(null), createViewModel().personName.value)
  }

  @Test
  fun `personName stays loading while the member profile is read, then ends with the name`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(circle.copy(people = emptyMap()))
    val profileRead = CompletableDeferred<Result<UserProfile?>>()
    coEvery { profileRepository.getProfile(personId) } coAnswers { profileRead.await() }
    val viewModel = createViewModel()
    assertEquals(PersonNameState.Loading, viewModel.personName.value)

    profileRead.complete(
        Result.success(
            UserProfile(uid = personId, role = Role.CAREGIVER, person = Person(firstName = "Marc"))
        )
    )

    assertEquals(PersonNameState.Loaded("Marc"), viewModel.personName.value)
  }

  @Test
  fun `personName stays loading while the member profile is read, then ends when it fails`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(circle.copy(people = emptyMap()))
    val profileRead = CompletableDeferred<Result<UserProfile?>>()
    coEvery { profileRepository.getProfile(personId) } coAnswers { profileRead.await() }
    val viewModel = createViewModel()
    assertEquals(PersonNameState.Loading, viewModel.personName.value)

    profileRead.complete(Result.failure(Exception("offline")))

    assertEquals(PersonNameState.Loaded(null), viewModel.personName.value)
  }

  @Test
  fun `personName follows the active circle`() {
    val circle2 = CareCircle(id = "circle2", people = emptyMap())
    val activeCircle = MutableStateFlow("circle1")
    every { activeCircleRepository.activeCircleId(any(), any()) } returns activeCircle
    coEvery { mediaRepository.observeApprovedMedia("circle2") } returns flowOf(emptyList())
    coEvery { circleRepository.getCircle("circle2") } returns Result.success(circle2)
    val profileRead = CompletableDeferred<Result<UserProfile?>>()
    coEvery { profileRepository.getProfile(personId) } coAnswers { profileRead.await() }
    val viewModel = createViewModel()
    assertEquals(PersonNameState.Loaded("Eva"), viewModel.personName.value)

    activeCircle.value = "circle2"
    // The old name must not stay while the new one is read
    assertEquals(PersonNameState.Loading, viewModel.personName.value)

    profileRead.complete(
        Result.success(
            UserProfile(
                uid = personId,
                role = Role.CAREGIVER,
                person = Person(firstName = "Vangie"),
            )
        )
    )
    assertEquals(PersonNameState.Loaded("Vangie"), viewModel.personName.value)
  }

  @Test
  fun `the name is looked up once even if the media list is updated`() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(circle.copy(people = emptyMap()))
    coEvery { profileRepository.getProfile(personId) } returns
        Result.success(
            UserProfile(uid = personId, role = Role.CAREGIVER, person = Person(firstName = "Marc"))
        )
    val media = MutableStateFlow<List<MediaItem>>(emptyList())
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()

    media.value = listOf(withPerson)
    media.value = listOf(withPerson, withPerson2)

    assertEquals(PersonNameState.Loaded("Marc"), viewModel.personName.value)
    coVerify(exactly = 1) { profileRepository.getProfile(personId) }
  }

  // ---------------------------------------------------------------------------------------------
  // Playback
  // ---------------------------------------------------------------------------------------------

  private val audioFile = File("a1.m4a")

  /** The player reports [audioFile] as playing once it is asked to play it. */
  private fun playerStartsPlayingTheFile() {
    coEvery { audioPlayer.play(audioFile) } coAnswers
        {
          playerState.value =
              AudioState(file = audioFile, isPlaying = true, positionMs = 0L, durationMs = 5_000L)
        }
  }

  private fun viewModelWithAnAudio(): SeeMediasSpecificPersonViewModel {
    coEvery { mediaRepository.getFile(circle, audioWithPerson) } returns Result.success(audioFile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(audioWithPerson))
    return createViewModel()
  }

  @Test
  fun `play downloads the audio of the circle then plays it`() {
    playerStartsPlayingTheFile()
    val viewModel = viewModelWithAnAudio()

    viewModel.onPlayPause(audioWithPerson)

    coVerify(exactly = 1) { mediaRepository.getFile(circle, audioWithPerson) }
    coVerify(exactly = 1) { audioPlayer.play(audioFile) }
    assertEquals(
        AudioPlaybackState.Playing(0L, 5_000L),
        viewModel.playbackStates.value[audioWithPerson.id],
    )
  }

  @Test
  fun `a second press pauses the playing audio and a third resumes it`() {
    playerStartsPlayingTheFile()
    val viewModel = viewModelWithAnAudio()
    viewModel.onPlayPause(audioWithPerson)

    viewModel.onPlayPause(audioWithPerson)
    verify(exactly = 1) { audioPlayer.pause() }

    playerState.value = playerState.value.copy(isPlaying = false)
    viewModel.onPlayPause(audioWithPerson)
    verify(exactly = 1) { audioPlayer.resume() }
    // The file is downloaded only once
    coVerify(exactly = 1) { mediaRepository.getFile(any(), any()) }
  }

  @Test
  fun `a download failure shows an error on the audio card`() {
    coEvery { mediaRepository.getFile(circle, audioWithPerson) } returns
        Result.failure(IOException("offline"))
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(audioWithPerson))
    val viewModel = createViewModel()

    viewModel.onPlayPause(audioWithPerson)

    assertEquals(
        AudioPlaybackState.Error(durationMs = audioWithPerson.durationMs),
        viewModel.playbackStates.value[audioWithPerson.id],
    )
    coVerify(exactly = 0) { audioPlayer.play(any()) }
  }

  @Test
  fun `play does nothing while the care circle is not loaded`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    val viewModel = createViewModel()

    viewModel.onPlayPause(audioWithPerson)

    coVerify(exactly = 0) { mediaRepository.getFile(any(), any()) }
    assertTrue(viewModel.playbackStates.value.isEmpty())
  }

  @Test
  fun `restart seeks the loaded audio to the start`() {
    playerStartsPlayingTheFile()
    val viewModel = viewModelWithAnAudio()
    viewModel.onPlayPause(audioWithPerson)

    viewModel.onRestart(audioWithPerson)

    verify(exactly = 1) { audioPlayer.seekTo(0L) }
  }

  @Test
  fun `restart does nothing for an audio that was never played`() {
    val viewModel = viewModelWithAnAudio()

    viewModel.onRestart(audioWithPerson)

    verify(exactly = 0) { audioPlayer.seekTo(any()) }
  }

  @Test
  fun `the player is stopped when the playing audio leaves the list`() {
    playerStartsPlayingTheFile()
    val media = MutableStateFlow<List<MediaItem>>(listOf(audioWithPerson, withPerson))
    coEvery { mediaRepository.getFile(circle, audioWithPerson) } returns Result.success(audioFile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()
    viewModel.onPlayPause(audioWithPerson)

    // Only the picture is left: onItemsChanged receives no audio
    media.value = listOf(withPerson)

    verify(exactly = 1) { audioPlayer.stop(audioFile) }
  }

  @Test
  fun `the player keeps playing when only pictures are added to the list`() {
    playerStartsPlayingTheFile()
    val media = MutableStateFlow<List<MediaItem>>(listOf(audioWithPerson))
    coEvery { mediaRepository.getFile(circle, audioWithPerson) } returns Result.success(audioFile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns media
    val viewModel = createViewModel()
    viewModel.onPlayPause(audioWithPerson)

    media.value = listOf(audioWithPerson, withPerson)

    verify(exactly = 0) { audioPlayer.stop(any()) }
  }

  @Test
  fun `hiding the screen pauses the playing audio`() {
    playerStartsPlayingTheFile()
    val viewModel = viewModelWithAnAudio()
    viewModel.onPlayPause(audioWithPerson)

    viewModel.onScreenHidden()

    verify(exactly = 1) { audioPlayer.pause() }
  }

  // ---------------------------------------------------------------------------------------------
  // Errors
  // ---------------------------------------------------------------------------------------------

  @Test
  fun `blocking error when the profile fails to load`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))

    val viewModel = createViewModel()

    val state = viewModel.uiState.value as SeeGeneralMediasUIState.BlockingError
    assertEquals(R.string.seeMediasSpecificPersonErrorLoadProfile, state.errorMsgRes)
    // The circle never loads, so the name is never looked up: the screen shows its fallback
    assertEquals(PersonNameState.Loading, viewModel.personName.value)
  }

  @Test
  fun `blocking error when no profile is found`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(null)

    val state = createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError

    assertEquals(R.string.seeMediasSpecificPersonErrorNoProfile, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the user has no active circle`() {
    coEvery { profileRepository.getCurrentProfile() } returns
        Result.success(profile.copy(circleIds = emptyList()))
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(null)

    val state = createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError

    assertEquals(R.string.seeMediasSpecificPersonErrorNoCircle, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the circle fails to load`() {
    coEvery { circleRepository.getCircle("circle1") } returns Result.failure(Exception("boom"))

    val state = createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError

    assertEquals(R.string.seeMediasSpecificPersonErrorLoadCircle, state.errorMsgRes)
  }

  @Test
  fun `blocking error when the media flow fails before anything is displayed`() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flow { throw RuntimeException("offline") }

    val state = createViewModel().uiState.value as SeeGeneralMediasUIState.BlockingError

    assertEquals(R.string.seeMediasSpecificPersonErrorLoadMedia, state.errorMsgRes)
  }

  @Test
  fun `retry reloads the medias after a blocking error`() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
    val viewModel = createViewModel()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.BlockingError)

    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(withPerson))
    viewModel.retry()

    assertEquals(
        listOf(withPerson),
        (viewModel.uiState.value as SeeGeneralMediasUIState.Content).items,
    )
    assertEquals(PersonNameState.Loaded("Eva"), viewModel.personName.value)
  }

  @Test
  fun defaultRepositoriesComeFromProviders() {
    mockkObject(
        MediaRepositoryProvider.default,
        CareCircleRepositoryProvider.default,
        ProfileRepositoryProvider.default,
        ActiveCircleRepositoryProvider.default,
        AudioPlayerProvider.default,
    )
    try {
      every { MediaRepositoryProvider.default.repository } returns mediaRepository
      every { CareCircleRepositoryProvider.default.repository } returns circleRepository
      every { ProfileRepositoryProvider.default.repository } returns profileRepository
      every { ActiveCircleRepositoryProvider.default.repository } returns activeCircleRepository
      every { AudioPlayerProvider.default.player } returns audioPlayer
      coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(listOf(withPerson))

      val viewModel = SeeMediasSpecificPersonViewModel(personId = personId)
      val state = viewModel.uiState.value as SeeGeneralMediasUIState.Content

      assertEquals(listOf(withPerson), state.items)
      assertEquals(PersonNameState.Loaded("Eva"), viewModel.personName.value)
    } finally {
      unmockkObject(
          MediaRepositoryProvider.default,
          CareCircleRepositoryProvider.default,
          ProfileRepositoryProvider.default,
          ActiveCircleRepositoryProvider.default,
          AudioPlayerProvider.default,
      )
    }
  }
}
