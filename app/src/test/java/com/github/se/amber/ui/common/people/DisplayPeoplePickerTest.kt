// Written by Alaabrine, with assistance from Cursor.
// Adapted from PersonInvolvedTest (LaMaier).

package com.github.se.amber.ui.common.people

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.ui.theme.AmberAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Compose tests for the shared [DisplayPeoplePicker] / [DisplayWhoIsInvolved]: selection chips and
 * the optional "+" chip. State-hoisted; no ViewModel.
 */
@RunWith(RobolectricTestRunner::class)
class DisplayPeoplePickerTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val options = mapOf("p1" to "Marie", "p2" to "Anne")
  private val noOptions = emptyMap<String, String>()

  private val toggledIds = mutableListOf<String>()
  private var addPersonCount = 0

  private val personChips
    get() =
        composeTestRule.onAllNodes(
            SemanticsMatcher("person chip") { node ->
              node.config
                  .getOrNull(SemanticsProperties.TestTag)
                  ?.startsWith(DisplayWhoIsInvolvedTestTags.personInvolved("")) == true
            }
        )

  private fun string(id: Int) = ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun launchPicker(
      options: Map<String, String> = emptyMap(),
      selectedIds: Set<String> = emptySet(),
      onAddPerson: (() -> Unit)? = { addPersonCount++ },
      title: String = string(R.string.personInvolvedTitle),
  ) {
    toggledIds.clear()
    addPersonCount = 0
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayPeoplePicker(
            options = options,
            selectedIds = selectedIds,
            onToggle = { toggledIds.add(it) },
            onAddPerson = onAddPerson,
            title = title,
        )
      }
    }
  }

  private fun launchWhoIsInvolved(
      options: Map<String, String> = emptyMap(),
      shownIds: Set<String> = emptySet(),
  ) {
    toggledIds.clear()
    addPersonCount = 0
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        DisplayWhoIsInvolved(
            options = options,
            shownIds = shownIds,
            toggleShownId = { toggledIds.add(it) },
            onAddPerson = { addPersonCount++ },
        )
      }
    }
  }

  // ---------- empty circle ----------

  @Test
  fun withoutOptionsShowsEmptyMessageAndAddChip() {
    launchPicker(noOptions)
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.SELECT_PERSON_INVOLVED)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertIsDisplayed()
    personChips.assertCountEquals(0)
  }

  @Test
  fun withoutOptionsAndWithoutAddPersonHidesThePlusChip() {
    launchPicker(noOptions, onAddPerson = null)
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertDoesNotExist()
  }

  @Test
  fun withoutOptionsAddChipNotifiesOnce() {
    launchPicker(noOptions)
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).performClick()
    assertEquals(1, addPersonCount)
  }

  // ---------- people present ----------

  @Test
  fun withOptionsShowsOneChipPerPersonAndHidesEmptyMessage() {
    launchPicker(options)
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.SELECT_PERSON_INVOLVED)
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.NO_PERSON_INVOLVED)
        .assertDoesNotExist()
    personChips.assertCountEquals(options.size)
  }

  @Test
  fun withOptionsAndWithoutAddPersonHidesThePlusChip() {
    launchPicker(options, onAddPerson = null)
    personChips.assertCountEquals(options.size)
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertDoesNotExist()
  }

  @Test
  fun withOptionsAddChipNotifiesOnce() {
    launchPicker(options)
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).performClick()
    assertEquals(1, addPersonCount)
  }

  // ---------- selection ----------

  @Test
  fun selectedChipIsSelectedAndOthersAreNot() {
    launchPicker(options, selectedIds = setOf("p1"))
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("p1"))
        .assertIsSelected()
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("p2"))
        .assertIsNotSelected()
  }

  @Test
  fun clickingAChipTogglesOnlyThatPerson() {
    launchPicker(options)
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("p2")).performClick()
    assertEquals(listOf("p2"), toggledIds)
    assertEquals(0, addPersonCount)
  }

  @Test
  fun customTitleIsShown() {
    launchPicker(options, title = "Who is coming")
    composeTestRule.onNodeWithText("Who is coming").assertIsDisplayed()
  }

  // ---------- upload-oriented alias ----------

  @Test
  fun displayWhoIsInvolvedAliasShowsChipsAndAdd() {
    launchWhoIsInvolved(options, shownIds = setOf("p1"))
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.personInvolved("p1"))
        .assertIsSelected()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertIsDisplayed()
  }

  @Test
  fun previewShowsSelectorAndAddButton() {
    composeTestRule.setContent { DisplayWhoIsInvolvedPreview() }
    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.SELECT_PERSON_INVOLVED)
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON).assertIsDisplayed()
  }
}
