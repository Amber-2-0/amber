// Written by MeiliV, with assistance from OpenAI Codex.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.caregiver.upload.media

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.credentials.Credential
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.amber.R
import com.github.se.amber.data.authentication.AuthRepository
import com.github.se.amber.data.authentication.AuthUser
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.location.PlaceSearchRepository
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreen
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureUIState
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureViewModel
import com.github.se.amber.ui.common.people.AddPersonDialogTestTags
import com.github.se.amber.ui.common.people.DisplayWhoIsInvolvedTestTags
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Connected Compose tests for the add-person flow on [UploadPictureScreen], which wires the shared
 * [com.github.se.amber.ui.common.people.AddPersonDialog]. Shared dialog coverage without upload
 * lives in [com.github.se.amber.ui.common.people.AddPersonDialogTest].
 */
class AddPersonDialogTest {
  @get:Rule val composeTestRule = createComposeRule()

  private val targetContext = InstrumentationRegistry.getInstrumentation().targetContext

  /** The dialog's Add button label, in the device language. */
  private val addLabel: String = targetContext.getString(R.string.addPersonAdd)

  /** The error shown under a name with a character it doesn't allow, in the device language. */
  private val nameFormatError: String = targetContext.getString(R.string.inputErrorNameFormat)

  /** Optional photo caption under the add-person photo circle, in the device language. */
  private val optionalPhotoCaption: String =
      targetContext.getString(R.string.createProfileAddPhotoOptional)

  private lateinit var viewModel: UploadPictureViewModel
  private lateinit var uiStateFlow: MutableStateFlow<UploadPictureUIState>
  private lateinit var mediaRepo: MediaRepository
  private lateinit var pictureReader: SelectedPictureReader

  @Before
  fun setUp() {
    uiStateFlow = MutableStateFlow(UploadPictureUIState())
    mediaRepo = mockk(relaxed = true)
    pictureReader = mockk(relaxed = true)
    viewModel = mockk(relaxed = true)
    every { viewModel.uiState } returns uiStateFlow
    every { viewModel.careCircle } returns MutableStateFlow(null)
    every { viewModel.involvedOptions } returns MutableStateFlow(emptyMap())
    every { viewModel.placeOptions } returns MutableStateFlow(emptyMap())
    every { viewModel.personCaptureRequests } returns emptyFlow()
  }

  private fun launchScreen() {
    composeTestRule.setContent { UploadPictureScreen(viewModel = viewModel) }
  }

  // ---------- add person dialog ----------

