// Written by Alaabrine with the aid of AI coding agent
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.createProfile

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.credentials.Credential
import androidx.test.core.app.ApplicationProvider
import com.github.se.amber.R
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.profile.ProfileCreationError
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.session.SessionRepository
import com.github.se.amber.data.session.SessionRepositoryProvider
import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthUser
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.authentication.signOut.PreviewActiveCircleRepository
import com.github.se.amber.ui.authentication.signOut.SignOutViewModel
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.onboarding.createProfile.CreateProfilePreview
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileScreen
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileTestTags
import com.github.se.amber.ui.onboarding.createProfile.CreateProfileViewModel
import com.github.se.amber.ui.onboarding.createProfile.deliverCameraResult
import com.github.se.amber.ui.patient.PatientUtilsTestTags
import com.github.se.amber.ui.theme.SURFACE_BIG
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CreateProfileUITests {
  @get:Rule val composeTestRule = createComposeRule()

  /** Text of [id] in the current test language. */
  private fun string(id: Int): String =
      ApplicationProvider.getApplicationContext<Context>().getString(id)

  @Before
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun setCreateProfile(
      viewModel: CreateProfileViewModel = CreateProfileViewModel(profileRepository()),
      signOutViewModel: SignOutViewModel = viewModelFor(idleAuthRepository()),
      onSignedOut: () -> Unit = {},
      onProfileCreated: (Role) -> Unit = {},
      registry: ActivityResultRegistry? = null,
  ) {
    composeTestRule.setContent {
      if (registry == null) {
        CreateProfileScreen(
            onProfileCreated = onProfileCreated,
            viewModel = viewModel,
            signOutViewModel = signOutViewModel,
            onSignedOut = onSignedOut,
        )
      } else {
        val results = registry
        val owner = remember {
          object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = results
          }
        }
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
          CreateProfileScreen(
              onProfileCreated = onProfileCreated,
              viewModel = viewModel,
              signOutViewModel = signOutViewModel,
              onSignedOut = onSignedOut,
          )
        }
      }
    }
  }

  private fun hasErrorSemantics(): SemanticsMatcher =
      SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)

  private fun hasClickLabel(label: String): SemanticsMatcher =
      SemanticsMatcher("click label is $label") { node ->
        node.config.getOrNull(SemanticsActions.OnClick)?.label == label
      }

  private fun hasButtonRole(): SemanticsMatcher =
      SemanticsMatcher.expectValue(
          SemanticsProperties.Role,
          androidx.compose.ui.semantics.Role.Button,
      )

  // ---------- Valid submit ----------

  @Test
  fun enteringDetailsAndChoosingPatient_sendsPatientProfile() {
    var savedPerson: Person? = null
    var savedRole: Role? = null
    var callCount = 0

    val repository = profileRepository { person, role ->
      callCount++
      savedPerson = person
      savedRole = role
      Result.success(Unit)
    }
    setCreateProfile(CreateProfileViewModel(profileRepository = repository))

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput(" $NAME ")
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT)
        .performTextInput(" $SURNAME ")
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.NICKNAME_INPUT)
        .performScrollTo()
        .performTextInput(" $NICKNAME ")

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, callCount)
    assertEquals(Person(firstName = NAME, lastName = SURNAME, nickname = NICKNAME), savedPerson)
    assertEquals(Role.PATIENT, savedRole)
  }

  @Test
  fun leavingNicknameBlank_sendsNullNickname() {
    var savedPerson: Person? = null
    val repository = profileRepository { person, _ ->
      savedPerson = person
      Result.success(Unit)
    }
    setCreateProfile(CreateProfileViewModel(profileRepository = repository))

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput(NAME)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput(SURNAME)
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEquals(Person(firstName = NAME, lastName = SURNAME, nickname = null), savedPerson)
  }

  @Test
  fun invalidNickname_showsFormatErrorAndDoesNotSubmit() {
    var callCount = 0
    val repository = profileRepository { _, _ ->
      callCount++
      Result.success(Unit)
    }
    setCreateProfile(CreateProfileViewModel(profileRepository = repository))

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput(NAME)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput(SURNAME)
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.NICKNAME_INPUT)
        .performScrollTo()
        .performTextInput("Ada2")

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NICKNAME_INPUT).assert(hasErrorSemantics())
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.NICKNAME_ERROR, useUnmergedTree = true)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.inputErrorNameFormat))
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsNotEnabled()
    assertEquals(0, callCount)
  }

  @Test
  fun repositoryFailure_showsSubmitError() {
    val repository =
        object : ProfileRepository {
          override suspend fun createProfile(person: Person, role: Role): Result<Unit> =
              Result.failure(ProfileCreationError.PermissionDenied)

          override suspend fun updateOnboardingProfile(person: Person, role: Role) =
              Result.success(Unit)

          override suspend fun getCurrentProfile() = Result.success(null)

          override suspend fun getProfile(uid: String) = Result.success(null)
        }
    setCreateProfile(CreateProfileViewModel(profileRepository = repository))

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput("Lovelace")
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.SUBMIT_ERROR)
        .performScrollTo()
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.createProfileErrorPermissionDenied))
  }

  // ---------- Validation when role is chosen with empty fields ----------

  @Test
  fun pressingPatient_withEmptyFields_highlightsInputsInRedAndAsksToFillOut() {
    setCreateProfile()

    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
    composeTestRule.waitForIdle()

    assertEmptyFieldValidationIsShown()
  }

  @Test
  fun pressingCaregiver_withEmptyFields_highlightsInputsInRedAndAsksToFillOut() {
    setCreateProfile()

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.waitForIdle()

    assertEmptyFieldValidationIsShown()
  }

  @Test
  fun previewShowsTheFormAndSavesAPatientWithoutASubmitError() {
    composeTestRule.setContent { CreateProfilePreview() }

    composeTestRule.onNodeWithText("Create an account").assertIsDisplayed()
    composeTestRule
        .onNodeWithText(string(R.string.createProfileNickname))
        .performScrollTo()
        .assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(TopNavigationMenuTestTags.TITLE)
        .assertTextEquals(string(R.string.navigationSignOut))
    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).assertIsDisplayed()

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).performTextInput("Lovelace")
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(CreateProfileTestTags.SUBMIT_ERROR).assertDoesNotExist()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).assertIsDisplayed()
  }

  @Test
  fun rolesWaitForTheSavedProfileWhichThenFillsTheFormAndTheSameRoleGoesOn() {
    val load = CompletableDeferred<Result<UserProfile?>>()
    val saved = Person(id = "uid", firstName = NAME, lastName = SURNAME, nickname = NICKNAME)
    var createdPerson: Person? = null
    var updateCalls = 0
    var nextScreenFor: Role? = null
    val viewModel =
        CreateProfileViewModel(
            object : ProfileRepository {
              override suspend fun createProfile(person: Person, role: Role): Result<Unit> {
                createdPerson = person
                return Result.success(Unit)
              }

              override suspend fun updateOnboardingProfile(
                  person: Person,
                  role: Role,
              ): Result<Unit> {
                updateCalls++
                return Result.success(Unit)
              }

              override suspend fun getCurrentProfile() = load.await()

              override suspend fun getProfile(uid: String) = Result.success(null)
            }
        )
    setCreateProfile(viewModel = viewModel, onProfileCreated = { nextScreenFor = it })

    composeTestRule
        .onNodeWithTag(PatientUtilsTestTags.BUTTON)
        .performScrollTo()
        .assertIsNotEnabled()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
        .performScrollTo()
        .assertIsNotEnabled()

    load.complete(Result.success(UserProfile(uid = saved.id, role = Role.PATIENT, person = saved)))
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).assert(hasText(saved.firstName))
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT)
        .assert(hasText(saved.lastName))
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NICKNAME_INPUT).assert(hasText(NICKNAME))
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().assertIsEnabled()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
        .performScrollTo()
        .assertIsEnabled()

    // the saved profile already has this role, name and nickname: no write, straight to the next
    // step
    composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
    composeTestRule.waitForIdle()
    assertEquals(Role.PATIENT, nextScreenFor)
    assertNull(createdPerson)
    assertEquals(0, updateCalls)
  }

  @Test
  fun roleButtonsStayDisabledWhileTheProfileIsSaving() {
    val gate = CompletableDeferred<Unit>()
    val viewModel =
        CreateProfileViewModel(
            object : ProfileRepository {
              override suspend fun createProfile(person: Person, role: Role): Result<Unit> {
                gate.await()
                return Result.success(Unit)
              }

              override suspend fun updateOnboardingProfile(person: Person, role: Role) =
                  Result.success(Unit)

              override suspend fun getCurrentProfile() = Result.success(null)

              override suspend fun getProfile(uid: String) = Result.success(null)
            }
        )
    setCreateProfile(viewModel = viewModel)

    try {
      composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT)
          .performTextInput("Lovelace")
      composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsNotEnabled()
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
          .performScrollTo()
          .assertIsNotEnabled()
    } finally {
      gate.cancel()
    }
  }

  @Test
  fun signOutWhileTheProfileIsSaving_doesNotSignOut() {
    val gate = CompletableDeferred<Unit>()
    var signOutCalls = 0
    var signedOutCount = 0
    val viewModel =
        CreateProfileViewModel(
            object : ProfileRepository {
              override suspend fun createProfile(person: Person, role: Role): Result<Unit> {
                gate.await()
                return Result.success(Unit)
              }

              override suspend fun updateOnboardingProfile(person: Person, role: Role) =
                  Result.success(Unit)

              override suspend fun getCurrentProfile() = Result.success(null)

              override suspend fun getProfile(uid: String) = Result.success(null)
            }
        )
    setCreateProfile(
        viewModel = viewModel,
        signOutViewModel =
            viewModelFor(
                countingAuthRepository(
                    signOutResult = Result.success(Unit),
                    onSignOut = { signOutCalls++ },
                ),
                PreviewActiveCircleRepository,
            ),
        onSignedOut = { signedOutCount++ },
    )

    try {
      composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT)
          .performTextInput("Lovelace")
      composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).performScrollTo().performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
      composeTestRule.waitForIdle()

      assertEquals(0, signOutCalls)
      assertEquals(0, signedOutCount)
    } finally {
      gate.cancel()
    }
  }

  @Test
  fun roleButtonsStayDisabledWhileSigningOut() {
    val gate = CompletableDeferred<Unit>()
    setCreateProfile(
        signOutViewModel =
            viewModelFor(
                object : AuthRepository {
                  override val currentUser: AuthUser? = AuthUser("uid")

                  override suspend fun signInWithGoogle(credential: Credential): Result<AuthUser> =
                      error("unused")

                  override suspend fun reauthenticateWithGoogle(
                      credential: Credential
                  ): Result<Unit> = error("unused")

                  override suspend fun signOut(): Result<Unit> {
                    gate.await()
                    return Result.success(Unit)
                  }
                },
                PreviewActiveCircleRepository,
            ),
    )

    try {
      composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
      composeTestRule.waitForIdle()

      composeTestRule.onNodeWithTag(PatientUtilsTestTags.BUTTON).assertIsNotEnabled()
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
          .performScrollTo()
          .assertIsNotEnabled()
    } finally {
      gate.cancel()
    }
  }

  @Test
  fun signOutSuccess_endsTheSessionOnceAndDoesNotSaveAProfile() {
    var profileWrites = 0
    var signOutCalls = 0
    var signedOutCount = 0
    val profileViewModel =
        CreateProfileViewModel(
            profileRepository =
                object : ProfileRepository {
                  override suspend fun createProfile(person: Person, role: Role): Result<Unit> {
                    profileWrites++
                    return Result.success(Unit)
                  }

                  override suspend fun updateOnboardingProfile(person: Person, role: Role) =
                      Result.success(Unit)

                  override suspend fun getCurrentProfile() = Result.success(null)

                  override suspend fun getProfile(uid: String) = Result.success(null)
                },
        )
    setCreateProfile(
        viewModel = profileViewModel,
        signOutViewModel =
            viewModelFor(
                countingAuthRepository(
                    signOutResult = Result.success(Unit),
                    onSignOut = { signOutCalls++ },
                ),
                PreviewActiveCircleRepository,
            ),
        onSignedOut = { signedOutCount++ },
    )

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, signOutCalls)
    assertEquals(1, signedOutCount)
    assertEquals(0, profileWrites)
  }

  @Test
  fun signOutFailure_showsTheSignOutToastAndStaysOnCreateProfile() {
    var signedOutCount = 0
    setCreateProfile(
        signOutViewModel =
            viewModelFor(
                countingAuthRepository(
                    signOutResult = Result.failure(IllegalStateException("offline")),
                    currentUser = AuthUser("uid"),
                ),
                PreviewActiveCircleRepository,
            ),
        onSignedOut = { signedOutCount++ },
    )

    composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
    composeTestRule.waitForIdle()

    assertEquals(0, signedOutCount)
    assertEquals(string(R.string.signOutError), ShadowToast.getTextOfLatestToast())
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).assertIsDisplayed()
  }

  @Test
  fun thePhotoCircleStartsEmptyAndOffersTakeAndChoose() {
    var captures = 0
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?): String {
            captures++
            return "content://capture/$captures"
          }

          override suspend fun read(uri: String) = error("not saved")

          override suspend fun discard(uri: String) = Unit
        }
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource = camera,
        )
    setCreateProfile(viewModel)

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertIsDisplayed()
        .assertWidthIsEqualTo(SURFACE_BIG)
        .assertHeightIsEqualTo(SURFACE_BIG)
        .assertContentDescriptionEquals(string(R.string.createProfilePhotoEmpty))
        .assert(hasClickLabel(string(R.string.createProfileAddPhoto)))
        .assert(hasButtonRole())
    composeTestRule
        .onNodeWithText(string(R.string.createProfileAddPhotoOptional))
        .assertIsDisplayed()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).assertDoesNotExist()

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).performTextInput("Ada")
    composeTestRule.onNodeWithText("A", useUnmergedTree = true).assertIsDisplayed()

    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.createProfileChoosePhoto))

    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, captures)
  }

  @Test
  fun aSavedCameraPhotoShowsInTheCircleAndACancelClearsTheBusyFlag() {
    val file = File.createTempFile("camera-saved-", ".jpg")
    val registry = FakePhotoResults(cameraSaved = true)
    val viewModel = photoViewModel(cameraFile = file)
    try {
      setCreateProfile(viewModel, registry = registry)

      openPhotoMenu()
      composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
      composeTestRule.waitForIdle()

      assertEquals(1, registry.launched.size)
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
          .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
      assertEquals(file.path, viewModel.uiState.value.photoPreviewPath)
      composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
    } finally {
      file.delete()
    }
  }

  @Test
  fun aCancelledCameraClearsTheBusyFlag() {
    val registry = FakePhotoResults(cameraSaved = false)
    val viewModel = photoViewModel()
    setCreateProfile(viewModel, registry = registry)

    openPhotoMenu()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, registry.launched.size)
    assertNull(viewModel.uiState.value.photoPreviewPath)
    assertFalse(viewModel.uiState.value.isPhotoBusy)
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhotoEmpty))
  }

  @Test
  fun choosingAPhotoLaunchesTheGalleryAndShowsThePicture() {
    val file = File.createTempFile("gallery-picked-", ".jpg")
    val registry = FakePhotoResults(galleryResult = Uri.parse("content://gallery/ada"))
    val viewModel = photoViewModel(galleryFile = file)
    try {
      setCreateProfile(viewModel, registry = registry)

      openPhotoMenu()
      composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).performClick()
      composeTestRule.waitForIdle()

      assertEquals(1, registry.launched.size)
      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
          .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
    } finally {
      file.delete()
    }
  }

  @Test
  fun dismissingTheGalleryKeepsTheCircleEmpty() {
    val registry = FakePhotoResults(galleryResult = null)
    val viewModel = photoViewModel()
    setCreateProfile(viewModel, registry = registry)

    openPhotoMenu()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).performClick()
    composeTestRule.waitForIdle()

    assertEquals(1, registry.launched.size)
    assertNull(viewModel.uiState.value.photoPreviewPath)
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertDoesNotExist()
  }

  @Test
  fun aCameraRequestDuringAProfileSaveIsDropped() {
    val gate = CompletableDeferred<Unit>()
    var discarded = false
    val viewModel =
        CreateProfileViewModel(
            profileRepository =
                profileRepository { _, _ ->
                  gate.await()
                  Result.success(Unit)
                },
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource =
                object : CapturedPictureSource {
                  override suspend fun newCaptureUri(keeping: String?) = "content://capture/late"

                  override suspend fun read(uri: String) = error("unused")

                  override suspend fun discard(uri: String) {
                    discarded = true
                  }
                },
        )
    val registry = FakePhotoResults()
    viewModel.onNameChange(NAME)
    viewModel.onSurnameChange(SURNAME)
    viewModel.onTakePicture()
    viewModel.onRoleSelected(Role.PATIENT) {}
    setCreateProfile(viewModel, registry = registry)
    composeTestRule.waitForIdle()

    assertTrue(discarded)
    assertTrue(viewModel.uiState.value.isSaving)
    assertTrue(registry.launched.isEmpty())
    gate.cancel()
  }

  @Test
  fun aMissingCameraShowsTheCameraMessage() {
    cameraLaunchFailureShowsTheCameraMessage(ActivityNotFoundException())
  }

  @Test
  fun aBlockedCameraShowsTheCameraMessage() {
    cameraLaunchFailureShowsTheCameraMessage(SecurityException("blocked"))
  }

  @Test
  fun aFailedPhotoSaveShowsAToastAndClearsTheError() {
    val file = File.createTempFile("photo-failed-", ".jpg")
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = photos,
            pictureReader = SelectedPictureReader { PickedImage(file, PREVIEW_EDGE, PREVIEW_EDGE) },
        )
    try {
      setCreateProfile(viewModel)
      viewModel.selectPicture("content://gallery/failed")
      composeTestRule.waitForIdle()

      assertEquals(string(R.string.createProfileErrorPhoto), ShadowToast.getTextOfLatestToast())
      assertNull(viewModel.uiState.value.photoErrorRes)
      assertFalse(viewModel.uiState.value.isPhotoBusy)
    } finally {
      file.delete()
    }
  }

  @Test
  fun aCameraResultWithNoUriDropsTheWaitingCapture() {
    val discarded = mutableListOf<String>()
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/lost"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String) = error("not saved")

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource = camera,
        )
    viewModel.onTakePicture()
    composeTestRule.waitForIdle()
    assertTrue(viewModel.uiState.value.isPhotoBusy)

    deliverCameraResult(pendingUri = null, saved = true, blocked = false, viewModel = viewModel)
    composeTestRule.waitForIdle()

    assertFalse(viewModel.uiState.value.isPhotoBusy)
    assertEquals(listOf(camera.uri), discarded)
  }

  @Test
  fun aChosenPhotoShowsInTheCircle() {
    val file = File.createTempFile("profile-preview-", ".jpg")
    try {
      val viewModel =
          CreateProfileViewModel(
              profileRepository = profileRepository(),
              photoRepository = FakePersonPhotoRepository(),
              pictureReader =
                  SelectedPictureReader { PickedImage(file, PREVIEW_EDGE, PREVIEW_EDGE) },
          )
      setCreateProfile(viewModel)

      viewModel.selectPicture("content://gallery/ada")
      composeTestRule.waitForIdle()

      composeTestRule
          .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
          .assertIsDisplayed()
          .assertContentDescriptionEquals(string(R.string.createProfilePhoto))
    } finally {
      file.delete()
    }
  }

  @Test
  fun signOutWhileAPhotoIsSaving_doesNotSignOut() {
    val gate = CompletableDeferred<Unit>()
    var signOutCalls = 0
    val file = File.createTempFile("profile-busy-", ".jpg")
    val photos = FakePersonPhotoRepository().apply { beforeSave = { gate.await() } }
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = photos,
            pictureReader = SelectedPictureReader { PickedImage(file, PREVIEW_EDGE, PREVIEW_EDGE) },
        )
    setCreateProfile(
        viewModel = viewModel,
        signOutViewModel =
            viewModelFor(
                countingAuthRepository(
                    signOutResult = Result.success(Unit),
                    onSignOut = { signOutCalls++ },
                ),
                PreviewActiveCircleRepository,
            ),
    )

    try {
      viewModel.selectPicture("content://gallery/busy")
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_BUSY).assertIsDisplayed()

      composeTestRule.onNodeWithTag(TopNavigationMenuTestTags.BACK_BUTTON).performClick()
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()

      assertEquals(0, signOutCalls)
      composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).assertDoesNotExist()
    } finally {
      gate.cancel()
      file.delete()
    }
  }

  @Test
  fun aTakePhotoClickDuringASaveDoesNotOpenTheCamera() {
    var captures = 0
    val camera =
        object : CapturedPictureSource {
          override suspend fun newCaptureUri(keeping: String?) = "content://capture/${++captures}"

          override suspend fun read(uri: String) = error("unused")

          override suspend fun discard(uri: String) = Unit
        }
    val gate = openPhotoMenuThenStartSaving(camera)
    try {
      composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
      composeTestRule.waitForIdle()

      assertEquals(0, captures)
    } finally {
      gate.cancel()
    }
  }

  @Test
  fun aChoosePhotoClickDuringASaveDoesNotOpenTheGallery() {
    val registry = FakePhotoResults(galleryResult = Uri.parse("content://gallery/late"))
    val gate = openPhotoMenuThenStartSaving(registry = registry)
    try {
      composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).performClick()
      composeTestRule.waitForIdle()

      assertTrue(registry.launched.isEmpty())
    } finally {
      gate.cancel()
    }
  }

  @Test
  fun aGalleryResultDuringASaveIsNotKept() {
    val gate = CompletableDeferred<Unit>()
    val photos = FakePersonPhotoRepository()
    val file = File.createTempFile("held-gallery-", ".jpg")
    val registry = HeldGalleryResult(Uri.parse("content://gallery/held"))
    val viewModel =
        CreateProfileViewModel(
            profileRepository =
                profileRepository { _, _ ->
                  gate.await()
                  Result.success(Unit)
                },
            photoRepository = photos,
            pictureReader = SelectedPictureReader { PickedImage(file, PREVIEW_EDGE, PREVIEW_EDGE) },
        )
    try {
      viewModel.onNameChange(NAME)
      viewModel.onSurnameChange(SURNAME)
      setCreateProfile(viewModel, registry = registry)
      openPhotoMenu()
      composeTestRule.onNodeWithTag(CreateProfileTestTags.CHOOSE_PHOTO).performClick()
      composeTestRule.waitForIdle()
      assertEquals(1, registry.launched.size)

      viewModel.onRoleSelected(Role.PATIENT) {}
      composeTestRule.waitForIdle()
      assertTrue(viewModel.uiState.value.isSaving)
      registry.deliver()
      composeTestRule.waitForIdle()

      assertTrue(photos.calls.isEmpty())
      assertNull(viewModel.uiState.value.photoPreviewPath)
    } finally {
      gate.cancel()
      file.delete()
    }
  }

  @Test
  fun aSavedCameraWhileBlockedDropsTheCapture() {
    val discarded = mutableListOf<String>()
    val camera =
        object : CapturedPictureSource {
          val uri = "content://capture/blocked"

          override suspend fun newCaptureUri(keeping: String?) = uri

          override suspend fun read(uri: String) = error("not saved")

          override suspend fun discard(uri: String) {
            discarded += uri
          }
        }
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource = camera,
        )
    viewModel.onTakePicture()
    composeTestRule.waitForIdle()

    deliverCameraResult(camera.uri, saved = true, blocked = true, viewModel = viewModel)
    composeTestRule.waitForIdle()

    assertEquals(listOf(camera.uri), discarded)
    assertNull(viewModel.uiState.value.photoPreviewPath)
    assertFalse(viewModel.uiState.value.isPhotoBusy)
  }

  @Test
  fun aCameraRequestWhileSigningOutIsDropped() {
    val gate = CompletableDeferred<Unit>()
    val discarded = mutableListOf<String>()
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource =
                object : CapturedPictureSource {
                  override suspend fun newCaptureUri(keeping: String?) =
                      "content://capture/sign-out"

                  override suspend fun read(uri: String) = error("unused")

                  override suspend fun discard(uri: String) {
                    discarded += uri
                  }
                },
        )
    val registry = FakePhotoResults()
    val signOutViewModel =
        viewModelFor(
            object : AuthRepository {
              override val currentUser = AuthUser("uid")

              override suspend fun signInWithGoogle(credential: Credential) = error("unused")

              override suspend fun reauthenticateWithGoogle(credential: Credential) =
                  error("unused")

              override suspend fun signOut(): Result<Unit> {
                gate.await()
                return Result.success(Unit)
              }
            }
        )
    try {
      setCreateProfile(viewModel, signOutViewModel = signOutViewModel, registry = registry)
      signOutViewModel.signOut()
      composeTestRule.waitForIdle()
      assertTrue(signOutViewModel.uiState.value.isSigningOut)

      viewModel.onTakePicture()
      composeTestRule.waitForIdle()

      assertEquals(listOf("content://capture/sign-out"), discarded)
      assertTrue(registry.launched.isEmpty())
      assertFalse(viewModel.uiState.value.isPhotoBusy)
    } finally {
      gate.cancel()
    }
  }

  @Test
  fun theFormStaysWhenCameraRequestsAreAlreadyClosed() {
    val viewModel =
        CreateProfileViewModel(
            profileRepository = profileRepository(),
            photoRepository = FakePersonPhotoRepository(),
        )
    val requests = CreateProfileViewModel::class.java.getDeclaredField("_cameraRequests")
    requests.isAccessible = true
    @Suppress("UNCHECKED_CAST") (requests.get(viewModel) as Channel<String>).close()
    setCreateProfile(viewModel)

    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).assertIsDisplayed()
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW)
        .assertContentDescriptionEquals(string(R.string.createProfilePhotoEmpty))
  }

  @Test
  @Config(qualifiers = "fr")
  fun validationErrorIsInFrenchWhenThePhoneIsInFrench() {
    setCreateProfile()

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.CAREGIVER_BUTTON)
        .performScrollTo()
        .performClick()
    composeTestRule.waitForIdle()

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.NAME_ERROR, useUnmergedTree = true)
        .assertTextEquals("Veuillez remplir ce champ")
  }

  private fun openPhotoMenu() {
    composeTestRule.onNodeWithTag(CreateProfileTestTags.PHOTO_PREVIEW).performClick()
  }

  /** Opens the photo menu, then starts a profile save that stays in progress. */
  private fun openPhotoMenuThenStartSaving(
      camera: CapturedPictureSource =
          object : CapturedPictureSource {
            override suspend fun newCaptureUri(keeping: String?) = error("no camera")

            override suspend fun read(uri: String) = error("unused")

            override suspend fun discard(uri: String) = Unit
          },
      registry: ActivityResultRegistry = FakePhotoResults(),
  ): CompletableDeferred<Unit> {
    val gate = CompletableDeferred<Unit>()
    val viewModel =
        CreateProfileViewModel(
            profileRepository =
                profileRepository { _, _ ->
                  gate.await()
                  Result.success(Unit)
                },
            photoRepository = FakePersonPhotoRepository(),
            capturedPictureSource = camera,
        )
    viewModel.onNameChange(NAME)
    viewModel.onSurnameChange(SURNAME)
    setCreateProfile(viewModel, registry = registry)
    openPhotoMenu()
    viewModel.onRoleSelected(Role.PATIENT) {}
    composeTestRule.waitForIdle()
    assertTrue(viewModel.uiState.value.isSaving)
    return gate
  }

  private fun photoViewModel(cameraFile: File? = null, galleryFile: File? = null) =
      CreateProfileViewModel(
          profileRepository = profileRepository(),
          photoRepository = FakePersonPhotoRepository(),
          pictureReader =
              SelectedPictureReader {
                PickedImage(galleryFile ?: error("no gallery file"), PREVIEW_EDGE, PREVIEW_EDGE)
              },
          capturedPictureSource =
              object : CapturedPictureSource {
                override suspend fun newCaptureUri(keeping: String?) = "content://capture/ui"

                override suspend fun read(uri: String) =
                    PickedImage(
                        cameraFile ?: error("no camera file"),
                        PREVIEW_EDGE,
                        PREVIEW_EDGE,
                    )

                override suspend fun discard(uri: String) = Unit
              },
      )

  private fun cameraLaunchFailureShowsTheCameraMessage(error: Exception) {
    val registry = FakePhotoResults(launchError = error)
    val viewModel = photoViewModel()
    setCreateProfile(viewModel, registry = registry)

    openPhotoMenu()
    composeTestRule.onNodeWithTag(CreateProfileTestTags.TAKE_PHOTO).performClick()
    composeTestRule.waitForIdle()

    assertEquals(string(R.string.createProfileErrorCamera), ShadowToast.getTextOfLatestToast())
    assertNull(viewModel.uiState.value.photoErrorRes)
    assertFalse(viewModel.uiState.value.isPhotoBusy)
  }

  private fun profileRepository(
      onCreate: suspend (Person, Role) -> Result<Unit> = { _, _ -> Result.success(Unit) },
  ): ProfileRepository =
      object : ProfileRepository {
        override suspend fun createProfile(person: Person, role: Role) = onCreate(person, role)

        override suspend fun updateOnboardingProfile(person: Person, role: Role) =
            Result.success(Unit)

        override suspend fun getCurrentProfile() = Result.success(null)

        override suspend fun getProfile(uid: String) = Result.success(null)
      }

  private fun assertEmptyFieldValidationIsShown() {
    composeTestRule.onNodeWithTag(CreateProfileTestTags.NAME_INPUT).assert(hasErrorSemantics())
    composeTestRule.onNodeWithTag(CreateProfileTestTags.SURNAME_INPUT).assert(hasErrorSemantics())

    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.NAME_ERROR, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.createProfileFillOut))
    composeTestRule
        .onNodeWithTag(CreateProfileTestTags.SURNAME_ERROR, useUnmergedTree = true)
        .assertIsDisplayed()
        .assertTextEquals(string(R.string.createProfileFillOut))
  }

  private companion object {
    const val NAME = "Ada"
    const val SURNAME = "Lovelace"
    const val NICKNAME = "Nana"
    const val PREVIEW_EDGE = 8
  }
}

