// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.common.location

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.github.se.amber.model.location.FoundPlace
import com.github.se.amber.model.location.LAUSANNE_ADDRESS
import com.github.se.amber.model.location.TestPlaces
import com.github.se.amber.ui.theme.AmberAppTheme
import com.github.se.amber.ui.theme.PATIENT_PADDING_MINI
import com.github.se.amber.ui.theme.PATIENT_PADDING_SMALL
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Checks the row both the saved places and the map show for a place the search found. */
@RunWith(RobolectricTestRunner::class)
class FoundPlaceRowTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val withAddress = FoundPlace(TestPlaces.LAUSANNE, address = LAUSANNE_ADDRESS)

  @Test
  fun showsTheNameAndAddressUnderTheGivenTags_andTellsWhenTapped() {
    val place = mutableStateOf(withAddress)
    var taps = 0
    composeTestRule.setContent {
      AmberAppTheme {
        FoundPlaceRow(
            place = place.value,
            nameTag = NAME_TAG,
            addressTag = ADDRESS_TAG,
            padding = PATIENT_PADDING_SMALL,
            spacing = PATIENT_PADDING_MINI,
            modifier = Modifier.testTag(ROW_TAG),
            onClick = { taps++ },
        )
      }
    }

    composeTestRule
        .onNodeWithTag(NAME_TAG, useUnmergedTree = true)
        .assertTextEquals(checkNotNull(TestPlaces.LAUSANNE.placeName))
    composeTestRule
        .onNodeWithTag(ADDRESS_TAG, useUnmergedTree = true)
        .assertTextEquals(LAUSANNE_ADDRESS)
    composeTestRule.onNodeWithTag(ROW_TAG).performClick()
    assertEquals(1, taps)

    // Without an address, only the name shows
    composeTestRule.runOnIdle { place.value = FoundPlace(TestPlaces.LAUSANNE) }
    composeTestRule.onNodeWithTag(ADDRESS_TAG, useUnmergedTree = true).assertDoesNotExist()

    // A place without a name can still be picked
    composeTestRule.runOnIdle {
      place.value = FoundPlace(TestPlaces.LAUSANNE.copy(placeName = null))
    }
    composeTestRule.onNodeWithTag(ROW_TAG).performClick()
    assertEquals(2, taps)
  }

  private companion object {
    const val ROW_TAG = "found_place_row"
    const val NAME_TAG = "found_place_name"
    const val ADDRESS_TAG = "found_place_address"
  }
}
