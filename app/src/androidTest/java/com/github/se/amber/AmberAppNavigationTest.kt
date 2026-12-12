// Written by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by MeiliV, with assistance from OpenAI Codex.
// Modified by Yuhan YANG, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by LaMaier, with assistance from Claude (Anthropic) via Claude Code.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.

package com.github.se.amber

import android.Manifest
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.testing.TestNavHostController
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.github.se.amber.data.circle.ActiveCircleRepository
import com.github.se.amber.data.circle.ActiveCircleRepositoryProvider
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.data.circle.CareCircleRepositoryProvider
import com.github.se.amber.data.media.MediaRepository
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.profile.ProfileRepository
import com.github.se.amber.data.profile.ProfileRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.Person
import com.github.se.amber.model.user.Role
import com.github.se.amber.model.user.UserProfile
import com.github.se.amber.ui.authentication.signOut.SignOutTestTags
import com.github.se.amber.ui.calendar.CalendarTestTags
import com.github.se.amber.ui.calendar.DayAppointmentsTestTags
import com.github.se.amber.ui.caregiver.CaregiverHomeTestTags
import com.github.se.amber.ui.caregiver.parameters.CaregiverParametersTestTags
import com.github.se.amber.ui.caregiver.upload.UploadTestTags
import com.github.se.amber.ui.common.boardOfPeople.BoardOfPeopleTestTags
import com.github.se.amber.ui.common.seeMedias.medias.specificPerson.SeeMediasSpecificPersonTestTags
import com.github.se.amber.ui.map.MapScreenTestTags
import com.github.se.amber.ui.map.MapTestTags
import com.github.se.amber.ui.navigation.AuthScreen
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags.tabTag
import com.github.se.amber.ui.navigation.CaregiverScreen
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.navigation.CommonScreen
import com.github.se.amber.ui.navigation.NavArgs
import com.github.se.amber.ui.navigation.NavGraphs
import com.github.se.amber.ui.navigation.OnboardingScreen
import com.github.se.amber.ui.navigation.PatientScreen
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.navigation.TopNavigationMenuTestTags
import com.github.se.amber.ui.onboarding.choice.CaregiverChoiceTestTags
import com.github.se.amber.ui.patient.PatientHomeTestTags
import com.github.se.amber.ui.patient.guidance.GuidanceTestTags
import com.github.se.amber.ui.patient.parameters.PatientParameterTestTags
import com.github.se.amber.ui.patient.seeMedias.SeeMediasTestTags
import com.github.se.amber.ui.utils.PopupDialogForErrorsTestTags
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import java.time.LocalDate
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule

private const val NAVIGATION_TIMEOUT_MS = 5_000L
private const val PERSON_ID = "person123"

/** Fake profile repository: the current user is [profile]; nobody else has a profile. */
private class FakeProfileRepository(private val profile: UserProfile) : ProfileRepository {
  override suspend fun createProfile(person: Person, role: Role): Result<Unit> =
      Result.success(Unit)

  override suspend fun updateOnboardingProfile(person: Person, role: Role): Result<Unit> =
      Result.success(Unit)

  override suspend fun getCurrentProfile(): Result<UserProfile?> = Result.success(profile)

  override suspend fun getProfile(uid: String): Result<UserProfile?> =
      Result.success(if (uid == profile.uid) profile else null)
}

/** Fake care circle repository that always returns [circle]. */
private class FakeCareCircleRepository(private val circle: CareCircle) : CareCircleRepository {
  override fun newId(): String = "new-id"

  override suspend fun getCircle(circleId: String): Result<CareCircle> = Result.success(circle)

  override suspend fun addPerson(circleId: String, person: Person): Result<Person> =
      Result.success(person)
}

/**
 * Instrumented tests for the navigation wiring of [AmberApp].
 *
 * Each test starts [AmberApp] in a given graph with a [TestNavHostController], performs a click on
 * a real UI element, and checks the route of the destination reached. Only the destinations that
 * are implemented are covered (empty `composable` placeholders are not tested).
 *
 * REQUIREMENTS:
 * - [AmberApp] must take `navController: NavHostController = rememberNavController()` as parameter
 * - `androidTestImplementation("androidx.navigation:navigation-testing:<version>")`
 * - Fill in the [Tags] object below with the real test tags (ideally from `C.Tag`)
 */
class AmberAppNavigationTest {

