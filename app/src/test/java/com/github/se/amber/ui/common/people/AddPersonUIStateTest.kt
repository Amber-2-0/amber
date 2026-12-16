// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import com.github.se.amber.R
import com.github.se.amber.ui.utils.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for [AddPersonUIState] validation used by the shared add-person dialog. */
class AddPersonUIStateTest {

  @Test
  fun canAddPersonRequiresAFirstName() {
    assertFalse(AddPersonUIState().canAddPerson)
    assertTrue(AddPersonUIState(personFirstName = "Anne").canAddPerson)
  }

  @Test
  fun canAddPersonIsFalseWhileAdding() {
    assertFalse(AddPersonUIState(personFirstName = "Anne", isAddingPerson = true).canAddPerson)
  }

  @Test
  fun unfinishedFirstNameShowsNoErrorUntilSubmitted() {
    val draft = AddPersonUIState(personFirstName = "Anne-")
    assertNull(draft.personFirstNameError)
    assertTrue(draft.canAddPerson)
    assertFalse(draft.arePersonNamesValid)

    val submitted = draft.copy(isAddPersonSubmitted = true)
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), submitted.personFirstNameError)
    assertFalse(submitted.canAddPerson)
  }

  @Test
  fun invalidNicknameBlocksAdd() {
    val state = AddPersonUIState(personFirstName = "Anne", personNickname = "Nana2")
    assertEquals(UiText.Resource(R.string.inputErrorNameFormat), state.personNicknameError)
    assertFalse(state.canAddPerson)
  }
}
