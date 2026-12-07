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
import com.github.se.amber.model.location.EARTH_RADIUS_METERS
import com.github.se.amber.model.location.GeoLocation
import com.github.se.amber.model.location.MAX_LONGITUDE
import com.github.se.amber.model.location.SAME_PLACE_RADIUS_METERS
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
import kotlin.math.PI
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
 * "Grandma's house". She adds a picture taken there, a second one a few meters away with no place
 * name, and a third one by the lake, far from both, through the app's media repository (picking and
 * uploading one on the screens is [UploadPictureEndToEndTest]'s journey). She then invites Rose,
 * who joins as the patient (joining on the screens is [InvitationEndToEndTest]'s journey). The app
 * opens on Rose's home. On her map, the first two memories share one pin at Grandma's house, which
 * opens both pictures, newest first, and the lake's has a pin of its own, which opens only it. The
 * grouping rules themselves are unit-tested in `MediaMarkerTest`; this checks them on real data.
 *
 * Google Maps markers aren't Compose nodes, so each pin is opened through the map's accessibility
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
  private lateinit var nearbyPicture: MediaItem.Picture
  private lateinit var farPicture: MediaItem.Picture

  /**
   * Sets up the caregiver, her pictures at and near Grandma's house and by the lake, and Rose, then
   * opens the app on Rose's home.
   */
  @Before
  fun setUp() {
    FirebaseEmulator.requireOrSkip()
    caregiver.setUp()
    val place = caregiver.savedPlace.location
    picture = addPicture(place.copy(placeName = E2eCaregiver.PLACE_NAME))
    // half the same-place radius away, so it joins the same pin; no name, as a search might give
    nearbyPicture = addPicture(place.movedNorth(SAME_PLACE_RADIUS_METERS / 2))
    // far enough that no pin can reach both, so it only shares one if the places were lost
    farPicture =
        addPicture(
            place
                .movedNorth(SAME_PLACE_RADIUS_METERS * FAR_PLACE_RADIUS_COUNT)
                .copy(placeName = LAKE)
        )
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
   * On Rose's map, the pictures make two pins. Grandma's house opens the two taken there, the
   * nearby one first as it is newer, and the lake opens only its own. Closing a pin goes back to
   * the map.
   */
  @Test
  fun caregiversMemoriesShowAsPinsOnThePatientsMap_andEachOpensItsOwnPictures() {
    steps.waitFor(PatientHomeTestTags.GREETINGS)
    steps.click(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
    val mapWithPins =
        hasTestTag(MapScreenTestTags.PINS) and
            hasPinAction(E2eCaregiver.PLACE_NAME) and
            hasPinAction(LAKE)
    // the pins come from the circle's media, read from the emulator once the map opens
    steps.waitForNode(
        mapWithPins,
        "the pins of ${E2eCaregiver.PLACE_NAME} and $LAKE",
        MAP_TIMEOUT_MILLIS,
    )
    val map = composeTestRule.onNodeWithTag(MapScreenTestTags.PINS)
    // one pin for the two pictures at Grandma's, named after the only place name they have
    assertEquals(2, map.fetchSemanticsNode().config[SemanticsActions.CustomActions].size)

    openPin(E2eCaregiver.PLACE_NAME)
    steps.waitFor(MapMediaPopupTestTags.media(picture.id))
    steps.waitFor(MapMediaPopupTestTags.media(nearbyPicture.id))
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.media(farPicture.id)).assertDoesNotExist()
    assertTrue(
        "the newer picture comes first",
        top(MapMediaPopupTestTags.media(nearbyPicture.id)) <
            top(MapMediaPopupTestTags.media(picture.id)),
    )
    closePin()

    openPin(LAKE)
    steps.waitFor(MapMediaPopupTestTags.media(farPicture.id))
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.media(picture.id)).assertDoesNotExist()
    composeTestRule
        .onNodeWithTag(MapMediaPopupTestTags.media(nearbyPicture.id))
        .assertDoesNotExist()
    closePin()
    steps.waitForNode(mapWithPins, "the map with its pins, once the pictures are closed")
  }

  /**
   * Opens a pin through the map's accessibility action, and checks its popup is titled after it.
   *
   * @param name the pin's place name
   */
  @OptIn(ExperimentalTestApi::class)
  private fun openPin(name: String) {
    composeTestRule
        .onNodeWithTag(MapScreenTestTags.PINS)
        .performCustomAccessibilityActionWithLabel(name)
    steps.waitFor(MapMediaPopupTestTags.DIALOG)
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.TITLE).assertTextEquals(name)
  }

  /** Closes the open pin's popup, and checks it is back on the map screen. */
  private fun closePin() {
    composeTestRule
        .onNodeWithContentDescription(context.getString(R.string.popupDialogClose))
        .performClick()
    composeTestRule.onNodeWithTag(MapMediaPopupTestTags.DIALOG).assertDoesNotExist()
    steps.waitFor(MapScreenTestTags.GOOGLE_MAP)
  }

  /**
   * The top of a node in the window, to compare the order of two nodes. Its laid-out position, not
   * its visible bounds: on a small screen, a picture below the popup's scroll area is clipped to
   * the area's edge, so two such pictures would seem to be at the same place.
   *
   * @param tag the node's test tag
   */
  private fun top(tag: String) =
      composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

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
   * Adds a small picture, as the caregiver, and waits until the background send has stored it in
   * the emulators. Each picture is newer than the ones added before.
   *
   * @param location where the picture was taken
   * @return the stored picture
   */
  private fun addPicture(location: GeoLocation): MediaItem.Picture = runBlocking {
    val repository = MediaRepositoryProvider.repository
    val circle = caregiver.circleRepository.getCircle(caregiver.circleId).getOrThrow()
    val id = repository.newMediaId(caregiver.circleId)
    val item =
        MediaItem.Picture(
            id = id,
            authorId = caregiver.uid,
            storagePath = "careCircles/${caregiver.circleId}/media/$id.jpg",
            createdAt = System.currentTimeMillis(),
            location = location,
            width = PICTURE_SIZE,
            height = PICTURE_SIZE,
        )
    repository.addMedia(circle, item, pictureFile(id))
    withTimeout(SEND_TIMEOUT_MILLIS.milliseconds) {
      // the approved media are those in Firestore: the send is over once this one shows
      repository.observeApprovedMedia(caregiver.circleId).first { media ->
        media.any { it.id == id }
      }
    }
    item
  }

  /**
   * A small one-colour JPEG in the app's cache, for [addPicture] to move.
   *
   * @param id the picture's media id, which names the file
   */
  private fun pictureFile(id: String): File {
    val file = File(context.cacheDir, "e2e-map-$id.jpg")
    val bitmap = Bitmap.createBitmap(PICTURE_SIZE, PICTURE_SIZE, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.rgb(PICTURE_RED, PICTURE_GREEN, PICTURE_BLUE))
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
    bitmap.recycle()
    return file
  }

  /**
   * This place moved [meters] north, with no place name.
   *
   * @param meters how far north
   */
  private fun GeoLocation.movedNorth(meters: Double): GeoLocation =
      GeoLocation(lat = checkNotNull(lat) + meters / METERS_PER_DEGREE_OF_LATITUDE, lng = lng)

  /** Holds the journey's names, the pictures' look and the timeouts. */
  private companion object {
    const val PATIENT_NAME = "Rose"
    const val PATIENT_LAST_NAME = "Dupont"
    /** The far picture's place name. */
    const val LAKE = "The lake"
    // about a kilometre: well beyond the radius, so the two pins can't merge
    const val FAR_PLACE_RADIUS_COUNT = 40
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
    // the same everywhere on a sphere: half the Earth's circumference over half a turn
    const val METERS_PER_DEGREE_OF_LATITUDE = PI * EARTH_RADIUS_METERS / MAX_LONGITUDE
  }
}
