// Written by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.pictures

import android.content.ActivityNotFoundException
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.core.os.bundleOf
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel as defaultViewModel
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.github.se.amber.R
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.ui.caregiver.upload.media.CommonMediaUIState
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolvedTestTags
import com.github.se.amber.ui.caregiver.upload.media.MediaLocationUIState
import com.github.se.amber.ui.caregiver.upload.media.UploadMediaLocationTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import com.github.se.amber.ui.utils.UiText
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.time.Month
import junit.framework.Assert.assertNull
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Compose tests for [UploadPictureScreen]. */
class UploadPicturesTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var viewModel: UploadPictureViewModel
  private var uploadCallbackCount = 0
  private var goBackCallbackCount = 0

  private lateinit var uiStateFlow: MutableStateFlow<UploadPictureUIState>
  private lateinit var careCircleFlow: MutableStateFlow<CareCircle?>
  private lateinit var involvedOptionsFlow: MutableStateFlow<Map<String, UiText>>
  private lateinit var placeOptionsFlow: MutableStateFlow<Map<String, String>>

  @Before
  fun setUp() {
    uiStateFlow = MutableStateFlow(UploadPictureUIState())
    careCircleFlow = MutableStateFlow(null)
    involvedOptionsFlow = MutableStateFlow(emptyMap())
    placeOptionsFlow = MutableStateFlow(emptyMap())

    viewModel = mockk(relaxed = true)
    every { viewModel.uiState } returns uiStateFlow
    every { viewModel.careCircle } returns careCircleFlow
    every { viewModel.involvedOptions } returns involvedOptionsFlow
    every { viewModel.placeOptions } returns placeOptionsFlow

    uploadCallbackCount = 0
    goBackCallbackCount = 0
  }

  private fun launchScreen() {
    composeTestRule.setContent {
      UploadPictureScreen(
          viewModel = viewModel,
          onUpload = { uploadCallbackCount++ },
          goBack = { goBackCallbackCount++ },
      )
    }
  }

  private val CAPTURE_URI = "content://test/capture.jpg"

  /** Answers the camera without leaving the screen. */
  private inner class FakeResults : ActivityResultRegistry() {
    val launchedContracts = mutableListOf<ActivityResultContract<*, *>>()
    var pictureSaved = true
    var launchFailure: RuntimeException? = null
    var answersAtOnce = true
    var pendingRequest: Int? = null

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
      launchedContracts += contract
      launchFailure?.let { throw it }
      if (answersAtOnce) dispatchResult(requestCode, pictureSaved) else pendingRequest = requestCode
    }
  }

  @Composable
  private fun ScreenWithCamera(results: ActivityResultRegistry) {
    val owner = remember {
      object : ActivityResultRegistryOwner {
        override val activityResultRegistry = results
      }
    }
    CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
      UploadPictureScreen(viewModel = viewModel)
    }
  }

  private fun fillValidForm() {
    composeTestRule.runOnIdle {
      uiStateFlow.value =
          UploadPictureUIState(
              pictureFile = File("picture.jpg"),
              pictureWidth = 640,
              pictureHeight = 480,
              common =
                  CommonMediaUIState(
                      description = "Beach day",
                      date = MemoryDate(2000, Month.OCTOBER, 10),
                  ),
          )
    }
  }

  // ---------- camera ----------

  @Test
  fun cameraButtonStartsACaptureAndEachResultIsReportedForItsFile() {
    val requests = MutableSharedFlow<String>(extraBufferCapacity = 1)
    every { viewModel.cameraRequests } returns requests
    val results = FakeResults()
    composeTestRule.setContent { ScreenWithCamera(results) }
    fun openCamera(uri: String) {
      composeTestRule.runOnIdle { requests.tryEmit(uri) }
      composeTestRule.waitForIdle()
    }

    // no permission is asked for: nothing is launched until the camera itself is opened
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.TAKE_PICTURE)
        .performScrollTo()
        .performClick()
    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.onTakePicture() }
    assertTrue(results.launchedContracts.isEmpty())

    openCamera("content://test/saved.jpg")
    verify(exactly = 1) { viewModel.onPictureCaptured("content://test/saved.jpg") }

    results.pictureSaved = false
    openCamera("content://test/cancelled.jpg")
    verify(exactly = 1) { viewModel.onCaptureCancelled("content://test/cancelled.jpg") }

    results.launchFailure = ActivityNotFoundException()
    openCamera("content://test/no_app.jpg")
    verify(exactly = 1) { viewModel.onCameraUnavailable("content://test/no_app.jpg") }

    results.launchFailure = SecurityException("Camera permission not granted")
    openCamera("content://test/refused.jpg")
    verify(exactly = 1) { viewModel.onCameraUnavailable("content://test/refused.jpg") }
  }

  @Test
  fun theCameraResultReachesTheRightFileAfterTheActivityIsRecreated() {
    val requests = MutableSharedFlow<String>(extraBufferCapacity = 1)
    every { viewModel.cameraRequests } returns requests
    val results = FakeResults().apply { answersAtOnce = false }
    val restoration = StateRestorationTester(composeTestRule)
    restoration.setContent { ScreenWithCamera(results) }
    composeTestRule.runOnIdle { requests.tryEmit(CAPTURE_URI) }
    composeTestRule.waitForIdle()

    restoration.emulateSavedInstanceStateRestore()
    composeTestRule.runOnIdle { results.dispatchResult(results.pendingRequest!!, true) }

    composeTestRule.waitForIdle()
    verify(exactly = 1) { viewModel.onPictureCaptured(CAPTURE_URI) }
  }

  @Test
  fun theDefaultViewModelRestoresItsSavedForm() {
    val savedForm =
        SavedStateHandle().apply {
          saveForm(UploadPictureUIState(common = CommonMediaUIState(description = "At the lake")))
        }
    lateinit var restored: UploadPictureViewModel
    composeTestRule.setContent {
      val owner = checkNotNull(LocalViewModelStoreOwner.current)
      // what Android hands the factory when it restores the screen
      val extras =
          MutableCreationExtras(
                  (owner as HasDefaultViewModelProviderFactory).defaultViewModelCreationExtras
              )
              .apply {
                set(
                    DEFAULT_ARGS_KEY,
                    bundleOf(*savedForm.keys().map { it to savedForm.get<Any>(it) }.toTypedArray()),
                )
              }
      restored = defaultViewModel(factory = UploadPictureViewModel.Factory, extras = extras)
    }

    composeTestRule.runOnIdle {
      assertEquals("At the lake", restored.uiState.value.common.description)
    }
  }

  // ---------- initial screen ----------

  @Test
  fun initialScreenShowsEveryOptionWithNothingPicked() {
    launchScreen()
    composeTestRule.onNodeWithTag(UploadPictureScreenTestTags.TITLE).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.TAKE_PICTURE)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.SELECT_PICTURE)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadPictureScreenTestTags.PICTURE_SELECTED).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.SELECT_PERSON_INVOLVED)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .performScrollTo()
        .assertIsDisplayed()
    chips.assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.SECTION)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SAVED_PLACE).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.UPLOAD_BUTTON)
        .assertIsDisplayed()
        .assertIsNotEnabled()
  }

  // ---------- picture and upload button ----------

  @Test
  fun uploadIsEnabledOnlyOnceThePictureAndDescriptionAreSet() {
    launchScreen()
    val uploadButton = composeTestRule.onNodeWithTag(UploadPictureScreenTestTags.UPLOAD_BUTTON)

    composeTestRule.runOnIdle {
      uiStateFlow.value =
          UploadPictureUIState(common = CommonMediaUIState(description = "Beach day"))
    }
    uploadButton.assertIsNotEnabled()

    composeTestRule.runOnIdle {
      uiStateFlow.value =
          UploadPictureUIState(
              pictureFile = File("picture.jpg"),
              pictureWidth = 640,
              pictureHeight = 480,
          )
    }
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.PICTURE_SELECTED)
        .performScrollTo()
        .assertIsDisplayed()
    uploadButton.assertIsNotEnabled()

    fillValidForm()
    uploadButton.assertIsEnabled()
  }

  // ---------- who is involved ----------

  private val chips
    get() =
        composeTestRule.onAllNodes(
            SemanticsMatcher("person chip") { node ->
              node.config
                  .getOrNull(SemanticsProperties.TestTag)
                  ?.startsWith(DisplayWhoIsInvolvedTestTags.personInvolved("")) == true
            }
        )

  /** Makes the mocked ViewModel tag or untag a person like the real one does. */
  private fun toggleShownIdsForReal() {
    every { viewModel.toggleShownId(any()) } answers
        {
          val id = firstArg<String>()
          uiStateFlow.value =
              uiStateFlow.value.let { state ->
                val shownIds =
                    if (id in state.common.shownIds) state.common.shownIds - id
                    else state.common.shownIds + id
                state.withCommon(state.common.copy(shownIds = shownIds))
              }
        }
  }

  @Test
  fun chipsShowEachPersonByNameAndToggleOnlyThatPerson() {
    toggleShownIdsForReal()
    launchScreen()
    composeTestRule.runOnIdle {
      involvedOptionsFlow.value =
          mapOf("uid123" to UiText.Dynamic("Marie"), "p1" to UiText.Dynamic("Anne"))
    }
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .assertDoesNotExist()
    chips.assertCountEquals(2)
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("uid123"))
        .assertIsNotSelected()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("p1"))
        .assertIsNotSelected()
    composeTestRule.onNodeWithText("Marie").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithText("uid123").assertDoesNotExist()

    composeTestRule.onNodeWithText("Anne").performScrollTo().assertIsDisplayed().performClick()
    composeTestRule.onNodeWithText("Anne").assertIsSelected()
    composeTestRule.onNodeWithText("Marie").assertIsNotSelected()
    composeTestRule.runOnIdle { assertTrue("p1" in viewModel.uiState.value.common.shownIds) }
    verify(exactly = 0) { viewModel.toggleShownId("uid123") }

    composeTestRule.onNodeWithText("Anne").performClick()
    composeTestRule.onNodeWithText("Anne").assertIsNotSelected()
    composeTestRule.runOnIdle { assertTrue(viewModel.uiState.value.common.shownIds.isEmpty()) }
  }

  // ---------- location ----------

  private val searchField =
      hasSetTextAction() and hasAnyAncestor(hasTestTag(UploadMediaLocationTestTags.SEARCH_FIELD))

  private val lausanne = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Lausanne, Switzerland")

  private fun setLocation(location: MediaLocationUIState) {
    composeTestRule.runOnIdle {
      uiStateFlow.value = UploadPictureUIState(common = CommonMediaUIState(location = location))
    }
  }

  @Test
  fun savedPlacesAreShownAsChipsThatCanBePicked() {
    launchScreen()
    every { viewModel.selectPlace(any<String>()) } answers
        {
          uiStateFlow.value =
              uiStateFlow.value.let { state ->
                state.withCommon(
                    state.common.copy(
                        location = state.common.location.copy(selectedPlaceId = firstArg())
                    )
                )
              }
        }
    composeTestRule.runOnIdle {
      placeOptionsFlow.value = mapOf("home" to "Home", "doctor" to "Dr. Martin")
    }
    val chips = composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SAVED_PLACE)
    chips.assertCountEquals(2)

    chips[0].performScrollTo().assertIsNotSelected().performClick()

    verify { viewModel.selectPlace("home") }
    chips[0].assertIsSelected()
    chips[1].assertIsNotSelected()
  }

  /** How long tapping outside has to close the place list, retries included. */
  private val LIST_CLOSE_TIMEOUT_MS = 5_000L

  /** How long one tap outside gets to close the place list before tapping again. */
  private val LIST_CLOSE_RETRY_MS = 1_000L

  /** Taps the middle of [node] like a finger would, so a popup over the screen sees the tap. */
  private fun tapOnScreen(node: SemanticsNodeInteraction) {
    val semantics = node.fetchSemanticsNode()
    val middle =
        semantics.positionOnScreen + Offset(semantics.size.width / 2f, semantics.size.height / 2f)
    UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        .click(middle.x.roundToInt(), middle.y.roundToInt())
    composeTestRule.waitForIdle()
  }

  private fun isPlaceListOpen() =
      composeTestRule
          .onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST)
          .fetchSemanticsNodes()
          .isNotEmpty()

  /**
   * Taps [node] until the place list closes. On a slow emulator a tap sent while the list's popup
   * window is still being set up never reaches it, so a lost tap is sent again. The list must still
   * close within [LIST_CLOSE_TIMEOUT_MS].
   */
  private fun tapOutsideUntilThePlaceListCloses(node: SemanticsNodeInteraction) {
    var timeLeft = LIST_CLOSE_TIMEOUT_MS
    while (timeLeft > 0 && isPlaceListOpen()) {
      tapOnScreen(node)
      runCatching { composeTestRule.waitUntil(LIST_CLOSE_RETRY_MS) { !isPlaceListOpen() } }
      timeLeft -= LIST_CLOSE_RETRY_MS
    }
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST).assertDoesNotExist()
  }

  @Test
  fun searchingAPlaceShowsItsProgressAndSuggestionsToPickOrClose() {
    launchScreen()
    composeTestRule.onNode(searchField).performScrollTo().performTextInput("Lausanne")
    verify { viewModel.setPlaceQuery("Lausanne") }

    setLocation(MediaLocationUIState(query = "Lau", isSearching = true))
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.SEARCHING)
        .performScrollTo()
        .assertIsDisplayed()

    setLocation(MediaLocationUIState(query = "Grandma's house"))
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT)
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SEARCHING).assertDoesNotExist()

    setLocation(MediaLocationUIState(query = "Lau", suggestions = listOf(lausanne)))
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION).assertIsDisplayed()

    // tapping outside the list closes it, and typing more opens it again
    tapOutsideUntilThePlaceListCloses(
        composeTestRule.onNodeWithTag(UploadPictureScreenTestTags.TITLE)
    )
    setLocation(MediaLocationUIState(query = "Laus", suggestions = listOf(lausanne)))
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION)
        .assertIsDisplayed()
        .performClick()
    verify { viewModel.selectPlace(lausanne) }

    setLocation(
        MediaLocationUIState(
            query = lausanne.placeName!!,
            suggestions = listOf(lausanne),
            pickedPlace = lausanne,
        )
    )
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT).assertDoesNotExist()
  }

  // ---------- error popup ----------

  @Test
  fun closingTheErrorPopupClearsTheError() {
    // Make the mocked ViewModel clear the error like the real one does
    every { viewModel.clearErrorMsg() } answers
        {
          uiStateFlow.value =
              uiStateFlow.value.let { state ->
                state.withCommon(state.common.copy(errorMsgRes = null))
              }
        }
    launchScreen()

    composeTestRule.runOnIdle {
      uiStateFlow.value =
          UploadPictureUIState(
              common = CommonMediaUIState(errorMsgRes = R.string.uploadPictureDescriptionEmpty)
          )
    }
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertIsDisplayed()

    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DISMISS).performClick()

    verify(exactly = 1) { viewModel.clearErrorMsg() }
    composeTestRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()
    composeTestRule.runOnIdle { assertNull(viewModel.uiState.value.common.errorMsgRes) }
  }
}
