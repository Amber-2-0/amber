// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BoardOfPeopleViewModelTest {

  private lateinit var viewModel: BoardOfPeopleViewModel

  @Before
  fun setUp() {
    viewModel = BoardOfPeopleViewModel()
  }

  @Test
  fun initialState_isEmptyAndFlowInstanceIsStable() {
    assertEquals(BoardOfPeopleUIState.Empty, viewModel.uiState.value)
    assertSame(viewModel.uiState, viewModel.uiState)
  }

  @Test
  fun eachViewModel_hasItsOwnStateFlow() {
    val other = BoardOfPeopleViewModel()

    assertNotSame(viewModel.uiState, other.uiState)
    assertEquals(viewModel.uiState.value, other.uiState.value)
  }

  @Test
  fun uiStates_copyAndEquality() {
    val circleName = "Family circle"
    val state = BoardOfPeopleUIState.Content(careCircleName = circleName)

    assertEquals(BoardOfPeopleUIState.Content(careCircleName = circleName), state)
    assertEquals(BoardOfPeopleUIState.Content(), state.copy(careCircleName = ""))
    assertEquals(circleName, state.component1())
    assertEquals(BoardOfPeopleUIState.Empty, BoardOfPeopleUIState.Empty)
    assertNotEquals(BoardOfPeopleUIState.Empty, state)
  }

  @Test
  fun content_defaultsToAnEmptyName() {
    assertEquals("", BoardOfPeopleUIState.Content().careCircleName)
  }

  @Test
  fun content_copyWithoutArguments_keepsTheName() {
    val state = BoardOfPeopleUIState.Content(careCircleName = "Family circle")

    assertEquals(state, state.copy())
    assertNotSame(state, state.copy())
  }

  @Test
  fun content_equalsAndHashCode_followTheName() {
    val state = BoardOfPeopleUIState.Content(careCircleName = "Family circle")
    val sameState = BoardOfPeopleUIState.Content(careCircleName = "Family circle")
    val otherState = BoardOfPeopleUIState.Content(careCircleName = "Other circle")

    assertTrue(state == state)
    assertEquals(state, sameState)
    assertEquals(state.hashCode(), sameState.hashCode())
    assertNotEquals(state, otherState)
    assertFalse(state.equals(null))
    assertFalse(state.equals("Family circle"))
  }

  @Test
  fun content_toString_containsTheName() {
    val state = BoardOfPeopleUIState.Content(careCircleName = "Family circle")

    assertTrue(state.toString().contains("Family circle"))
  }

  @Test
  fun empty_isASingleStateDifferentFromContent() {
    assertSame(BoardOfPeopleUIState.Empty, BoardOfPeopleUIState.Empty)
    assertEquals(BoardOfPeopleUIState.Empty.hashCode(), BoardOfPeopleUIState.Empty.hashCode())
    assertNotEquals(BoardOfPeopleUIState.Empty, BoardOfPeopleUIState.Content())
  }

  @Test
  fun empty_toString_containsItsName() {
    assertEquals("Empty", BoardOfPeopleUIState.Empty.toString())
    assertFalse(BoardOfPeopleUIState.Empty.equals(null))
  }
}
