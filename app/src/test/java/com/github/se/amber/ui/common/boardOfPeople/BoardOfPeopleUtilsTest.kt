// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.boardOfPeople

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextStyle
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Covers [DisplayBoardOfPeoplePerson] and [boardOfPeopleNameTextStyle] branches that the board
 * screen never hits alone (defaults, blank nickname/id, empty test tag, preview).
 */
@RunWith(RobolectricTestRunner::class)
class BoardOfPeopleUtilsTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun nameTextStyle_usesPatientHeadlineByDefault_andCaregiverTitleWhenNotPatient() {
    var defaultStyle: TextStyle? = null
    var caregiverStyle: TextStyle? = null
    var expectedPatient: TextStyle? = null
    var expectedCaregiver: TextStyle? = null
    composeTestRule.setContent {
      AmberAppTheme {
        defaultStyle = boardOfPeopleNameTextStyle()
        caregiverStyle = boardOfPeopleNameTextStyle(isPatient = false)
        expectedPatient = MaterialTheme.typography.headlineSmall
        expectedCaregiver = MaterialTheme.typography.titleLarge
      }
    }
    assertEquals(expectedPatient, defaultStyle)
    assertEquals(expectedCaregiver, caregiverStyle)
  }

  @Test
  fun personCell_givenNothing_stillComposes() {
    composeTestRule.setContent { AmberAppTheme { DisplayBoardOfPeoplePerson() } }

    composeTestRule.waitForIdle()
  }

  @Test
  fun personCell_blankNicknameFallsBackToFirstName_andClickReportsId() {
    var clickedId: String? = null
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayBoardOfPeoplePerson(
            person = Person(id = "person-1", firstName = "Alice", nickname = "  "),
            onClick = { clickedId = it },
            isPatient = false,
            modifier = Modifier,
            testTag = CELL_TAG,
        )
      }
    }

    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
    composeTestRule.onNodeWithTag(CELL_TAG).assertIsDisplayed().performClick()
    assertEquals("person-1", clickedId)
  }

  @Test
  fun personCell_blankIdAndEmptyTestTag_stillShowsNickname() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayBoardOfPeoplePerson(
            person = Person(id = "", firstName = "Bob", nickname = "Bobby"),
            isPatient = true,
        )
      }
    }

    composeTestRule.onNodeWithText("Bobby").assertIsDisplayed()
  }

  @Test
  fun personCellPreview_rendersWithoutCrashing() {
    composeTestRule.setContent { DisplayBoardOfPeoplePersonPreview() }

    composeTestRule.onNodeWithText("Alice").assertIsDisplayed()
  }

  private companion object {
    const val CELL_TAG = "board_of_people_person_cell"
  }
}