  @Test
  fun addPersonChipOpensDialog() {
    every { viewModel.onAddPerson() } answers
        {
          uiStateFlow.value =
              uiStateFlow.value.copy(
                  common =
                      uiStateFlow.value.common.copy(
                          people = uiStateFlow.value.common.people.copy(isAddPersonOpen = true)
                      )
              )
        }
    launchScreen()

    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON)
        .performScrollTo()
        .performClick()

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertIsDisplayed()
    verify(exactly = 1) { viewModel.onAddPerson() }
  }

  @Test
  fun closeButtonDismissesAddPersonDialog() {
    uiStateFlow.value =
        uiStateFlow.value.copy(
            common =
                uiStateFlow.value.common.copy(
                    people = uiStateFlow.value.common.people.copy(isAddPersonOpen = true)
                )
        )
    every { viewModel.dismissAddPerson() } answers
        {
          uiStateFlow.value =
              uiStateFlow.value.copy(
                  common =
                      uiStateFlow.value.common.copy(
                          people = uiStateFlow.value.common.people.copy(isAddPersonOpen = false)
                      )
              )
        }
    launchScreen()

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.CLOSE).performClick()

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.DIALOG).assertDoesNotExist()
    verify(exactly = 1) { viewModel.dismissAddPerson() }
  }

  @Test
  fun addPersonSaveTrimsNames() {
    uiStateFlow.value =
        uiStateFlow.value.copy(
            common =
                uiStateFlow.value.common.copy(
                    people =
                        uiStateFlow.value.common.people.copy(
                            isAddPersonOpen = true,
                            personFirstName = "  Anne  ",
                            personLastName = "  Dupont  ",
                            personNickname = "  Nana  ",
                        )
                ),
        )
    launchScreen()

    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).performClick()

    verify(exactly = 1) { viewModel.setPersonFirstName("Anne") }
    verify(exactly = 1) { viewModel.setPersonLastName("Dupont") }
    verify(exactly = 1) { viewModel.setPersonNickname("Nana") }
    verify(exactly = 1) { viewModel.addPerson() }
  }

  @Test
  fun addPersonButton_disabledForBlankName_enabledForUnfinishedNameUntilTapped() {
    val blank =
        uiStateFlow.value.common.copy(
            people =
                uiStateFlow.value.common.people.copy(isAddPersonOpen = true, personFirstName = "  ")
        )
    uiStateFlow.value = uiStateFlow.value.copy(common = blank)
    launchScreen()

    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsNotEnabled()

    // "Anne-" may be on its way to "Anne-Marie": no error until Add is tapped
    val typing = blank.copy(people = blank.people.copy(personFirstName = "Anne-"))
    uiStateFlow.value = uiStateFlow.value.copy(common = typing)

    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsEnabled()
    composeTestRule.onNode(hasText(nameFormatError)).assertDoesNotExist()

    uiStateFlow.value =
        uiStateFlow.value.copy(
            common = typing.copy(people = typing.people.copy(isAddPersonSubmitted = true))
        )

    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsNotEnabled()
    composeTestRule.onNode(hasText(nameFormatError)).assertIsDisplayed()
  }

  @Test
  fun addPersonDialogShowsOptionalPhotoCircleAndCaption() {
    uiStateFlow.value =
        uiStateFlow.value.copy(
            common =
                uiStateFlow.value.common.copy(
                    people = uiStateFlow.value.common.people.copy(isAddPersonOpen = true)
                )
        )
    launchScreen()

    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW)
        .assertIsDisplayed()
        .assertContentDescriptionEquals(
            targetContext.getString(R.string.createProfilePhotoEmpty),
        )
    composeTestRule.onNodeWithText(optionalPhotoCaption).assertIsDisplayed()
  }

  @Test
  fun addPersonStillWorksWithoutChoosingAPhoto() {
    uiStateFlow.value =
        uiStateFlow.value.copy(
            common =
                uiStateFlow.value.common.copy(
                    people =
                        uiStateFlow.value.common.people.copy(
                            isAddPersonOpen = true,
                            personFirstName = "Anne",
                        )
                ),
        )
    launchScreen()

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW).assertIsDisplayed()
    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).assertIsEnabled().performClick()

    verify(exactly = 1) { viewModel.addPerson() }
  }

  @Test
  fun photoCircleOpensMenuAndTriggersCameraAction() {
    uiStateFlow.value =
        uiStateFlow.value.copy(
            common =
                uiStateFlow.value.common.copy(
                    people = uiStateFlow.value.common.people.copy(isAddPersonOpen = true)
                )
        )
    launchScreen()

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.PHOTO_PREVIEW).performClick()

    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.CHOOSE_PHOTO).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(AddPersonDialogTestTags.TAKE_PHOTO)
        .assertIsDisplayed()
        .performClick()

    verify(exactly = 1) { viewModel.onTakePersonPhoto() }
  }

  @Test
  fun personPhotoErrorToastClearsTheMessage() {
    // Closed, as after a successful add whose photo upload failed: the toast must still show.
    uiStateFlow.value =
        uiStateFlow.value.copy(
            common =
                uiStateFlow.value.common.copy(
                    people =
                        uiStateFlow.value.common.people.copy(
                            isAddPersonOpen = false,
                            personPhotoErrorMsgRes = R.string.createProfileErrorPhoto,
                        )
                ),
        )
    launchScreen()
    composeTestRule.waitForIdle()

    verify(exactly = 1) { viewModel.clearPersonPhotoErrorMsg() }
  }

  @Test
  fun addPersonPopupSavesWithInMemoryRepositoriesAndShowsSelectedChip() {
    val userId = "caregiver1"
    val circleId = "circle1"
    val fakeAuthRepo =
        object : AuthRepository {
          override val currentUser = AuthUser(userId)

          override suspend fun signInWithGoogle(credential: Credential): Result<AuthUser> =
              error("Not used by this test")

          override suspend fun reauthenticateWithGoogle(credential: Credential): Result<Unit> =
              error("Not used by this test")

          override suspend fun signOut(): Result<Unit> = error("Not used by this test")
        }
    val fakeProfileRepo =
        object : ProfileRepository {
          override suspend fun createProfile(person: Person, role: Role): Result<Unit> =
              error("Not used by this test")

          override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> =
              error("Not used by this test")

          override suspend fun getCurrentProfile(): Result<UserProfile?> =
              error("Not used by this test")

          override suspend fun getProfile(uid: String): Result<UserProfile?> =
              Result.success(UserProfile(uid = uid, circleIds = listOf(circleId)))
        }
    val fakeCircleRepo =
        object : CareCircleRepository {
          var circle = CareCircle(id = circleId, memberIds = listOf(userId))

          override fun newId(): String = "person1"

          override suspend fun getCircle(circleId: String): Result<CareCircle> =
              Result.success(circle)

          override suspend fun addPerson(circleId: String, person: Person): Result<Person> {
            val saved = person.copy(id = newId())
            circle = circle.copy(people = circle.people + (saved.id to saved))
            return Result.success(saved)
          }
        }
    viewModel =
        UploadPictureViewModel(
            savedState = SavedStateHandle(),
            mediaRepo = mediaRepo,
            authRepo = fakeAuthRepo,
            profileRepo = fakeProfileRepo,
            circleRepo = fakeCircleRepo,
            placeRepo = PlaceSearchRepository { _, _ -> Result.success(emptyList()) },
            pictureReader = pictureReader,
        )
    launchScreen()
    composeTestRule.waitUntil(10_000) { viewModel.careCircle.value?.id == circleId }

    composeTestRule
        .onNodeWithTag(DisplayWhoIsInvolvedTestTags.ADD_PERSON)
        .performScrollTo()
        .performClick()
    composeTestRule.onNodeWithTag(AddPersonDialogTestTags.FIRST_NAME).performTextInput("Anne")
    composeTestRule.onNode(hasText(addLabel) and hasClickAction()).performClick()

    composeTestRule.waitUntil(10_000) {
      viewModel.uiState.value.common.people.selectedIds.isNotEmpty()
    }
    val savedId = viewModel.uiState.value.common.people.selectedIds.single()
    composeTestRule.onNode(hasText("Anne") and hasClickAction()).assertIsSelected()
    Assert.assertEquals("Anne", fakeCircleRepo.circle.people[savedId]?.firstName)
  }
}
