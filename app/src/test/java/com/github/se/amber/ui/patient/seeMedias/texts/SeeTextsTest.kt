// Written by Yuhan YANG, with assistance from Cursor.

package com.github.se.amber.ui.patient.seeMedias.texts

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MediaRepository
import com.github.se.amber.model.media.MediaRepositoryProvider
import com.github.se.amber.model.media.MemoryDate
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.media.MediaCardTestTags
import com.github.se.amber.ui.media.MediaCardViewModel
import com.github.se.amber.ui.media.UnconfinedMainDispatcherRule
import com.github.se.amber.ui.media.clickRelatedPerson
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.Tab
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.patient.seeMedias.medias.SeeGeneralMediasUIState
import com.github.se.amber.ui.theme.AmberAppTheme
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import java.time.Month
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Compose tests for the basic [SeeTextsScreen] (navigation + full body, no Show more). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SeeTextsScreenTest {
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  @get:Rule val mainDispatcherRule = UnconfinedMainDispatcherRule()
  @get:Rule val composeTestRule = createComposeRule()

  private val mediaRepository = mockk<MediaRepository>()
  private val circleRepository = mockk<CareCircleRepository>()
  private val activeCircleRepository = mockk<ActiveCircleRepository>()
  private val profileRepository = mockk<ProfileRepository>()

  private val profile =
      UserProfile(
          uid = "patient",
          role = Role.PATIENT,
          person = Person(),
          circleIds = listOf("circle1"),
      )

  private val screenOwner =
      object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory =
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T =
                  when {
                    modelClass.isAssignableFrom(SeeTextsViewModel::class.java) ->
                        SeeTextsViewModel(mediaRepository, circleRepository, profileRepository) as T
                    modelClass.isAssignableFrom(MediaCardViewModel::class.java) ->
                        MediaCardViewModel(
                            profileRepository,
                            circleRepository,
                            activeCircleRepository,
                        )
                            as T
                    else -> error("Unexpected ViewModel: ${modelClass.name}")
                  }
            }
      }

  @Before
  fun setUp() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.success(profile)
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf("circle1")
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(CareCircle(id = "circle1"))
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flowOf(emptyList())
    coEvery { profileRepository.getProfile(any()) } returns Result.success(profile)
  }

  private fun setContent(
      onBackClick: () -> Unit = {},
      onTabSelected: (Tab) -> Unit = {},
      onPersonClick: (String) -> Unit = {},
  ): SeeTextsViewModel {
    val viewModel = SeeTextsViewModel(mediaRepository, circleRepository, profileRepository)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides screenOwner) {
        AmberAppTheme(dynamicColor = false) {
          SeeTextsScreen(
              textViewModel = viewModel,
              onBackClick = onBackClick,
              onTabSelected = onTabSelected,
              onPersonClick = onPersonClick,
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    return viewModel
  }

  @Test
  fun loadingState_hidesEmptyAndError() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns flow { awaitCancellation() }
    val viewModel = setContent()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Loading)
    composeTestRule.onNodeWithTag(SeeTextsTestTags.ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(SeeTextsTestTags.NO_TEXTS).assertDoesNotExist()
  }

  @Test
  fun emptyState_showsThereAreNoStoriesYet() {
    setContent()
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.NO_TEXTS)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.seeTextsEmpty))
  }

  @Test
  fun blockingError_showsRetry() {
    coEvery { profileRepository.getCurrentProfile() } returns Result.failure(Exception("boom"))
    setContent()
    composeTestRule.onNodeWithTag(SeeTextsTestTags.ERROR).assertIsDisplayed()
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsDisplayed()
  }

  @Test
  fun contentState_showsTitleBodyDatePlaceAndCard() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(
            listOf(
                MediaItem.Text(
                    id = "1",
                    title = "Market day",
                    text = "We bought fruit.",
                    date = MemoryDate(year = 2020, month = Month.FEBRUARY, day = 1),
                    location = GeoLocation(lat = 46.5, lng = 6.6, placeName = "Lausanne"),
                    shownIds = listOf("p1"),
                ),
            ),
        )
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(
            CareCircle(
                id = "circle1",
                people = mapOf("p1" to Person(id = "p1", firstName = "Eva")),
            ),
        )
    val viewModel = setContent()
    assertTrue(viewModel.uiState.value is SeeGeneralMediasUIState.Content)
    composeTestRule.onNodeWithTag(SeeTextsTestTags.storyTitle("1")).assertTextEquals("Market day")
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyBody("1"))
        .assertTextEquals("We bought fruit.")
    composeTestRule.onNodeWithTag(SeeTextsTestTags.textCard("1")).assertExists()
    composeTestRule.onNodeWithTag(MediaCardTestTags.date("1")).assertExists()
    composeTestRule.onNodeWithTag(MediaCardTestTags.location("1")).assertExists()
    composeTestRule.onNodeWithTag(SeeTextsTestTags.NO_TEXTS).assertDoesNotExist()
  }

  @Test
  fun navigationCallbacks_andRelatedPerson_work() {
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(
            CareCircle(
                id = "circle1",
                people = mapOf("p1" to Person(id = "p1", firstName = "Eva")),
            ),
        )
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(MediaItem.Text(id = "1", text = "Hi", shownIds = listOf("p1"))))

    var back = false
    var selected: Tab? = null
    var personId: String? = null
    setContent(
        onBackClick = { back = true },
        onTabSelected = { selected = it },
        onPersonClick = { personId = it },
    )

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    assertTrue(back)
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()
    assertEquals(PatientTab.Home, selected)
    composeTestRule.clickRelatedPerson("1")
    assertEquals("p1", personId)
  }

  @Test
  @Config(qualifiers = "fr")
  fun screenIsShownInFrench() {
    setContent()
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.TITLE)
        .assertTextEquals(string(R.string.seeTextsTitle))
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.NO_TEXTS)
        .assertTextEquals(string(R.string.seeTextsEmpty))
  }

  @Test
  fun storyWithoutTitle_showsBodyOnly() {
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(MediaItem.Text(id = "bare", text = "Just the body.")))
    setContent()
    composeTestRule.onNodeWithTag(SeeTextsTestTags.storyTitle("bare")).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyBody("bare"))
        .assertTextEquals("Just the body.")
  }

  @Test
  fun displayTextStory_withTitle_showsExactTitleAndBody() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayTextStory(
            text =
                MediaItem.Text(
                    id = "titled",
                    title = "Sunday walk",
                    text = "We went to the park.",
                ),
        )
      }
    }

    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyTitle("titled"))
        .assertIsDisplayed()
        .assertTextEquals("Sunday walk")
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyBody("titled"))
        .assertIsDisplayed()
        .assertTextEquals("We went to the park.")
  }

  @Test
  fun displayTextStory_blankAndWhitespaceTitles_hideTitleKeepBody() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayTextStory(text = MediaItem.Text(id = "empty", title = "", text = "Just the body."))
        DisplayTextStory(
            text =
                MediaItem.Text(
                    id = "spaces",
                    title = "   ",
                    text = "Whitespace title should hide.",
                ),
        )
      }
    }

    composeTestRule.onAllNodesWithTag(SeeTextsTestTags.storyTitle("empty")).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(SeeTextsTestTags.storyTitle("spaces")).assertCountEquals(0)
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyBody("empty"))
        .assertIsDisplayed()
        .assertTextEquals("Just the body.")
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyBody("spaces"))
        .assertIsDisplayed()
        .assertTextEquals("Whitespace title should hide.")
  }

  @Test
  fun displayTextStory_modifier_isAppliedToTheRoot() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayTextStory(
            text = MediaItem.Text(id = "mod", title = "Tagged", text = "Root modifier."),
            modifier = Modifier.fillMaxWidth().testTag("see_texts_story_root"),
        )
      }
    }

    composeTestRule.onNodeWithTag("see_texts_story_root").assertIsDisplayed()
    composeTestRule.onNodeWithTag(SeeTextsTestTags.storyTitle("mod")).assertTextEquals("Tagged")
    composeTestRule
        .onNodeWithTag(SeeTextsTestTags.storyBody("mod"))
        .assertTextEquals("Root modifier.")
  }

  @Test
  fun screen_withDefaultCallbacks_stillRendersAndAcceptsClicks() {
    // Covers the empty default lambdas (onBack / onTab / onPerson) like SeePicturesTest.
    coEvery { circleRepository.getCircle("circle1") } returns
        Result.success(
            CareCircle(
                id = "circle1",
                people = mapOf("p1" to Person(id = "p1", firstName = "Eva")),
            ),
        )
    coEvery { mediaRepository.observeApprovedMedia("circle1") } returns
        flowOf(listOf(MediaItem.Text(id = "1", text = "Hi", shownIds = listOf("p1"))))

    val viewModel = SeeTextsViewModel(mediaRepository, circleRepository, profileRepository)
    composeTestRule.setContent {
      CompositionLocalProvider(LocalViewModelStoreOwner provides screenOwner) {
        AmberAppTheme(dynamicColor = false) { SeeTextsScreen(textViewModel = viewModel) }
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(SeeTextsTestTags.TITLE).assertIsDisplayed()
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule
        .onNodeWithTag(BottomNavigationMenuTestTags.tabTag(PatientTab.Home))
        .performClick()
    composeTestRule.clickRelatedPerson("1")
    composeTestRule.onNodeWithTag(SeeTextsTestTags.storyBody("1")).assertIsDisplayed()
  }

  @Test
  fun screenPreview_usesDefaultViewModelAndShowsEmptyState() {
    // Preview + screen default viewModel() path (production wiring), with providers stubbed.
    mockkObject(
        MediaRepositoryProvider,
        CareCircleRepositoryProvider.default,
        ProfileRepositoryProvider.default,
    )
    try {
      every { MediaRepositoryProvider.repository } returns mediaRepository
      every { CareCircleRepositoryProvider.default.repository } returns circleRepository
      every { ProfileRepositoryProvider.default.repository } returns profileRepository

      val previewOwner =
          object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
            override val viewModelStore = ViewModelStore()
            override val defaultViewModelProviderFactory =
                object : ViewModelProvider.Factory {
                  @Suppress("UNCHECKED_CAST")
                  override fun <T : ViewModel> create(modelClass: Class<T>): T =
                      when {
                        modelClass.isAssignableFrom(SeeTextsViewModel::class.java) ->
                            SeeTextsViewModel() as T
                        modelClass.isAssignableFrom(MediaCardViewModel::class.java) ->
                            MediaCardViewModel(
                                profileRepository,
                                circleRepository,
                                activeCircleRepository,
                            )
                                as T
                        else -> error("Unexpected ViewModel: ${modelClass.name}")
                      }
                }
          }

      composeTestRule.setContent {
        CompositionLocalProvider(LocalViewModelStoreOwner provides previewOwner) {
          SeeTextsScreenPreview()
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule
          .onNodeWithTag(SeeTextsTestTags.NO_TEXTS)
          .assertIsDisplayed()
          .assertTextEquals(string(R.string.seeTextsEmpty))
    } finally {
      unmockkObject(
          MediaRepositoryProvider,
          CareCircleRepositoryProvider.default,
          ProfileRepositoryProvider.default,
      )
    }
  }
}
