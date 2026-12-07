// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.github.se.amber.AmberApp
import com.github.se.amber.R
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.model.media.MediaRepositoryProvider
import com.github.se.amber.ui.map.MapMediaPopupTestTags
import com.github.se.amber.ui.map.MapScreenTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.patient.PatientHomeTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end journey of a caregiver's memory reaching the patient's map, through the real app and
 * its screens, against the Firebase emulators (see [FirebaseEmulator]). Only the Google account
 * picker is faked, by [FakeGoogleAccount].
 *
 * Before the app starts, [E2eCaregiver] sets up a caregiver and her circle, with the saved place
 * "Grandma's house". She adds a picture taken there through the app's media repository (picking and
 * uploading one on the screens is [UploadPictureEndToEndTest]'s journey), then invites Rose, who
 * joins as the patient (joining on the screens is [InvitationEndToEndTest]'s journey). The app
 * opens on Rose's home. On her map, the memory shows as a pin at Grandma's house, which opens the
 * picture.
 *
 * Google Maps markers aren't Compose nodes, so the pin is opened through the map's accessibility
 * action named after its place, which doesn't need the map to load. The location permission is
 * granted up front, so its system dialog can't block the map.
 *
 * Skipped when the emulators are not running, unless `requireFirebaseEmulators=true` (see
 * [FirebaseEmulator.requireOrSkip]).
 */
@RunWith(AndroidJUnit4::class)
class MediaMapEndToEndTest {

  @get:Rule val composeTestRule = createComposeRule()

  @get:Rule
  val location: GrantPermissionRule =
      GrantPermissionRule.grant(
          Manifest.permission.ACCESS_FINE_LOCATION,
          Manifest.permission.ACCESS_COARSE_LOCATION,
      )

  private val context = ApplicationProvider.getApplicationContext<Context>()
  /** Never given an account: it stops the app from opening the real account picker. */
  private val googleAccount = FakeGoogleAccount(context)
  private val steps = E2eSteps(composeTestRule)
  private val runId = UUID.randomUUID().toString().take(8)
  private val caregiver = E2eCaregiver(runId)
  private lateinit var picture: MediaItem.Picture

  /**
   * Sets up the caregiver, her picture at Grandma's house and Rose, then opens the app on Rose's
   * home.
   */
  @Before
  fun setUp() {
    FirebaseEmulator.requireOrSkip()
    caregiver.setUp()
    picture = addPictureAtTheSavedPlace()
    E2eJourneys.warmUpFunctions()
    caregiver.addPatient("rose-$runId@amber.test", PATIENT_NAME, PATIENT_LAST_NAME)
    composeTestRule.setContent { AmberAppTheme { AmberApp(credentialManager = googleAccount) } }
  }

  /** Deletes everything the run created: the caregiver's, Rose's and the circle's. */
  @After
  fun cleanUp() {
    caregiver.cleanUp()
  }

  /**
   * On Rose's map, the pin at Grandma's house opens the caregiver's picture, and closing it goes
   * back to the map.
   */
  @OptIn(ExperimentalTestApi::class)
  @Test
  fun caregiversMemoryShowsAsAPinOnThePatientsMap_andOpensItsPicture() {
    steps.waitFor(PatientHomeTestTags.GREETINGS)
    steps.click(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
    val mapWithPin = hasTestTag(MapScreenTestTags.PINS) and hasPinAction(E2eCaregiver.PLACE_NAME)
    // the pins come from the circle's media, read from the emulator once the map opens
    steps.waitForNode(mapWithPin, "the pin of ${E2eCaregiver.PLACE_NAME}", MAP_TIMEOUT_MILLIS)
    composeTestRule
        .onNodeWithTag(MapScreenTestTags.PINS)
        .performCustomAccessibilityActionWithLabel(E2eCaregiver.PLACE_NAME)

    steps.waitFor(MapMediaPopupTestTags.DIALOG)
    composeTestRule
        .onNodeWithTag(MapMediaPopupTestTags.TITLE)
        .assertTextEquals(E2eCaregiver.PLACE_NAME)
    steps.waitFor(MapMediaPopupTestTags.media(picture.id))

    composeTestRule
        .onNodeWithContentDescription(context.getString(R.string.popupDialogClose))
        .performClick()
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.DIALOG).assertDoesNotExist()
    // back on the map screen, still with the pin
    steps.waitForNode(mapWithPin, "the map with its pin, once the picture is closed")
  }

  /**
   * Matches a node with an accessibility action named [label], as the map's area has for each pin.
   *
   * @param label the pin's place name
   */
  private fun hasPinAction(label: String) =
      SemanticsMatcher("has the action '$label'") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions).orEmpty().any { it.label == label }
      }

  /**
   * Adds a small picture taken at the circle's saved place, as the caregiver, and waits until the
   * background send has stored it in the emulators.
   *
   * @return the stored picture
   */
  private fun addPictureAtTheSavedPlace(): MediaItem.Picture = runBlocking {
    val repository = MediaRepositoryProvider.repository
    val circle = caregiver.circleRepository.getCircle(caregiver.circleId).getOrThrow()
    val id = repository.newMediaId(caregiver.circleId)
    val item =
        MediaItem.Picture(
            id = id,
            authorId = caregiver.uid,
            storagePath = "careCircles/${caregiver.circleId}/media/$id.jpg",
            createdAt = System.currentTimeMillis(),
            location = caregiver.savedPlace.location.copy(placeName = E2eCaregiver.PLACE_NAME),
            width = PICTURE_SIZE,
            height = PICTURE_SIZE,
        )
    repository.addMedia(circle, item, pictureFile())
    withTimeout(SEND_TIMEOUT_MILLIS.milliseconds) {
      // the approved media are those in Firestore: the send is over once one shows
      repository.observeApprovedMedia(caregiver.circleId).first { it.isNotEmpty() }
    }
    item
  }

  /** A small one-colour JPEG in the app's cache, for [addPictureAtTheSavedPlace] to move. */
  private fun pictureFile(): File {
    val file = File(context.cacheDir, "e2e-map-$runId.jpg")
    val bitmap = Bitmap.createBitmap(PICTURE_SIZE, PICTURE_SIZE, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.rgb(PICTURE_RED, PICTURE_GREEN, PICTURE_BLUE))
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    bitmap.recycle()
    return file
  }

  /** Holds the journey's names, the picture's look and the timeouts. */
  private companion object {
    const val PATIENT_NAME = "Rose"
    const val PATIENT_LAST_NAME = "Dupont"
    const val PICTURE_SIZE = 64
    // a warm orange, like a sunset at Grandma's
    const val PICTURE_RED = 230
    const val PICTURE_GREEN = 140
    const val PICTURE_BLUE = 60
    const val JPEG_QUALITY = 90
    // the send is a WorkManager job: it uploads the file, then creates the document
    const val SEND_TIMEOUT_MILLIS = 60_000L
    // the map reads the circle and its media from the emulators before showing its pins
    const val MAP_TIMEOUT_MILLIS = 30_000L
  }
}