  /**
   * Test tags of the clickable elements that trigger a navigation. Replace each value with the real
   * tag used in the corresponding screen.
   */
  private object Tags {
    // Onboarding
    const val CHOICE_CREATE_CIRCLE_BUTTON = CaregiverChoiceTestTags.CREATE_BUTTON
    const val CHOICE_JOIN_CIRCLE_BUTTON = CaregiverChoiceTestTags.JOIN_BUTTON
    const val CHOICE_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val INVITATION_REDEMPTION_BACK = TopNavigationMenuTestTags.BACK_BUTTON

    // Caregiver
    val CAREGIVER_TAB_HOME = tabTag(CaregiverTab.Home)
    val CAREGIVER_TAB_UPLOAD = tabTag(CaregiverTab.Upload)
    val CAREGIVER_TAB_PARAMETERS = tabTag(CaregiverTab.Setting)
    const val UPLOAD_PICTURE_BUTTON = UploadTestTags.UPLOAD_PICTURE_BUTTON
    const val UPLOAD_PICTURE_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val UPLOAD_AUDIO_BUTTON = UploadTestTags.UPLOAD_AUDIO_BUTTON
    const val UPLOAD_AUDIO_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val UPLOAD_TEXT_BUTTON = UploadTestTags.UPLOAD_TEXT_BUTTON
    const val UPLOAD_TEXT_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val UPLOAD_SEE_PICTURE_BUTTON = UploadTestTags.SEE_PICTURE_BUTTON
    const val UPLOAD_SEE_AUDIO_BUTTON = UploadTestTags.SEE_AUDIO_BUTTON
    const val UPLOAD_SEE_TEXT_BUTTON = UploadTestTags.SEE_TEXT_BUTTON
    const val CREATE_CARE_CIRCLE_BUTTON = CaregiverParametersTestTags.CREATE_CARE_CIRCLE_BUTTON
    const val CREATE_INVITATION_BUTTON = CaregiverParametersTestTags.CREATE_INVITATION_BUTTON
    const val ENTER_INVITATION_BUTTON = CaregiverParametersTestTags.ENTER_INVITATION_BUTTON
    const val SAVED_PLACES_BUTTON = CaregiverParametersTestTags.SAVED_PLACES_BUTTON
    const val CAREGIVER_PARAMETERS_BOARD_OF_PEOPLE =
        CaregiverParametersTestTags.BOARD_OF_PEOPLE_BUTTON
    const val CAREGIVER_PARAMETERS_SIGN_OUT = CaregiverParametersTestTags.SIGN_OUT_BUTTON
    const val CAREGIVER_PARAMETERS_DELETE_ACCOUNT =
        CaregiverParametersTestTags.DELETE_ACCOUNT_BUTTON
    const val CREATE_INVITATION_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val SIGN_OUT_CONFIRM = SignOutTestTags.BUTTON
    const val SIGN_OUT_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val DELETE_ACCOUNT_CANCEL = TopNavigationMenuTestTags.BACK_BUTTON
    const val BOARD_OF_PEOPLE_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val ADD_APPOINTMENT_CANCEL = TopNavigationMenuTestTags.BACK_BUTTON

    // Patient
    val PATIENT_TAB_HOME = tabTag(PatientTab.Home)
    val PATIENT_TAB_SEE_MEDIAS = tabTag(PatientTab.SeeMedias)
    val PATIENT_TAB_MAP = tabTag(PatientTab.Map)
    val PATIENT_TAB_PARAMETERS = tabTag(PatientTab.Setting)
    const val PATIENT_HOME_BOARD_OF_PEOPLE = PatientHomeTestTags.BOARD_OF_PEOPLE_BUTTON
    const val PATIENT_PARAMETERS_SIGN_OUT = PatientParameterTestTags.SIGN_OUT_BUTTON
    const val PATIENT_PARAMETERS_DELETE_ACCOUNT = PatientParameterTestTags.DELETE_BUTTON
    const val SEE_PICTURES_BACK = TopNavigationMenuTestTags.BACK_BUTTON
    const val GUIDANCE_CANCEL = TopNavigationMenuTestTags.BACK_BUTTON
  }

  @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

  // The add appointment screen asks for it on Android 13 and later. Granted, Android's popup never
  // covers the screen. Older versions have no such permission.
  @get:Rule
  val notificationPermissionRule: TestRule =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
          GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
      else RuleChain.emptyRuleChain()

  private lateinit var navController: TestNavHostController

