// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.Manifest
import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.github.se.amber.AmberApp
import com.github.se.amber.e2e.E2eCaregiver.Companion.movedNorth
import com.github.se.amber.model.directions.RoutePoint
import com.github.se.amber.model.location.SAME_PLACE_RADIUS_METERS
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.map.MapTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.PatientTab
import com.github.se.amber.ui.patient.PatientHomeTestTags
import com.github.se.amber.ui.patient.guidance.GuidanceDestination
import com.github.se.amber.ui.patient.guidance.GuidanceDestinationKind
import com.github.se.amber.ui.patient.guidance.GuidanceTestTags
import com.github.se.amber.ui.theme.AmberAppTheme
import java.util.UUID
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end journey of the patient opening guidance from her map, through the real app and its
 * screens, against the Firebase emulators (see [FirebaseEmulator]). Only the Google account picker
 * is faked, by [FakeGoogleAccount].
 *
 * Before the app starts, [E2eCaregiver] sets up a caregiver and her circle, with the saved place
 * "Grandma's house". She adds a picture taken a few steps from it, named after it, and one by the
 * lake, far from it, through the app's media repository. She then invites Rose, who joins as the
 * patient. The app opens on Rose's home. From her map, "Go somewhere" opens guidance, which offers
 * Grandma's house once, as a saved place, and the lake as a memory. Which place wins is unit-tested
 * in `DestinationTest` on hand-made lists; this checks guidance reads the real places and pins.
 *
 * No route is asked for, so neither a route service nor a position is needed. The location
 * permission is granted up front, so its system dialog can't block the map; the dialog itself is
 * checked by `MapLocationPermissionTest`.
 *
 * Skipped when the emulators are not running, unless `requireFirebaseEmulators=true` (see
 * [FirebaseEmulator.requireOrSkip]).
 */
@RunWith(AndroidJUnit4::class)
class GuidanceEndToEndTest {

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
  private lateinit var grandmasPicture: MediaItem.Picture
  private lateinit var lakePicture: MediaItem.Picture

  /**
   * Sets up the caregiver, her pictures at Grandma's house and by the lake, and Rose, then opens
   * the app on Rose's home.
   */
  @Before
  fun setUp() {
    FirebaseEmulator.requireOrSkip()
    caregiver.setUp()
    val place = caregiver.savedPlace.location
    // half the same-place radius from the saved place, so only the saved place should be offered.
    // It needs a name: guidance never lists a pin without one, so without it the check at the end
    // would pass even if guidance stopped leaving this memory out
    grandmasPicture =
        caregiver.addPicture(
            place.movedNorth(SAME_PLACE_RADIUS_METERS / 2).copy(placeName = E2eCaregiver.PLACE_NAME)
        )
    // far enough to be a place of its own, so guidance offers it as a memory
    lakePicture =
        caregiver.addPicture(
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
   * From Rose's map, "Go somewhere" opens guidance. It offers Grandma's house as a saved place and
   * the lake as a memory, and not Grandma's house a second time as a memory. The lake is waited for
   * first, so the memories are known to be loaded when the missing one is checked.
   */
  @Test
  fun goSomewhereOffersEachRealPlaceOnce_andTheSavedPlaceWinsOverTheMemoryThere() {
    steps.waitFor(PatientHomeTestTags.GREETINGS)
    steps.click(BottomNavigationMenuTestTags.tabTag(PatientTab.Map))
    steps.click(MapTestTags.GO_SOMEWHERE)
    steps.waitFor(GuidanceTestTags.SCREEN)

    // the places come from the circle and its media, read from the emulators once guidance opens
    steps.waitFor(
        destinationTag(caregiver.savedPlace.id, GuidanceDestinationKind.SAVED_PLACE),
        GUIDANCE_TIMEOUT_MILLIS,
    )
    // a pin's id is its oldest media's, and each of these pins has one picture
    steps.waitFor(
        destinationTag(lakePicture.id, GuidanceDestinationKind.MEMORY),
        GUIDANCE_TIMEOUT_MILLIS,
    )
    composeTestRule
        .onNodeWithTag(destinationTag(grandmasPicture.id, GuidanceDestinationKind.MEMORY))
        .assertDoesNotExist()
  }

  /**
   * The test tag of a destination's row. The tag only reads the kind and the id, so the name and
   * the point are left empty.
   *
   * @param id the id of the saved place or pin
   * @param kind where the destination comes from
   */
  private fun destinationTag(id: String, kind: GuidanceDestinationKind) =
      GuidanceTestTags.destination(GuidanceDestination(id, "", RoutePoint(0.0, 0.0), kind))

  /** Holds the journey's names, the lake's distance and guidance's timeout. */
  private companion object {
    const val PATIENT_NAME = "Rose"
    const val PATIENT_LAST_NAME = "Dupont"
    /** The far picture's place name. */
    const val LAKE = "The lake"
    // about a kilometre: well beyond the radius, so the lake can't pass for Grandma's house
    const val FAR_PLACE_RADIUS_COUNT = 40
    // guidance reads the circle, its places and its media from the emulators
    const val GUIDANCE_TIMEOUT_MILLIS = 30_000L
  }
}
