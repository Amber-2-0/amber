// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.audios

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.media.audio.WAVEFORM_BARS
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.AudioRecordingState
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.caregiver.upload.media.AddPersonDialogTestTags
import com.github.se.amber.ui.caregiver.upload.media.CommonMediaUIState
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolvedTestTags
import com.github.se.amber.ui.caregiver.upload.media.stubAddPersonViewModel
import com.github.se.amber.ui.caregiver.upload.media.stubScreenState
import com.github.se.amber.ui.common.people.AddPersonUIState
import com.github.se.amber.ui.common.people.AddPersonViewModel
import com.github.se.amber.ui.media.audio.AudioRecorderTestTags
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Compose tests for [UploadAudioScreen]. The ViewModel is mocked, except in the add-person test
 * that checks the new person's chip.
 */
class UploadAudiosAndroidTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var viewModel: UploadAudioViewModel
  private lateinit var addPersonViewModel: AddPersonViewModel
  private lateinit var uiStateFlow: MutableStateFlow<UploadAudioUIState>
  private lateinit var addPersonFlow: MutableStateFlow<AddPersonUIState>

  private val recording =
      UploadAudioUIState(
          recordingState = AudioRecordingState.RECORDING,
          waveform = List(WAVEFORM_BARS / 2) { 0.5f },
      )
  private val recorded =
      UploadAudioUIState(
          recordingState = AudioRecordingState.RECORDED,
          audioFile = File("audio.m4a"),
          waveform = List(WAVEFORM_BARS) { 0.5f },
      )

  private val listening = recorded.copy(recordingState = AudioRecordingState.LISTENING)

  /** The error shown under a name with a character it doesn't allow, in the device language. */
  private val nameFormatError: String =
      InstrumentationRegistry.getInstrumentation()
          .targetContext
          .getString(R.string.inputErrorNameFormat)

  /** Whether a field is marked as refused, as it is when its error shows under it. */
  private val hasError = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)
  private val hasNoError = SemanticsMatcher.keyNotDefined(SemanticsProperties.Error)

  /** The ids of the in-memory caregiver, circle and new person of the add-person test. */
  private companion object {
    const val USER_ID = "caregiver1"
    const val CIRCLE_ID = "circle1"
    const val NEW_PERSON_ID = "person1"
    /** How long the real ViewModel may take to load the circle or save the person. */
    const val WAIT_MILLIS = 10_000L
  }

  @Before
  fun setUp() {
    // Already granted, so the permission popup of the screen doesn't cover the tests
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.RECORD_AUDIO,
    )
    uiStateFlow = MutableStateFlow(UploadAudioUIState())
    addPersonFlow = MutableStateFlow(AddPersonUIState())
    viewModel = mockk<UploadAudioViewModel>(relaxed = true).stubScreenState(uiStateFlow)
    addPersonViewModel = stubAddPersonViewModel(state = addPersonFlow)
  }

  private fun launchScreen(
      state: UploadAudioUIState = UploadAudioUIState(),
      goBack: () -> Unit = {},
  ) {
    uiStateFlow.value = state
    composeTestRule.setContent {
      UploadAudioScreen(
          viewModel = viewModel,
          addPersonViewModel = addPersonViewModel,
          goBack = goBack,
      )
    }
  }

  private fun setState(state: UploadAudioUIState) {
    composeTestRule.runOnIdle { uiStateFlow.value = state }
  }

  private fun setAddPersonState(state: AddPersonUIState) {
    composeTestRule.runOnIdle { addPersonFlow.value = state }
  }

  private fun tagged(tag: String) = composeTestRule.onNodeWithTag(tag)

  // ---------- nothing recorded ----------

  @Test
  fun initiallyOnlyTheRecordButtonIsDisplayed() {
    launchScreen()
    tagged(UploadAudioScreenTestTags.RECORD_AUDIO).assertIsDisplayed()
    tagged(UploadAudioScreenTestTags.RECORDING).assertDoesNotExist()
    tagged(UploadAudioScreenTestTags.AUDIO_RECORDED).assertDoesNotExist()
  }

  @Test
  fun clickingTheRecordButtonTellsTheViewModel() {
    launchScreen()
    tagged(UploadAudioScreenTestTags.RECORD_AUDIO).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.onRecordClick(any(), any()) }
  }

  // ---------- recording ----------

  @Test
  fun whileRecordingOnlyTheRecordingIsDisplayed() {
    launchScreen(recording)
    tagged(UploadAudioScreenTestTags.RECORD_AUDIO).assertDoesNotExist()
    tagged(UploadAudioScreenTestTags.RECORDING).assertIsDisplayed()
    tagged(UploadAudioScreenTestTags.AUDIO_RECORDED).assertDoesNotExist()
  }

  @Test
  fun whileRecordingTheNecessaryIsDisplayed() {
    // necessary means the waveform, the delete Button and the stop Button
    launchScreen(recording)
    tagged(AudioRecorderTestTags.WAVEFORM).assertIsDisplayed()
    tagged(AudioRecorderTestTags.DELETE_BUTTON).assertIsDisplayed()
    tagged(AudioRecorderTestTags.STOP_BUTTON).assertIsDisplayed()
  }

  @Test
  fun clickingStopStopsTheRecording() {
    launchScreen(recording)
    tagged(AudioRecorderTestTags.STOP_BUTTON).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.stopRecording() }
  }

  @Test
  fun clickingDeleteWhileRecordingDeletesTheRecording() {
    launchScreen(recording)
    tagged(AudioRecorderTestTags.DELETE_BUTTON).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.deleteRecording() }
  }

  // ---------- recording over ----------

  @Test
  fun onceRecordedOnlyTheRecordedAudioIsDisplayed() {
    launchScreen(recorded)
    tagged(UploadAudioScreenTestTags.RECORD_AUDIO).assertDoesNotExist()
    tagged(UploadAudioScreenTestTags.RECORDING).assertDoesNotExist()
    tagged(UploadAudioScreenTestTags.AUDIO_RECORDED).assertIsDisplayed()
  }

  @Test
  fun onceRecordedTheNecessaryIsDisplayed() {
    // necessary means the full waveform and the delete Button
    launchScreen(recorded)
    tagged(AudioRecorderTestTags.WAVEFORM).assertIsDisplayed()
    tagged(AudioRecorderTestTags.STOP_BUTTON).assertDoesNotExist()
    tagged(AudioRecorderTestTags.DELETE_BUTTON).assertIsDisplayed()
  }

  @Test
  fun onceRecordedThePlayButtonIsDisplayed() {
    launchScreen(recorded)
    tagged(AudioRecorderTestTags.PLAY_BUTTON).assertIsDisplayed()
  }

  @Test
  fun onceRecordedTheStopButtonIsNotDisplayed() {
    launchScreen(recorded)
    tagged(AudioRecorderTestTags.STOP_BUTTON).assertDoesNotExist()
  }

  @Test
  fun clickingPlayOnceRecordedStartsListening() {
    launchScreen(recorded)
    tagged(AudioRecorderTestTags.PLAY_BUTTON).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.playRecording() }
  }

  // ---------- listening ----------

  @Test
  fun whileListeningOnlyTheListeningAudioIsDisplayed() {
    launchScreen(listening)
    tagged(UploadAudioScreenTestTags.LISTENING).assertIsDisplayed()
  }

  @Test
  fun whileListeningTheRecordedAudioIsNotDisplayed() {
    launchScreen(listening)
    tagged(UploadAudioScreenTestTags.AUDIO_RECORDED).assertDoesNotExist()
  }

  @Test
  fun whileListeningTheDeleteAndStopButtonsAreDisplayed() {
    launchScreen(listening)
    tagged(AudioRecorderTestTags.DELETE_BUTTON).assertIsDisplayed()
    tagged(AudioRecorderTestTags.STOP_BUTTON).assertIsDisplayed()
  }

  @Test
  fun whileListeningThePlayButtonIsNotDisplayed() {
    launchScreen(listening)
    tagged(AudioRecorderTestTags.PLAY_BUTTON).assertDoesNotExist()
  }

  @Test
  fun clickingStopWhileListeningStopsListening() {
    launchScreen(listening)
    tagged(AudioRecorderTestTags.STOP_BUTTON).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.stopListening() }
  }

  @Test
  fun clickingDeleteWhileListeningDeletesTheAudio() {
    launchScreen(listening)
    tagged(AudioRecorderTestTags.DELETE_BUTTON).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.deleteRecording() }
  }

  @Test
  fun clickingDeleteOnceRecordedDeletesTheAudio() {
    launchScreen(recorded)
    tagged(AudioRecorderTestTags.DELETE_BUTTON).performScrollTo().performClick()
    verify(exactly = 1) { viewModel.deleteRecording() }
  }

  // ---------- transitions ----------

  @Test
  fun stoppingTheRecordingSwapsItForTheRecordedAudio() {
    launchScreen(recording)
    setState(recorded)
    tagged(UploadAudioScreenTestTags.AUDIO_RECORDED).assertIsDisplayed()
  }

  @Test
  fun deletingTheRecordedAudioBringsTheRecordButtonBack() {
    launchScreen(recorded)
    setState(UploadAudioUIState())
    tagged(UploadAudioScreenTestTags.RECORD_AUDIO).assertIsDisplayed()
  }

  // ---------- microphone error ----------

  private val microphoneError =
      UploadAudioUIState(
          common =
              CommonMediaUIState(
                  errorMsgRes = UploadAudioViewModelErrorMessage.MICROPHONE_NOT_ALLOWED.messageRes
              )
      )

  @Test
  fun aMicrophoneErrorIsShownInAPopupWithTheMicrophoneMessage() {
    launchScreen()
    setState(microphoneError)

    tagged(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()
    tagged(PopupDialogForErrorsTestTags.MESSAGE)
        .assertTextEquals(
            InstrumentationRegistry.getInstrumentation()
                .targetContext
                .getString(R.string.uploadAudioErrorMicrophoneNotAllowed)
        )
  }

  @Test
  fun closingTheMicrophoneErrorPopupClearsTheError() {
    launchScreen()
    setState(microphoneError)

    tagged(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
  }

  @Test
  fun noPopupIsShownWithoutError() {
    launchScreen()

    tagged(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
  }

  // ---------- cancel ----------

  @Test
  fun cancelGoesBackWhenNothingIsBeingSaved() {
    var goBackCount = 0
    launchScreen(goBack = { goBackCount++ })
    tagged(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, goBackCount)
  }

  @Test
  fun cancelWhileTheAudioIsBeingSavedStillGoesBack() {
    var goBackCount = 0
    launchScreen(
        UploadAudioUIState(common = CommonMediaUIState(isUploading = true)),
        goBack = { goBackCount++ },
    )
    tagged(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertEquals(1, goBackCount)
  }

  @Test
  fun cancelTellsTheViewModelToStopTheUpload() {
    launchScreen(UploadAudioUIState(common = CommonMediaUIState(isUploading = true)))
    tagged(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    verify(exactly = 1) { viewModel.cancel() }
  }

  // ---------- adding a person ----------

  @Test
  fun theAddPersonDialogShowsTheErrorOfEachNameAndSavesOnlyValidNames() {
    val open = AddPersonUIState(isAddPersonOpen = true)
    addPersonFlow.value = open
    launchScreen()
    tagged(AddPersonDialogTestTags.SAVE).assertIsNotEnabled()

    // an unfinished first name, once submitted, has an error and can't be saved
    setAddPersonState(open.copy(personFirstName = "Anne-", isAddPersonSubmitted = true))
    tagged(AddPersonDialogTestTags.FIRST_NAME).assert(hasError)
    tagged(AddPersonDialogTestTags.SAVE).assertIsNotEnabled()

    // a wrong last name and nickname each show the error under their own field
    setAddPersonState(
        open.copy(
            personFirstName = "Lea",
            personLastName = "Smith-",
            personNickname = "Nan-",
            isAddPersonSubmitted = true,
        )
    )
    tagged(AddPersonDialogTestTags.FIRST_NAME).assert(hasNoError)
    tagged(AddPersonDialogTestTags.SURNAME).assert(hasError)
    tagged(AddPersonDialogTestTags.NICKNAME).assert(hasError)
    composeTestRule.onAllNodes(hasText(nameFormatError)).assertCountEquals(2)
    tagged(AddPersonDialogTestTags.SAVE).assertIsNotEnabled()

    setAddPersonState(open.copy(personFirstName = "Lea"))
    tagged(AddPersonDialogTestTags.SAVE).assertIsEnabled().performClick()
    verify(exactly = 1) { addPersonViewModel.addPerson(any()) }
  }

  @Test
  fun aPersonAddedFromTheDialogIsSavedInTheCircleAndShownAsASelectedChip() {
    val circleRepo =
        object : CareCircleRepository {
          var circle = CareCircle(id = CIRCLE_ID, memberIds = listOf(USER_ID))

          override fun newId(): String = NEW_PERSON_ID

          override suspend fun getCircle(circleId: String): Result<CareCircle> =
              Result.success(circle)

          override suspend fun addPerson(circleId: String, person: Person): Result<Person> {
            val saved = person.copy(id = newId())
            circle = circle.copy(people = circle.people + (saved.id to saved))
            return Result.success(saved)
          }
        }
    // a real ViewModel on in-memory repositories, so the screen really adds the person
    val realViewModel =
        UploadAudioViewModel(
            mediaRepo = mockk(relaxed = true),
            authRepo = mockk { every { currentUser } returns AuthUser(USER_ID) },
            profileRepo =
                object : ProfileRepository by mockk(relaxed = true) {
                  override suspend fun getProfile(uid: String): Result<UserProfile?> =
                      Result.success(UserProfile(uid = uid, circleIds = listOf(CIRCLE_ID)))
                },
            circleRepo = circleRepo,
            activeCircleRepo =
                mockk {
                  every { activeCircleId(USER_ID, listOf(CIRCLE_ID)) } returns flowOf(CIRCLE_ID)
                },
            placeRepo = { _, _ -> Result.success(emptyList()) },
            recorder = mockk(relaxed = true),
            player = mockk(relaxed = true),
        )
    val realAddPersonViewModel = AddPersonViewModel(circleRepo = circleRepo)
    composeTestRule.setContent {
      UploadAudioScreen(
          viewModel = realViewModel,
          addPersonViewModel = realAddPersonViewModel,
          goBack = {},
      )
    }
    composeTestRule.waitUntil(WAIT_MILLIS) { realViewModel.careCircle.value?.id == CIRCLE_ID }

    tagged(DisplayWhoIsInvolvedTestTags.ADD_PERSON).performScrollTo().performClick()
    tagged(AddPersonDialogTestTags.FIRST_NAME).performTextInput("Anne")
    tagged(AddPersonDialogTestTags.SAVE).performClick()

    composeTestRule.waitUntil(WAIT_MILLIS) {
      realViewModel.uiState.value.common.shownIds.isNotEmpty()
    }
    val savedId = realViewModel.uiState.value.common.shownIds.single()
    assertEquals(NEW_PERSON_ID, savedId)
    assertEquals("Anne", circleRepo.circle.people[savedId]?.firstName)
    composeTestRule.onNode(hasText("Anne") and hasClickAction()).assertIsSelected()
  }

  // ---------- scrolling ----------

  @Test
  fun scrollingToTheLastElementOfTheFormDisplaysTheDatePicker() {
    // the date picker is the last element of the scrollable form
    launchScreen()
    tagged(UploadAudioScreenTestTags.SELECT_DATE).performScrollTo().assertIsDisplayed()
  }

  // ---------- preview ----------

  /**
   * A ViewModel owner whose `viewModel()` returns [mockedViewModel] for the audio screen, and a
   * stub [AddPersonViewModel] for the dialog, not the Firebase-backed ones.
   */
  private class FakeViewModelStoreOwner(private val mockedViewModel: ViewModel) :
      ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    private val addPersonViewModel = stubAddPersonViewModel()
    override val viewModelStore = ViewModelStore()
    override val defaultViewModelProviderFactory =
        object : ViewModelProvider.Factory {
          @Suppress("UNCHECKED_CAST")
          override fun <T : ViewModel> create(modelClass: Class<T>): T =
              (if (modelClass == AddPersonViewModel::class.java) addPersonViewModel
              else mockedViewModel)
                  as T
        }
  }

  // The preview calls UploadAudioScreen() with its default viewModel(), which would build the real
  // repositories: it receives the mocked ViewModel instead, so nothing touches the network.
  private fun launchPreview() {
    composeTestRule.setContent {
      CompositionLocalProvider(
          LocalViewModelStoreOwner provides FakeViewModelStoreOwner(viewModel)
      ) {
        UploadAudioScreenPreview()
      }
    }
  }

  @Test
  fun preview_showsTitle_andRecordButton_andUploadButton() {
    launchPreview()
    tagged(UploadAudioScreenTestTags.TITLE).assertIsDisplayed()
    tagged(UploadAudioScreenTestTags.RECORD_AUDIO).assertIsDisplayed()
    tagged(UploadAudioScreenTestTags.UPLOAD_BUTTON).assertIsDisplayed()
  }
}
