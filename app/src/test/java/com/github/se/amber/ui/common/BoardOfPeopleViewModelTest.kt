// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber.ui.common

import com.github.se.amber.model.user.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * TODO: while the ViewModel has no logic, these tests mostly cover the generated data-class code.
 *   Replace them with behaviour tests (initial Loading, Content, Empty, BlockingError, retry())
 *   once the loading logic is implemented.
 */
class BoardOfPeopleViewModelTest {

  private lateinit var viewModel: BoardOfPeopleViewModel

  private val patient = Person(id = "patient", firstName = "Arthur")
  private val alice = Person(id = "alice", firstName = "Alice")
  private val bob = Person(id = "bob", firstName = "Bob")
  private val carol = Person(id = "carol", firstName = "Carol")

  @Before
  fun setUp() {
    viewModel = BoardOfPeopleViewModel()
  }

  @Test
  fun initialState_isLoading() {
    assertEquals(BoardOfPeopleUIState.Loading, viewModel.uiState.value)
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
  fun content_defaults_haveNoPatientAndNoPeople() {
    val state = BoardOfPeopleUIState.Content()

    assertNull(state.patient)
    assertTrue(state.caregivers.isEmpty())
    assertTrue(state.others.isEmpty())
  }

  @Test
  fun content_keepsThePatientTheCaregiversAndTheOthers() {
    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = patient,
            caregivers = listOf(alice, bob),
            others = listOf(carol),
        )

    assertEquals(patient, state.patient)
    assertEquals(listOf(alice, bob), state.caregivers)
    assertEquals(listOf(carol), state.others)
  }

  @Test
  fun content_components_followTheDeclarationOrder() {
    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = patient,
            caregivers = listOf(alice),
            others = listOf(bob),
        )

    assertEquals("Family circle", state.component1())
    assertEquals(patient, state.component2())
    assertEquals(listOf(alice), state.component3())
    assertEquals(listOf(bob), state.component4())
  }

  @Test
  fun content_copyWithoutArguments_keepsTheName() {
    val state = BoardOfPeopleUIState.Content(careCircleName = "Family circle")

    assertEquals(state, state.copy())
    assertNotSame(state, state.copy())
  }

  @Test
  fun content_copy_changesOnlyTheGivenField() {
    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = patient,
            caregivers = listOf(alice),
            others = listOf(bob),
        )

    val withoutPatient = state.copy(patient = null)
    assertNull(withoutPatient.patient)
    assertEquals(state.caregivers, withoutPatient.caregivers)
    assertEquals(state.others, withoutPatient.others)

    val withOtherCaregivers = state.copy(caregivers = listOf(carol))
    assertEquals(listOf(carol), withOtherCaregivers.caregivers)
    assertEquals(state.patient, withOtherCaregivers.patient)

    val withoutOthers = state.copy(others = emptyList())
    assertTrue(withoutOthers.others.isEmpty())
    assertEquals(state.caregivers, withoutOthers.caregivers)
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
  fun content_equalsAndHashCode_followThePeople() {
    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = patient,
            caregivers = listOf(alice),
            others = listOf(bob),
        )
    val sameState = state.copy()

    assertEquals(state, sameState)
    assertEquals(state.hashCode(), sameState.hashCode())
    assertNotEquals(state, state.copy(patient = alice))
    assertNotEquals(state, state.copy(patient = null))
    assertNotEquals(state, state.copy(caregivers = listOf(bob)))
    assertNotEquals(state, state.copy(caregivers = emptyList()))
    assertNotEquals(state, state.copy(others = listOf(alice)))
    assertNotEquals(state, state.copy(others = emptyList()))
  }

  @Test
  fun content_toString_containsTheName() {
    val state = BoardOfPeopleUIState.Content(careCircleName = "Family circle")

    assertTrue(state.toString().contains("Family circle"))
  }

  @Test
  fun content_toString_containsThePeople() {
    val state =
        BoardOfPeopleUIState.Content(
            careCircleName = "Family circle",
            patient = patient,
            caregivers = listOf(alice),
            others = listOf(bob),
        )
    val text = state.toString()

    assertTrue(text.contains("Arthur"))
    assertTrue(text.contains("Alice"))
    assertTrue(text.contains("Bob"))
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

  @Test
  fun loading_isASingleStateDifferentFromTheOthers() {
    assertSame(BoardOfPeopleUIState.Loading, BoardOfPeopleUIState.Loading)
    assertEquals(BoardOfPeopleUIState.Loading.hashCode(), BoardOfPeopleUIState.Loading.hashCode())
    assertNotEquals(BoardOfPeopleUIState.Loading, BoardOfPeopleUIState.Empty)
    assertNotEquals(BoardOfPeopleUIState.Loading, BoardOfPeopleUIState.Content())
    assertNotEquals(BoardOfPeopleUIState.Loading, BoardOfPeopleUIState.BlockingError(1))
  }

  @Test
  fun loading_toString_containsItsName() {
    assertEquals("Loading", BoardOfPeopleUIState.Loading.toString())
    assertFalse(BoardOfPeopleUIState.Loading.equals(null))
  }

  @Test
  fun blockingError_keepsTheErrorMessageResource() {
    val state = BoardOfPeopleUIState.BlockingError(errorMsgRes = 42)

    assertEquals(42, state.errorMsgRes)
    assertEquals(42, state.component1())
  }

  @Test
  fun blockingError_copy_changesTheErrorMessageResource() {
    val state = BoardOfPeopleUIState.BlockingError(errorMsgRes = 1)

    assertEquals(state, state.copy())
    assertNotSame(state, state.copy())
    assertEquals(2, state.copy(errorMsgRes = 2).errorMsgRes)
  }

  @Test
  fun blockingError_equalsAndHashCode_followTheErrorMessageResource() {
    val state = BoardOfPeopleUIState.BlockingError(errorMsgRes = 1)
    val sameState = BoardOfPeopleUIState.BlockingError(errorMsgRes = 1)
    val otherState = BoardOfPeopleUIState.BlockingError(errorMsgRes = 2)

    assertTrue(state == state)
    assertEquals(state, sameState)
    assertEquals(state.hashCode(), sameState.hashCode())
    assertNotEquals(state, otherState)
    assertNotEquals(state, BoardOfPeopleUIState.Empty)
    assertFalse(state.equals(null))
    assertFalse(state.equals("1"))
  }

  @Test
  fun blockingError_toString_containsTheErrorMessageResource() {
    assertTrue(BoardOfPeopleUIState.BlockingError(errorMsgRes = 42).toString().contains("42"))
  }
}
