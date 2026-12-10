// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.caregiver

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.R
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableListTestTags.LIST
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableListTestTags.item
import com.github.se.amber.ui.caregiver.DisplayCaregiverRemovableListTestTags.remove
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests [DisplayCaregiverRemovableList]: one row per item in the given order, the remove clicks it
 * reports, and nothing shown for an empty list.
 */
@RunWith(AndroidJUnit4::class)
class DisplayCaregiverRemovableListTest {

  @get:Rule val composeTestRule = createComposeRule()

  private fun string(id: Int, vararg args: Any): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private val items = listOf("Mum", "Paul", "Anna")

  @Test
  fun displaysOneRowPerItemWithItsRemoveButton() {
    composeTestRule.setContent { AmberAppTheme { DisplayCaregiverRemovableList(items = items) } }
    composeTestRule.onNodeWithTag(LIST).assertIsDisplayed()
    items.forEachIndexed { index, text ->
      composeTestRule
          .onNode(hasText(text) and hasAnyAncestor(hasTestTag(item(index))), useUnmergedTree = true)
          .assertIsDisplayed()
      composeTestRule
          .onNodeWithTag(remove(index))
          .assertContentDescriptionEquals(string(R.string.caregiverRemovableListRemove, text))
    }
  }

  @Test
  fun removeReportsTheIndexOfItsItem() {
    val removed = mutableListOf<Int>()
    composeTestRule.setContent {
      AmberAppTheme { DisplayCaregiverRemovableList(items = items, onRemove = { removed += it }) }
    }
    composeTestRule.onNodeWithTag(remove(2)).performClick()
    composeTestRule.onNodeWithTag(remove(0)).performClick()
    assertEquals(listOf(2, 0), removed)
  }

  @Test
  fun aGivenDescriptionAndTagReplaceTheDefaults() {
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayCaregiverRemovableList(
            items = listOf("Mum"),
            removeDescription = { "Forget $it" },
            testTag = "people",
        )
      }
    }
    composeTestRule.onNodeWithTag("people").assertIsDisplayed()
    composeTestRule.onNodeWithTag(remove(0)).assertContentDescriptionEquals("Forget Mum")
  }

  @Test
  fun aGivenModifierIsAppliedToTheBox() {
    // The box fills the width it is given, so a width from the caller sets its size.
    composeTestRule.setContent {
      AmberAppTheme {
        DisplayCaregiverRemovableList(modifier = Modifier.width(200.dp), items = items)
      }
    }
    composeTestRule.onNodeWithTag(LIST).assertWidthIsEqualTo(200.dp)
  }

  @Test
  fun anEmptyListShowsNothing() {
    composeTestRule.setContent { AmberAppTheme { DisplayCaregiverRemovableList() } }
    composeTestRule.onNodeWithTag(LIST).assertDoesNotExist()
    composeTestRule.onNodeWithTag(item(0)).assertDoesNotExist()
  }

  @Test
  fun previewShowsTwoRows() {
    composeTestRule.setContent { DisplayCaregiverRemovableListPreview() }
    composeTestRule.onNodeWithTag(item(0)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(item(1)).assertIsDisplayed()
    composeTestRule.onNodeWithTag(item(2)).assertDoesNotExist()
  }

  @Test
  fun aRowAppearsWhenTheGivenListGrows() {
    // A snapshot list is read by the list itself, so adding to it recomposes only the list.
    val shown = mutableStateListOf("Mum")
    composeTestRule.setContent { AmberAppTheme { DisplayCaregiverRemovableList(items = shown) } }
    composeTestRule.onNodeWithTag(item(1)).assertDoesNotExist()

    composeTestRule.runOnIdle { shown.add("Paul") }

    composeTestRule
        .onNode(hasText("Paul") and hasAnyAncestor(hasTestTag(item(1))))
        .assertIsDisplayed()
  }
}
