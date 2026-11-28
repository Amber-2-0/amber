// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class BoardOfPeopleViewModelTest {

  private lateinit var viewModel: BoardOfPeopleViewModel

  @Before
  fun setUp() {
    viewModel = BoardOfPeopleViewModel()
  }

  @Test
  fun initialState_isDefaultAndFlowInstanceIsStable() {
    assertEquals(BoardOfPeopleUIState.Content(), viewModel.uiState.value)
    assertSame(viewModel.uiState, viewModel.uiState)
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
}