private class HeldGalleryResult(private val uri: Uri) : ActivityResultRegistry() {
  val launched = mutableListOf<Any?>()
  private var deliverResult: (() -> Unit)? = null

  fun deliver() {
    deliverResult?.invoke()
  }

  override fun <I, O> onLaunch(
      requestCode: Int,
      contract: ActivityResultContract<I, O>,
      input: I,
      options: ActivityOptionsCompat?,
  ) {
    launched += input
    deliverResult = { @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, uri as O) }
  }
}

/** Answers the camera and the gallery without leaving the screen. */
private class FakePhotoResults(
    private val cameraSaved: Boolean = false,
    private val galleryResult: Uri? = null,
    var launchError: Exception? = null,
) : ActivityResultRegistry() {
  val launched = mutableListOf<Any?>()

  override fun <I, O> onLaunch(
      requestCode: Int,
      contract: ActivityResultContract<I, O>,
      input: I,
      options: ActivityOptionsCompat?,
  ) {
    launched += input
    launchError?.let { throw it }
    val result: Any? =
        if (contract is ActivityResultContracts.TakePicture) cameraSaved else galleryResult
    @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, result as O)
  }
}

private fun viewModelFor(
    authRepository: AuthRepository,
    activeCircleRepository: ActiveCircleRepository = PreviewActiveCircleRepository,
) =
    SignOutViewModel(
        authRepository = authRepository,
        sessionRepositoryProvider =
            SessionRepositoryProvider { SessionRepository { authRepository.signOut() } },
        activeCircleRepository = activeCircleRepository,
    )

private fun idleAuthRepository(): AuthRepository = countingAuthRepository(Result.success(Unit))

private fun countingAuthRepository(
    signOutResult: Result<Unit>,
    currentUser: AuthUser? = AuthUser("uid"),
    onSignOut: () -> Unit = {},
): AuthRepository =
    object : AuthRepository {
      override val currentUser: AuthUser? = currentUser

      override suspend fun signInWithGoogle(credential: Credential): Result<AuthUser> =
          error("unused")

      override suspend fun reauthenticateWithGoogle(credential: Credential): Result<Unit> =
          error("unused")

      override suspend fun signOut(): Result<Unit> {
        onSignOut()
        return signOutResult
      }
    }
