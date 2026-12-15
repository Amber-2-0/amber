// Written by Alaabrine, with assistance from Cursor.
// Adapted from upload AddPersonDialogTest (MeiliV et al.).

package com.github.se.amber.ui.common.people

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.ui.theme.AmberAppTheme
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Compose tests for the shared [AddPersonDialog]: open/dismiss/save paths and the PeopleField-wired
 * overload, without going through an upload screen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddPersonDialogTest {

  @get:Rule val composeTestRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val addLabel: String = context.getString(R.string.addPersonAdd)
  private val nameFormatError: String = context.getString(R.string.inputErrorNameFormat)
  private val optionalPhotoCaption: String =
      context.getString(R.string.createProfileAddPhotoOptional)

  private val testDispatcher = UnconfinedTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(testDispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun openDialogIsDisplayedAndCloseDismisses() {
    var dismissCount = 0
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        var open by remember { mutableStateOf(true) }
        AddPersonDialog(
            isOpen = open,
            canAddPerson = false,
            onDismiss = {
              dismissCount++
              open = false
            },
        )
      }
    }

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertIsDisplayed()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.CLOSE).performClick()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertDoesNotExist()
    assertEquals(1, dismissCount)
  }

  @Test
  fun closedDialogIsNotComposed() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) { AddPersonDialog(isOpen = false) }
    }
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertDoesNotExist()
  }

  @Test
  fun saveTrimsNamesThenCallsOnSave() {
    val firstNames = mutableListOf<String>()
    val lastNames = mutableListOf<String>()
    val nicknames = mutableListOf<String>()
    var saveCount = 0
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        AddPersonDialog(
            isOpen = true,
            canAddPerson = true,
            firstName = "  Anne  ",
            lastName = "  Dupont  ",
            nickname = "  Nana  ",
            onFirstNameChange = { firstNames += it },
            onLastNameChange = { lastNames += it },
            onNicknameChange = { nicknames += it },
            onSave = { saveCount++ },
        )
      }
    }

    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).performClick()

    assertEquals(listOf("Anne"), firstNames)
    assertEquals(listOf("Dupont"), lastNames)
    assertEquals(listOf("Nana"), nicknames)
    assertEquals(1, saveCount)
  }

  @Test
  fun addButtonDisabledForBlankName_enabledForUnfinishedNameUntilErrorShown() {
    var phase by mutableStateOf(0)
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        val state =
            when (phase) {
              0 -> PeopleUIState(isAddPersonOpen = true, personFirstName = "  ")
              1 -> PeopleUIState(isAddPersonOpen = true, personFirstName = "Anne-")
              else ->
                  PeopleUIState(
                      isAddPersonOpen = true,
                      personFirstName = "Anne-",
                      isAddPersonSubmitted = true,
                  )
            }
        AddPersonDialog(
            isOpen = true,
            canAddPerson = state.canAddPerson,
            firstName = state.personFirstName,
            firstNameError = nameFormatError.takeIf { state.personFirstNameError != null },
        )
      }
    }

    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsNotEnabled()

    phase = 1
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsEnabled()
    composeTestRule.onNode(hasText(nameFormatError)).assertDoesNotExist()

    phase = 2
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsNotEnabled()
    composeTestRule.onNode(hasText(nameFormatError)).assertIsDisplayed()
  }

  @Test
  fun dialogShowsOptionalPhotoCircleAndCaption() {
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) { AddPersonDialog(isOpen = true) }
    }
    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(context.getString(R.string.createProfilePhotoEmpty))
    composeTestRule.onNodeWithText(optionalPhotoCaption).assertIsDisplayed()
  }

  @Test
  fun photoCircleOpensMenuAndTriggersCameraAction() {
    var takeCount = 0
    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        AddPersonDialog(isOpen = true, onTakePersonPhoto = { takeCount++ })
      }
    }

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.CHOOSE_PHOTO).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.TAKE_PHOTO)
        .assertIsDisplayed()
        .performClick()
    assertEquals(1, takeCount)
  }

  @Test
  fun peopleFieldWiredDialogOpensDismissesAndSaves() {
    val circleRepo = mockk<CareCircleRepository>()
    val saved = Person(id = "person1", firstName = "Anne")
    coEvery { circleRepo.addPerson(any(), any()) } returns Result.success(saved)
    val scope = CoroutineScope(SupervisorJob() + testDispatcher)
    val field =
        PeopleField(
            circleRepo = circleRepo,
            scope = scope,
            getCircle = { CareCircle(id = "circle1") },
            onPersonSaved = {},
            onError = {},
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource = FakeCapturedPictureSource(),
            cleanupScope = CoroutineScope(SupervisorJob() + testDispatcher),
            ioDispatcher = testDispatcher,
            connectivityMonitor = FakeConnectivityMonitor(),
        )

    composeTestRule.setContent {
      AmberAppTheme(dynamicColor = false) {
        val people by field.state.collectAsState()
        AddPersonDialog(people = people, peopleField = field)
      }
    }

    assertFalse(field.state.value.isAddPersonOpen)
    field.openAddPerson()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertIsDisplayed()

    field.dismissAddPerson()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertDoesNotExist()

    field.openAddPerson()
    field.setPersonFirstName("Anne")
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsEnabled().performClick()
    composeTestRule.waitForIdle()

    assertTrue("person1" in field.state.value.selectedIds)
    assertFalse(field.state.value.isAddPersonOpen)
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertDoesNotExist()
  }
}