  @Before
  fun setUp() {
    // The controller is created inside setContent (needs a Compose context).
    // The microphone is already allowed, so UploadAudioScreen shows no permission popup.
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.RECORD_AUDIO,
    )
  }

  // ---------------------------------------------------------------------------------------------
  // Helpers
  // ---------------------------------------------------------------------------------------------

  /** Launches [AmberApp] with a [TestNavHostController], starting at [start] (a graph or route). */
  private fun launch(start: String) {
    composeRule.setContent {
      val context = LocalContext.current
      val controller = remember {
        TestNavHostController(context).apply { navigatorProvider.addNavigator(ComposeNavigator()) }
      }
      navController = controller
      AmberApp(navController = controller, startDestination = start)
    }
    composeRule.waitForIdle()
  }

  /**
   * Programmatically moves to [route] (used to reach a nested screen before clicking).
   *
   * The navigation is posted to the next loop turn. On a cold emulator the current entry can still
   * be below [Lifecycle.State.CREATED], and navigating in that same turn makes Navigation destroy
   * the new entry before it is created.
   */
  private fun goTo(route: String, expectedRoute: String = route) {
    composeRule.waitUntil(timeoutMillis = NAVIGATION_TIMEOUT_MS) {
      navController.currentBackStackEntry
          ?.lifecycle
          ?.currentState
          ?.isAtLeast(Lifecycle.State.STARTED) == true
    }
    composeRule.runOnUiThread {
      Handler(Looper.getMainLooper()).post { navController.navigate(route) }
    }
    composeRule.waitUntil(
        conditionDescription = "navigated to $expectedRoute",
        timeoutMillis = NAVIGATION_TIMEOUT_MS,
    ) {
      navController.currentDestination?.route == expectedRoute
    }
    composeRule.waitForIdle()
  }

  private fun click(tag: String) {
    // The screen can still be composing after a navigation, so the click target is not there yet.
    // During the screen transition both screens show their own bottom bar, so wait for exactly one.
    composeRule.waitUntil(timeoutMillis = NAVIGATION_TIMEOUT_MS) {
      try {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size == 1
      } catch (_: IllegalStateException) {
        false
      }
    }
    val node = composeRule.onNodeWithTag(tag)
    val hasScrollParent =
        generateSequence(node.fetchSemanticsNode().parent) { it.parent }
            .any { hasScrollAction().matches(it) }
    if (hasScrollParent) node.performScrollTo()
    node.performClick()
    composeRule.waitForIdle()
  }

  /** Allows location, so the map and the guidance show no permission popup. */
  private fun grantLocation() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    listOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        .forEach {
          instrumentation.uiAutomation.grantRuntimePermission(
              instrumentation.targetContext.packageName,
              it,
          )
        }
  }

  private fun assertRoute(expected: String) {
    assertEquals(expected, navController.currentDestination?.route)
  }

  private fun waitForRoute(expected: String) {
    composeRule.waitUntil(timeoutMillis = NAVIGATION_TIMEOUT_MS) {
      navController.currentDestination?.route == expected
    }
    assertRoute(expected)
  }

  /**
   * Runs [block] with a caregiver who belongs to the care circle [circleId], or to no care circle
   * when it is null (so the Home shows the calendar, or the two buttons).
   */
  private fun withCaregiver(circleId: String?, block: () -> Unit) {
    val caregiver =
        UserProfile(
            uid = "caregiver1",
            role = Role.CAREGIVER,
            person = Person(id = "caregiver1", firstName = "Alice"),
            circleIds = listOfNotNull(circleId),
        )
    val activeCircleRepository = mockk<ActiveCircleRepository>()
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(circleId)

    mockkObject(
        CareCircleRepositoryProvider.default,
        ProfileRepositoryProvider.default,
        ActiveCircleRepositoryProvider.default,
    )
    try {
      if (circleId != null) {
        val circle = CareCircle(id = circleId, name = "Family", memberIds = listOf(caregiver.uid))
        every { CareCircleRepositoryProvider.default.repository } returns
            FakeCareCircleRepository(circle)
      }
      every { ProfileRepositoryProvider.default.repository } returns
          FakeProfileRepository(caregiver)
      every { ActiveCircleRepositoryProvider.default.repository } returns activeCircleRepository
      block()
    } finally {
      unmockkObject(
          CareCircleRepositoryProvider.default,
          ProfileRepositoryProvider.default,
          ActiveCircleRepositoryProvider.default,
      )
    }
  }

  // ---------------------------------------------------------------------------------------------
  // Start destination of each implemented graph
  // ---------------------------------------------------------------------------------------------

  @Test
  fun authGraph_startsOnAuthScreen() {
    launch(NavGraphs.AUTH)
    assertRoute(AuthScreen.Auth.route)
  }

  @Test
  fun caregiverGraph_startsOnCaregiverHome() {
    launch(NavGraphs.CAREGIVER)
    assertRoute(CaregiverScreen.Home.route)
  }

  @Test
  fun patientGraph_startsOnPatientHome() {
    launch(NavGraphs.PATIENT)
    assertRoute(PatientScreen.Home.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Onboarding graph
  // ---------------------------------------------------------------------------------------------

  @Test
  fun onboardingGraph_startsOnCreateProfile() {
    launch(NavGraphs.ONBOARDING)
    assertRoute(OnboardingScreen.CreateProfile.route)
  }

  @Test
  fun caregiverChoice_createCircle_navigatesToCreateCareCircle() {
    launch(NavGraphs.ONBOARDING)
    goTo(OnboardingScreen.CaregiverChoice.route)

    click(Tags.CHOICE_CREATE_CIRCLE_BUTTON)

    assertRoute(OnboardingScreen.CreateCareCircle.route)
  }

  @Test
  fun createCareCircle_cancel_returnsToCaregiverChoice() {
    launch(NavGraphs.ONBOARDING)
    goTo(OnboardingScreen.CaregiverChoice.route)
    click(Tags.CHOICE_CREATE_CIRCLE_BUTTON)
    assertRoute(OnboardingScreen.CreateCareCircle.route)

    click(TopNavigationMenuTestTags.BACK_BUTTON)

    assertRoute(OnboardingScreen.CaregiverChoice.route)
  }

  @Test
  fun caregiverChoice_joinCircle_navigatesToEnterInvitation() {
    launch(NavGraphs.ONBOARDING)
    goTo(OnboardingScreen.CaregiverChoice.route)

    click(Tags.CHOICE_JOIN_CIRCLE_BUTTON)

    assertRoute(OnboardingScreen.EnterInvitation.route)
  }

  @Test
  fun caregiverChoice_back_returnsToPreviousScreen() {
    launch(NavGraphs.ONBOARDING)
    goTo(OnboardingScreen.CaregiverChoice.route)

    click(Tags.CHOICE_BACK)

    // goBack() pops once: we come back to CreateProfile
    assertRoute(OnboardingScreen.CreateProfile.route)
  }

  @Test
  fun enterInvitation_back_returnsToParameters() {
    // Cross-graph: Parameters -> EnterInvitation, then back
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)
    click(Tags.ENTER_INVITATION_BUTTON)

    click(Tags.INVITATION_REDEMPTION_BACK)

    assertRoute(CaregiverScreen.Parameters.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: Home
  // ---------------------------------------------------------------------------------------------

  @Test
  fun caregiverHome_uploadTab_navigatesToUpload() {
    launch(NavGraphs.CAREGIVER)

    click(Tags.CAREGIVER_TAB_UPLOAD)

    assertRoute(CaregiverScreen.Upload.route)
  }

  @Test
  fun caregiverHome_parametersTab_navigatesToParameters() {
    launch(NavGraphs.CAREGIVER)

    click(Tags.CAREGIVER_TAB_PARAMETERS)

    assertRoute(CaregiverScreen.Parameters.route)
  }

  @Test
  fun caregiverHome_noCircle_buttonsNavigateToCreateCareCircleAndEnterInvitation() {
    withCaregiver(circleId = null) {
      launch(NavGraphs.CAREGIVER)
      // Having no care circle is not an error: no popup covers the buttons.
      composeRule.onNodeWithTag(PopupDialogForErrorsTestTags.DIALOG).assertDoesNotExist()

      click(CaregiverHomeTestTags.CREATE_CARE_CIRCLE_BUTTON)
      assertRoute(OnboardingScreen.CreateCareCircle.route)

      click(TopNavigationMenuTestTags.BACK_BUTTON)
      waitForRoute(CaregiverScreen.Home.route)

      click(CaregiverHomeTestTags.ENTER_INVITATION_BUTTON)
      assertRoute(OnboardingScreen.EnterInvitation.route)
    }
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: Upload
  // ---------------------------------------------------------------------------------------------

  @Test
  fun upload_uploadPictureButton_navigatesToUploadPicture() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)

    click(Tags.UPLOAD_PICTURE_BUTTON)

    assertRoute(CaregiverScreen.UploadPicture.route)
  }

  @Test
  fun upload_uploadAudioButton_navigatesToUploadAudio() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)

    click(Tags.UPLOAD_AUDIO_BUTTON)

    assertRoute(CaregiverScreen.UploadAudio.route)
  }

  @Test
  fun upload_uploadTextButton_navigatesToUploadText() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)

    click(Tags.UPLOAD_TEXT_BUTTON)

    assertRoute(CaregiverScreen.UploadText.route)
  }

  @Test
  fun upload_seeButtons_navigateToTheirScreen_andBackReturnsToUpload() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)

    listOf(
            Tags.UPLOAD_SEE_PICTURE_BUTTON to CommonScreen.SeePictures.route,
            Tags.UPLOAD_SEE_AUDIO_BUTTON to CommonScreen.SeeAudios.route,
            Tags.UPLOAD_SEE_TEXT_BUTTON to CommonScreen.SeeTexts.route,
        )
        .forEach { (button, route) ->
          click(button)
          waitForRoute(route)

          click(TopNavigationMenuTestTags.BACK_BUTTON)
          waitForRoute(CaregiverScreen.Upload.route)
        }
  }

  @Test
  fun upload_homeTab_navigatesToCaregiverHome() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)

    click(Tags.CAREGIVER_TAB_HOME)

    assertRoute(CaregiverScreen.Home.route)
  }

  @Test
  fun upload_parametersTab_navigatesToParameters() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)

    click(Tags.CAREGIVER_TAB_PARAMETERS)

    assertRoute(CaregiverScreen.Parameters.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: AddAppointment
  // ---------------------------------------------------------------------------------------------

  @Test
  fun caregiverHome_dayThenAddButton_navigatesToAddAppointment() {
    withCaregiver(circleId = "circle1") {
      launch(NavGraphs.CAREGIVER)

      // Every month has a 1st, and the calendar starts on the current month.
      click(CalendarTestTags.day(1))
      click(DayAppointmentsTestTags.ADD_BUTTON)

      waitForRoute(CaregiverScreen.AddAppointment.route)
      assertEquals(
          LocalDate.now().withDayOfMonth(1).toString(),
          navController.currentBackStackEntry?.arguments?.getString(NavArgs.DATE),
      )
    }
  }

  @Test
  fun addAppointment_cancel_returnsToCaregiverHome() {
    launch(NavGraphs.CAREGIVER)
    goTo(
        CaregiverScreen.AddAppointment.routeFor(LocalDate.now()),
        expectedRoute = CaregiverScreen.AddAppointment.route,
    )

    click(Tags.ADD_APPOINTMENT_CANCEL)

    waitForRoute(CaregiverScreen.Home.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: UploadPicture
  // ---------------------------------------------------------------------------------------------

  @Test
  fun uploadPicture_back_returnsToUpload() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)
    goTo(CaregiverScreen.UploadPicture.route)

    click(Tags.UPLOAD_PICTURE_BACK)

    assertRoute(CaregiverScreen.Upload.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: UploadAudio
  // ---------------------------------------------------------------------------------------------

  @Test
  fun uploadAudio_back_returnsToUpload() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)
    goTo(CaregiverScreen.UploadAudio.route)

    click(Tags.UPLOAD_AUDIO_BACK)

    assertRoute(CaregiverScreen.Upload.route)
  }

  @Test
  fun uploadText_back_returnsToUpload() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Upload.route)
    goTo(CaregiverScreen.UploadText.route)

    click(Tags.UPLOAD_TEXT_BACK)

    assertRoute(CaregiverScreen.Upload.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: Parameters
  // ---------------------------------------------------------------------------------------------

  @Test
  fun parameters_signOut_navigatesToSignOutScreen() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CAREGIVER_PARAMETERS_SIGN_OUT)

    assertRoute(CaregiverScreen.SignOut.route)
  }

  @Test
  fun parameters_deleteAccount_opensConfirmation_thenCancelReturnsToParameters() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CAREGIVER_PARAMETERS_DELETE_ACCOUNT)

    assertRoute(CaregiverScreen.DeleteAccount.route)

    click(Tags.DELETE_ACCOUNT_CANCEL)

    assertRoute(CaregiverScreen.Parameters.route)
  }

  @Test
  fun caregiverSignOut_back_returnsToParameters() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)
    goTo(CaregiverScreen.SignOut.route)

    click(Tags.SIGN_OUT_BACK)

    assertRoute(CaregiverScreen.Parameters.route)
  }

  @Test
  fun caregiverSignOut_confirm_navigatesToAuth() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)
    goTo(CaregiverScreen.SignOut.route)

    click(Tags.SIGN_OUT_CONFIRM)

    composeRule.waitUntil(timeoutMillis = NAVIGATION_TIMEOUT_MS) {
      navController.currentDestination?.route == AuthScreen.Auth.route
    }

    assertRoute(AuthScreen.Auth.route)
  }

  @Test
  fun parameters_homeTab_navigatesToCaregiverHome() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CAREGIVER_TAB_HOME)

    assertRoute(CaregiverScreen.Home.route)
  }

  @Test
  fun parameters_uploadTab_navigatesToUpload() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CAREGIVER_TAB_UPLOAD)

    assertRoute(CaregiverScreen.Upload.route)
  }

  @Test
  fun parameters_createCareCircle_navigatesToCreateCareCircle() {
    // Cross-graph navigation: caregiver graph -> onboarding graph
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CREATE_CARE_CIRCLE_BUTTON)

    assertRoute(OnboardingScreen.CreateCareCircle.route)
  }

  @Test
  fun parameters_createInvitation_navigatesToCreateInvitationCode() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CREATE_INVITATION_BUTTON)

    assertRoute(CaregiverScreen.CreateInvitationCode.route)
  }

  @Test
  fun parameters_enterInvitation_navigatesToOnboardingEnterInvitation() {
    // Cross-graph navigation: caregiver graph -> onboarding graph
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.ENTER_INVITATION_BUTTON)

    assertRoute(OnboardingScreen.EnterInvitation.route)
  }

  @Test
  fun parameters_savedPlaces_navigatesToSavedPlacesAndBack() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.SAVED_PLACES_BUTTON)
    assertRoute(CaregiverScreen.SavedPlaces.route)

    click(TopNavigationMenuTestTags.BACK_BUTTON)
    assertRoute(CaregiverScreen.Parameters.route)
  }

  @Test
  fun parameters_boardOfPeople_navigatesToBoardOfPeople_thenBackReturnsToParameters() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)

    click(Tags.CAREGIVER_PARAMETERS_BOARD_OF_PEOPLE)

    assertRoute(CommonScreen.BoardOfPeople.route)
    composeRule.onNodeWithTag(Tags.BOARD_OF_PEOPLE_BACK).assertExists()

    click(Tags.BOARD_OF_PEOPLE_BACK)
    assertRoute(CaregiverScreen.Parameters.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Caregiver graph: CreateInvitationCode
  // ---------------------------------------------------------------------------------------------

  @Test
  fun createInvitation_back_returnsToParameters() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.Parameters.route)
    goTo(CaregiverScreen.CreateInvitationCode.route)

    click(Tags.CREATE_INVITATION_BACK)

    // goBack() pops the stack once: we come back to where we were
    assertRoute(CaregiverScreen.Parameters.route)
  }

  @Test
  fun createInvitation_homeTab_navigatesToCaregiverHome() {
    launch(NavGraphs.CAREGIVER)
    goTo(CaregiverScreen.CreateInvitationCode.route)

    click(Tags.CAREGIVER_TAB_HOME)

    assertRoute(CaregiverScreen.Home.route)
  }

  // ---------------------------------------------------------------------------------------------
  // Patient graph
  // ---------------------------------------------------------------------------------------------

  @Test
  fun patientTabs_navigateToSeeMediasMapAndHome() {
    launch(NavGraphs.PATIENT)

    click(Tags.PATIENT_TAB_SEE_MEDIAS)

    assertRoute(PatientScreen.SeeMedias.route)

    // Grant the real Android permission before Google Maps enables the device location layer.
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        android.Manifest.permission.ACCESS_FINE_LOCATION,
    )
    click(Tags.PATIENT_TAB_MAP)
    assertRoute(PatientScreen.Map.route)
    composeRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertExists()

    click(Tags.PATIENT_TAB_HOME)
    assertRoute(PatientScreen.Home.route)
  }

  @Test
  fun patientHome_parametersTab_navigatesToParameters() {
    launch(NavGraphs.PATIENT)

    click(Tags.PATIENT_TAB_PARAMETERS)

    assertRoute(PatientScreen.Parameters.route)
  }

  @Test
  fun patientHome_boardOfPeople_navigatesToBoardOfPeople_thenBackReturnsToHome() {
    launch(NavGraphs.PATIENT)

    click(Tags.PATIENT_HOME_BOARD_OF_PEOPLE)

    assertRoute(CommonScreen.BoardOfPeople.route)
    composeRule.onNodeWithTag(Tags.BOARD_OF_PEOPLE_BACK).assertExists()

    click(Tags.BOARD_OF_PEOPLE_BACK)

    assertRoute(PatientScreen.Home.route)
  }

  @Test
  fun patientHome_mapTab_opensMapAndHomeTabReturns() {
    grantLocation()
    launch(NavGraphs.PATIENT)

    click(Tags.PATIENT_TAB_MAP)
    assertRoute(PatientScreen.Map.route)
    composeRule.onNodeWithTag(MapScreenTestTags.GOOGLE_MAP).assertExists()

    click(Tags.PATIENT_TAB_HOME)
    assertRoute(PatientScreen.Home.route)
  }

  @Test
  fun patientGoSomewhere_opensGuidanceFromHomeAndMap_withThatTabSelected_andCancelReturns() {
    grantLocation()
    launch(NavGraphs.PATIENT)

    click(PatientHomeTestTags.GO_SOMEWHERE)
    waitForRoute(PatientScreen.Guidance.route)
    composeRule.onNodeWithTag(GuidanceTestTags.SCREEN).assertExists()
    composeRule.onNodeWithTag(Tags.PATIENT_TAB_HOME).assertIsSelected()
    click(Tags.GUIDANCE_CANCEL)
    waitForRoute(PatientScreen.Home.route)

    click(Tags.PATIENT_TAB_MAP)
    waitForRoute(PatientScreen.Map.route)
    click(MapTestTags.GO_SOMEWHERE)
    waitForRoute(PatientScreen.Guidance.route)
    composeRule.onNodeWithTag(Tags.PATIENT_TAB_MAP).assertIsSelected()
    click(Tags.GUIDANCE_CANCEL)
    waitForRoute(PatientScreen.Map.route)
  }

  @Test
  fun patientParameters_signOut_navigatesToSignOutScreen() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.Parameters.route)

    click(Tags.PATIENT_PARAMETERS_SIGN_OUT)

    assertRoute(PatientScreen.SignOut.route)
  }

  @Test
  fun patientParameters_deleteAccount_navigatesToDeleteAccountScreen() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.Parameters.route)

    click(Tags.PATIENT_PARAMETERS_DELETE_ACCOUNT)

    assertRoute(PatientScreen.DeleteAccount.route)
  }

  @Test
  fun patientDeleteAccount_cancel_returnsToParameters() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.Parameters.route)
    goTo(PatientScreen.DeleteAccount.route)

    click(Tags.DELETE_ACCOUNT_CANCEL)

    assertRoute(PatientScreen.Parameters.route)
  }

  @Test
  fun patientSignOut_confirm_navigatesToAuth() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.Parameters.route)
    goTo(PatientScreen.SignOut.route)

    click(Tags.SIGN_OUT_CONFIRM)

    composeRule.waitUntil(timeoutMillis = NAVIGATION_TIMEOUT_MS) {
      navController.currentDestination?.route == AuthScreen.Auth.route
    }

    assertRoute(AuthScreen.Auth.route)
  }

  @Test
  fun patientHome_seeMediasTab_navigatesToSeeMedias() {
    launch(NavGraphs.PATIENT)

    click(Tags.PATIENT_TAB_SEE_MEDIAS)

    assertRoute(PatientScreen.SeeMedias.route)
  }

  @Test
  fun seePictures_back_navigatesToPatientHome() {
    launch(NavGraphs.PATIENT)
    goTo(CommonScreen.SeePictures.route)

    click(Tags.SEE_PICTURES_BACK)

    assertRoute(PatientScreen.Home.route)
  }

  @Test
  fun seeMedias_audioButton_navigatesToSeeAudios() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.SeeMedias.route)

    click(SeeMediasTestTags.AUDIOS_BUTTON)

    waitForRoute(CommonScreen.SeeAudios.route)
  }

  @Test
  fun seeAudios_back_returnsToSeeMedias() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.SeeMedias.route)
    click(SeeMediasTestTags.AUDIOS_BUTTON)

    click(TopNavigationMenuTestTags.BACK_BUTTON)

    assertRoute(PatientScreen.SeeMedias.route)
  }

  @Test
  fun seeMedias_textsButton_navigatesToSeeTexts() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.SeeMedias.route)

    click(SeeMediasTestTags.TEXTS_BUTTON)

    waitForRoute(CommonScreen.SeeTexts.route)
  }

  @Test
  fun seeTexts_back_returnsToSeeMedias() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.SeeMedias.route)
    click(SeeMediasTestTags.TEXTS_BUTTON)

    click(TopNavigationMenuTestTags.BACK_BUTTON)

    assertRoute(PatientScreen.SeeMedias.route)
  }

  @Test
  fun seeMediasSpecificPerson_receivesThePersonIdArgument() {
    launch(NavGraphs.PATIENT)

    goTo(
        route = CommonScreen.SeeMediasSpecificPerson.routeFor(PERSON_ID),
        expectedRoute = CommonScreen.SeeMediasSpecificPerson.route,
    )

    assertEquals(
        PERSON_ID,
        navController.currentBackStackEntry?.arguments?.getString(NavArgs.PERSON_ID),
    )
  }

  @Test
  fun seeMediasSpecificPerson_back_returnsToSeeMedias() {
    launch(NavGraphs.PATIENT)
    goTo(PatientScreen.SeeMedias.route)
    goTo(
        route = CommonScreen.SeeMediasSpecificPerson.routeFor(PERSON_ID),
        expectedRoute = CommonScreen.SeeMediasSpecificPerson.route,
    )

    click(TopNavigationMenuTestTags.BACK_BUTTON)

    assertRoute(PatientScreen.SeeMedias.route)
  }

  @Test
  fun boardOfPeople_caregiverTapsAPerson_opensTheirMediasWithTheCaregiverLayout() {
    val circleId = "circle1"
    val caregiver =
        UserProfile(
            uid = "caregiver1",
            role = Role.CAREGIVER,
            person = Person(id = "caregiver1", firstName = "Alice"),
            circleIds = listOf(circleId),
        )
    // The tapped person has no account: Board of people and the medias screen both read them from
    // the circle, so no other profile has to be stubbed
    val circle =
        CareCircle(
            id = circleId,
            name = "Family",
            memberIds = listOf(caregiver.uid),
            people = mapOf(PERSON_ID to Person(id = PERSON_ID, firstName = "Eva")),
        )
    val profileRepository = FakeProfileRepository(caregiver)
    val circleRepository = FakeCareCircleRepository(circle)
    val activeCircleRepository = mockk<ActiveCircleRepository>()
    val mediaRepository = mockk<MediaRepository>()
    every { activeCircleRepository.activeCircleId(any(), any()) } returns flowOf(circleId)
    coEvery { mediaRepository.observeApprovedMedia(circleId) } returns flowOf(emptyList())

    mockkObject(
        MediaRepositoryProvider,
        CareCircleRepositoryProvider.default,
        ProfileRepositoryProvider.default,
        ActiveCircleRepositoryProvider.default,
    )
    try {
      every { MediaRepositoryProvider.default.repository } returns mediaRepository
      every { CareCircleRepositoryProvider.default.repository } returns circleRepository
      every { ProfileRepositoryProvider.default.repository } returns profileRepository
      every { ActiveCircleRepositoryProvider.default.repository } returns activeCircleRepository

      launch(CommonScreen.BoardOfPeople.route)

      // 1. The caregiver's tap reaches the medias screen of that person
      click(BoardOfPeopleTestTags.person(PERSON_ID))
      waitForRoute(CommonScreen.SeeMediasSpecificPerson.route)
      assertEquals(
          PERSON_ID,
          navController.currentBackStackEntry?.arguments?.getString(NavArgs.PERSON_ID),
      )

      // 2. Once the transition is over (Board of people also has a caregiver bar), the medias
      // screen shows the caregiver layout
      composeRule.waitUntil(NAVIGATION_TIMEOUT_MS) {
        composeRule
            .onAllNodesWithTag(BoardOfPeopleTestTags.person(PERSON_ID))
            .fetchSemanticsNodes()
            .isEmpty()
      }
      composeRule.onNodeWithTag(SeeMediasSpecificPersonTestTags.TITLE).assertIsDisplayed()
      composeRule.onNodeWithTag(Tags.CAREGIVER_TAB_UPLOAD).assertIsDisplayed()
      composeRule.onNodeWithTag(Tags.PATIENT_TAB_MAP).assertDoesNotExist()

      // 3. Back returns to the board: the medias screen is common, it only adapts its layout
      click(TopNavigationMenuTestTags.BACK_BUTTON)
      assertRoute(CommonScreen.BoardOfPeople.route)
    } finally {
      unmockkObject(
          MediaRepositoryProvider,
          CareCircleRepositoryProvider.default,
          ProfileRepositoryProvider.default,
          ActiveCircleRepositoryProvider.default,
      )
    }
  }

  @Test
  fun caregiverTabs_systemBack_returnsToPreviousTab() {
    launch(NavGraphs.CAREGIVER)
    click(Tags.CAREGIVER_TAB_UPLOAD)
    click(Tags.CAREGIVER_TAB_PARAMETERS)

    // Send the back press to the activity's dispatcher, where the NavHost listens for system back.
    // Espresso.pressBack() first waits for the window to have focus. On a busy CI emulator the
    // window can stay unfocused for more than 10 seconds, so that call made this test flaky (#387).
    composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

    // Home -> Upload -> Parameters -> back: we expect to land on Upload. System back is handled
    // in a coroutine, so the pop can land after waitForIdle().
    waitForRoute(CaregiverScreen.Upload.route)
  }
}
