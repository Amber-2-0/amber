// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver.upload.media

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import com.github.se.amber.R
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.ui.caregiver.DisplayTextFieldTestTags
import com.github.se.amber.ui.theme.MIN_PLACE_QUERY_LENGTH
import com.github.se.amber.ui.theme.PLACE_LIST_MAX_HEIGHT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric tests for the "Location - optional" helpers of the upload screens, rendered on their
 * own: the screen tests cover them through the ViewModel, these cover what the helpers show for
 * each search state and with any list of suggestions.
 */
@RunWith(RobolectricTestRunner::class)
class UploadMediaLocationTest {

  @get:Rule val composeTestRule = createComposeRule()

  /** Text of [id] in the current test language, with [args] for its placeholders. */
  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  @Test
  @Config(qualifiers = "fr")
  fun fieldLabelAndHintsAreShownInFrench() {
    composeTestRule.setContent { DisplayLocation(state = MediaLocationUIState(query = "La")) }

    composeTestRule.onNodeWithText("Saisir une adresse").assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.TOO_SHORT)
        .assert(
            hasOnlyText(
                "Saisissez au moins $MIN_PLACE_QUERY_LENGTH lettres pour rechercher, ou videz le champ."
            )
        )
  }

  private val lausanne = GeoLocation(lat = 46.52, lng = 6.63, placeName = "Lausanne, Switzerland")
  private val unnamed = GeoLocation(lat = 45.0, lng = -73.0, placeName = null)

  private val searchField =
      hasSetTextAction() and hasAnyAncestor(hasTestTag(UploadMediaLocationTestTags.SEARCH_FIELD))

  /** The hint shown when the typed place is too short to search, in the current test language. */
  private fun tooShortHint(): String =
      ApplicationProvider.getApplicationContext<Context>()
          .resources
          .getQuantityString(
              R.plurals.locationQueryTooShort,
              MIN_PLACE_QUERY_LENGTH,
              MIN_PLACE_QUERY_LENGTH,
          )

  /**
   * Taps just outside the floating list, the way a finger elsewhere on the screen would reach its
   * popup window.
   */
  private fun tapOutsideList() {
    val listRoot =
        composeTestRule
            .onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST)
            .fetchSemanticsNode()
            .root as ViewRootForTest
    composeTestRule.runOnIdle {
      val popupWindow = listRoot.view.parent as View
      val time = SystemClock.uptimeMillis()
      for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
        val tap = MotionEvent.obtain(time, time, action, OUTSIDE_THE_LIST, OUTSIDE_THE_LIST, 0)
        popupWindow.dispatchTouchEvent(tap)
        tap.recycle()
      }
    }
  }

  private fun hasEditableText(text: String) =
      SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))

  private fun hasOnlyText(text: String) =
      SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString(text)))

  @Test
  fun withDefaultsOnlyTheTitleAndTheSearchFieldAreShown() {
    composeTestRule.setContent { DisplayLocation() }

    composeTestRule.onNodeWithText(string(R.string.locationTitle)).assertIsDisplayed()
    composeTestRule.onNode(searchField).assertIsDisplayed()
    composeTestRule.onNodeWithText("Enter an address").assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST).assertDoesNotExist()
    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SAVED_PLACE).assertCountEquals(0)
    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION).assertCountEquals(0)
  }

  @Test
  fun emptyFieldTappedSaysHowManyLettersToType() {
    composeTestRule.setContent { DisplayLocation() }

    composeTestRule.onNode(searchField).performClick()

    composeTestRule
        .onNode(searchField)
        .assert(hasText("City or street, at least $MIN_PLACE_QUERY_LENGTH letters"))
  }

  @Test
  fun withDefaultCallbacksTappingAndTypingChangeNothing() {
    composeTestRule.setContent {
      DisplayLocation(
          savedPlaceNamesById = mapOf("home" to "Home"),
          state = MediaLocationUIState(query = "Lau", suggestions = listOf(lausanne)),
      )
    }

    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SAVED_PLACE).performClick()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION).performClick()
    composeTestRule.onNode(searchField).performTextInput("x")

    // the state is hoisted: without callbacks, nothing gets picked or typed
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SAVED_PLACE).assertIsNotSelected()
    composeTestRule.onNode(searchField).assert(hasEditableText("Lau"))
    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION).assertCountEquals(1)
  }

  @Test
  fun eachSuggestionIsShownAndPickedWithItsOwnPlace() {
    val picked = mutableListOf<GeoLocation>()
    composeTestRule.setContent {
      DisplayLocation(
          state = MediaLocationUIState(query = "Lau", suggestions = listOf(lausanne, unnamed)),
          onSuggestionClick = { picked += it },
      )
    }

    val suggestions = composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION)
    suggestions.assertCountEquals(2)
    suggestions[0].assert(hasOnlyText(lausanne.placeName.orEmpty()))
    suggestions[1].assert(hasOnlyText(unnamed.placeName.orEmpty()))
    suggestions[1].performClick()
    suggestions[0].performClick()

    assertEquals(listOf(unnamed, lausanne), picked)
  }

  @Test
  fun eachSearchStateShowsOnlyItsOwnHint() {
    var state by mutableStateOf(MediaLocationUIState(query = "Grandma's house"))
    var retries = 0
    composeTestRule.setContent { DisplayLocation(state = state, onRetrySearch = { retries++ }) }

    // a place typed but not found says how to unblock the upload
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT)
        .assertIsDisplayed()
        .assert(hasOnlyText(string(R.string.locationNoPlaceFound)))
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SEARCH_FAILED).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.RETRY_SEARCH).assertDoesNotExist()

    // a failed search is not shown as no places found
    composeTestRule.runOnIdle {
      state = MediaLocationUIState(query = "Lausanne", searchFailed = true)
    }
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.SEARCH_FAILED)
        .assertIsDisplayed()
        .assert(hasOnlyText(string(R.string.locationSearchFailed)))
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT).assertDoesNotExist()
    // ...and it can be searched again from there
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.RETRY_SEARCH).performClick()
    assertEquals(1, retries)

    // a place too short to search says how many letters are needed
    composeTestRule.runOnIdle { state = MediaLocationUIState(query = "La") }
    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.TOO_SHORT)
        .assertIsDisplayed()
        .assert(hasOnlyText(tooShortHint()))
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT).assertDoesNotExist()

    // a search still running only shows searching
    composeTestRule.runOnIdle {
      state = MediaLocationUIState(query = "Lau", isSearching = true, searchFailed = true)
    }
    composeTestRule.onNodeWithText(string(R.string.locationSearching)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SEARCH_FAILED).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.RETRY_SEARCH).assertDoesNotExist()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT).assertDoesNotExist()
  }

  @Test
  fun pressingEnterInTheSearchFieldDoesNotAddANewLine() {
    var query by mutableStateOf("Lausanne")
    composeTestRule.setContent {
      DisplayLocation(state = MediaLocationUIState(query = query), onQueryChange = { query = it })
    }

    composeTestRule.onNode(searchField).performClick().performKeyInput { pressKey(Key.Enter) }

    composeTestRule.runOnIdle { assertEquals("Lausanne", query) }
  }

  @Test
  fun standaloneHelpersShowTheirTextOrAnEmptyOneByDefault() {
    composeTestRule.setContent {
      Column {
        DisplayPlaceSuggestion() // default place: no name
        DisplayLocationHint(text = "Searching…", tag = HINT_TAG)
        DisplayLocationHint()
      }
    }

    composeTestRule
        .onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION)
        .assertIsDisplayed()
        .assert(hasOnlyText(""))
        .performClick() // the default callback does nothing
        .assert(hasOnlyText(""))
    composeTestRule.onNodeWithTag(HINT_TAG).assertIsDisplayed().assert(hasOnlyText("Searching…"))
    composeTestRule.onNodeWithTag("").assert(hasOnlyText(""))
  }

  @Test
  fun suggestionsGoAwayOnceAPlaceIsPicked() {
    var state by mutableStateOf(MediaLocationUIState(query = "Lau", suggestions = listOf(lausanne)))
    composeTestRule.setContent { DisplayLocation(state = state) }
    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION).assertCountEquals(1)

    composeTestRule.runOnIdle { state = state.copy(pickedPlace = lausanne) }

    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION).assertCountEquals(0)
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.NO_RESULT).assertDoesNotExist()
  }

  @Test
  fun placesFoundFloatAboveTheFieldWithoutPushingTheFormDown() {
    var state by mutableStateOf(MediaLocationUIState())
    composeTestRule.setContent {
      Column {
        // Room above the field for the list
        Spacer(Modifier.height(ROOM_ABOVE_FIELD))
        DisplayLocation(state = state)
        Text(BELOW_TEXT, modifier = Modifier.testTag(BELOW_TAG))
      }
    }
    val belowTop = composeTestRule.onNodeWithTag(BELOW_TAG).getUnclippedBoundsInRoot().top

    composeTestRule.runOnIdle {
      state = MediaLocationUIState(query = "Lau", suggestions = listOf(lausanne, unnamed))
    }

    val list = composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST)
    list.assert(hasAnyAncestor(isPopup()))
    composeTestRule.onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION).assertCountEquals(2)
    assertEquals(belowTop, composeTestRule.onNodeWithTag(BELOW_TAG).getUnclippedBoundsInRoot().top)
    // The list ends where the field starts, so the keyboard under the field can't hide it
    val listBottom = list.fetchSemanticsNode().let { it.positionOnScreen.y + it.size.height }
    assertEquals(fieldBlockTop(), listBottom)
  }

  @Test
  fun placesFoundOpenUnderTheFieldWhenThereIsNoRoomAbove() {
    composeTestRule.setContent {
      DisplayLocation(state = MediaLocationUIState(query = "Lau", suggestions = listOf(lausanne)))
    }

    // The field block ends with the always-visible char counter
    val fieldBottom =
        composeTestRule
            .onNodeWithTag(DisplayTextFieldTestTags.CHAR_COUNTER)
            .fetchSemanticsNode()
            .let { it.positionOnScreen.y + it.size.height }
    assertEquals(
        fieldBottom,
        composeTestRule
            .onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST)
            .fetchSemanticsNode()
            .positionOnScreen
            .y,
    )
  }

  @Test
  fun aLongListOfPlacesStaysAboveTheFieldAndScrollsToTheLastPlace() {
    val places =
        List(MANY_PLACES) { GeoLocation(lat = it.toDouble(), lng = 6.63, placeName = "Place $it") }
    val picked = mutableListOf<GeoLocation>()
    composeTestRule.setContent {
      Column {
        Spacer(Modifier.height(ROOM_ABOVE_FIELD))
        DisplayLocation(
            state = MediaLocationUIState(query = "Pla", suggestions = places),
            onSuggestionClick = { picked += it },
        )
      }
    }

    val list = composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION_LIST)
    assertTrue(list.getUnclippedBoundsInRoot().height <= PLACE_LIST_MAX_HEIGHT)
    // Capped, the list still fits above the field
    val listBottom = list.fetchSemanticsNode().let { it.positionOnScreen.y + it.size.height }
    assertEquals(fieldBlockTop(), listBottom)

    composeTestRule
        .onAllNodesWithTag(UploadMediaLocationTestTags.SUGGESTION)[MANY_PLACES - 1]
        .performScrollTo()
        .assertIsDisplayed()
        .performClick()

    assertEquals(listOf(places.last()), picked)
  }

  /** The top of the search field, with its label, on the screen. */
  private fun fieldBlockTop(): Float =
      composeTestRule
          .onNodeWithTag(UploadMediaLocationTestTags.SEARCH_FIELD)
          .fetchSemanticsNode()
          .positionOnScreen
          .y

  @Test
  fun listClosedByBackOrATapSaysWhyAndReopensOnNewTextOrFieldTap() {
    var query by mutableStateOf("Lau")
    composeTestRule.setContent {
      DisplayLocation(
          state = MediaLocationUIState(query = query, suggestions = listOf(lausanne)),
          onQueryChange = { query = it },
      )
    }
    val list = UploadMediaLocationTestTags.SUGGESTION_LIST
    val error = DisplayTextFieldTestTags.ERROR_MESSAGE

    Espresso.pressBack()
    composeTestRule.onNodeWithTag(list).assertDoesNotExist()
    // the place isn't picked yet, so the field says why the upload is blocked, under the field
    composeTestRule
        .onNodeWithTag(error)
        .assertIsDisplayed()
        .assert(hasOnlyText(string(R.string.uploadMediaErrorPickPlace)))
    assertTrue(
        composeTestRule.onNodeWithTag(error).getUnclippedBoundsInRoot().top >=
            composeTestRule.onNode(searchField).getUnclippedBoundsInRoot().bottom
    )

    // any new text opens it again, even back to the text it was closed for
    composeTestRule.onNode(searchField).performTextReplacement("La")
    composeTestRule.onNodeWithTag(list).assertIsDisplayed()
    composeTestRule.onNodeWithTag(error).assertDoesNotExist()
    composeTestRule.onNode(searchField).performTextReplacement("Lau")
    composeTestRule.onNodeWithTag(list).assertIsDisplayed()

    // tapping the field closes it and opens it again, without changing the text
    composeTestRule.onNode(searchField).performClick()
    composeTestRule.onNodeWithTag(list).assertDoesNotExist()
    // a second tap right away would be a double tap, which selects the text instead
    composeTestRule.mainClock.advanceTimeBy(ViewConfiguration.getDoubleTapTimeout().toLong())
    composeTestRule.onNode(searchField).performClick()
    composeTestRule.onNodeWithTag(list).assertIsDisplayed()
    composeTestRule.onNode(searchField).assert(hasEditableText("Lau"))

    // tapping anywhere outside the list closes it too
    tapOutsideList()
    composeTestRule.onNodeWithTag(list).assertDoesNotExist()
    composeTestRule.onNodeWithTag(error).assertIsDisplayed()
  }

  @Test
  fun closedFieldSaysWhyExceptWhileSearchingAndAFinishedSearchReopensTheList() {
    var state by mutableStateOf(MediaLocationUIState(query = "Grandma's house"))
    composeTestRule.setContent { DisplayLocation(state = state) }
    val list = UploadMediaLocationTestTags.SUGGESTION_LIST
    // looked up each time: the message is a new node after it was gone
    fun error() = composeTestRule.onNodeWithTag(DisplayTextFieldTestTags.ERROR_MESSAGE)

    Espresso.pressBack()
    error().assert(hasOnlyText(string(R.string.locationNoPlaceFound)))

    composeTestRule.runOnIdle { state = state.copy(searchFailed = true) }
    error().assert(hasOnlyText(string(R.string.locationSearchFailed)))

    // a search still running isn't something to act on yet
    composeTestRule.runOnIdle { state = state.copy(isSearching = true, searchFailed = false) }
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SEARCHING).assertIsDisplayed()
    Espresso.pressBack()
    composeTestRule.onNodeWithTag(list).assertDoesNotExist()
    error().assertDoesNotExist()

    // the places found must be seen, so the search ending opens the list again
    composeTestRule.runOnIdle {
      state = state.copy(isSearching = false, suggestions = listOf(lausanne))
    }
    composeTestRule.onNodeWithTag(list).assertIsDisplayed()
    composeTestRule.onNodeWithTag(UploadMediaLocationTestTags.SUGGESTION).assertIsDisplayed()
    error().assertDoesNotExist()

    // a new text reopens the list, so it has to be closed again
    composeTestRule.runOnIdle { state = MediaLocationUIState(query = "La") }
    composeTestRule.onNodeWithTag(list).assertIsDisplayed()
    Espresso.pressBack()
    error().assert(hasOnlyText(tooShortHint()))
  }

  private companion object {
    const val HINT_TAG = "UploadMediaLocationTest_hint"
    const val BELOW_TAG = "UploadMediaLocationTest_below"
    const val BELOW_TEXT = "Rest of the form"
    /** Enough room above the field for the list of places found. */
    val ROOM_ABOVE_FIELD = 400.dp
    /** More places than fit in the list at once. */
    const val MANY_PLACES = 10
    // Left of and above the list's popup window, so the tap lands outside it.
    const val OUTSIDE_THE_LIST = -1f
  }
}
