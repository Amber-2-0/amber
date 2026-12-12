// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.os.Build
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.se.amber.AmberApp
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.caregiver.CaregiverHomeTestTags
import com.github.se.amber.ui.caregiver.upload.UploadTestTags
import com.github.se.amber.ui.caregiver.upload.pictures.UploadPictureScreenTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.theme.AmberAppTheme
import java.util.UUID
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end journey of a caregiver uploading a picture from the phone's gallery.
 *
 * The app runs as on a phone, against the Firebase emulators (see [FirebaseEmulator]), with the
 * real system Photo Picker (see [GalleryPicture]). [E2eCaregiver] sets up the signed-in caregiver
 * and her circle, so the app opens on her home.
 *
 * Tapping Upload puts the media in the outbox, and a WorkManager job then sends it to Storage and
 * Firestore. The test waits for it through the app's media repository. It then checks the stored
 * details, and that the stored file is the gallery picture, byte for byte.
 *
 * Not covered yet: the patient's side, the typed place search (it goes over the network), and the
 * sign-in, which has tests of its own.
 *
 * Skipped below Android 13, where the Photo Picker isn't guaranteed. Also skipped when the
 * emulators are not running, unless `requireFirebaseEmulators=true` (see
 * [FirebaseEmulator.requireOrSkip]).
 */
@RunWith(AndroidJUnit4::class)
class UploadPictureEndToEndTest {

  @get:Rule val composeTestRule = createComposeRule()
  /** Never given an account: it stops the app from opening the real account picker. */
  private val googleAccount = FakeGoogleAccount(ApplicationProvider.getApplicationContext())
  private val steps = E2eSteps(composeTestRule)
  private val runId = UUID.randomUUID().toString().take(8)
  private val caregiver = E2eCaregiver(runId)
  private val upload = E2eUpload(composeTestRule, steps, caregiver)
  private val picture = GalleryPicture(ApplicationProvider.getApplicationContext(), "e2e-$runId")

  /** Sets up the caregiver, adds the picture to the gallery, and opens the app. */
  @Before
  fun setUp() {
    assumeTrue(
        "The system Photo Picker is only guaranteed from Android 13",
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
    )
    caregiver.setUp()
    picture.insert()
    composeTestRule.setContent { AmberAppTheme { AmberApp(credentialManager = googleAccount) } }
  }

  /** Deletes the gallery picture and everything [E2eCaregiver] created. */
  @After
  fun cleanUp() {
    caregiver.runQuietly("the gallery picture") { picture.delete() }
    caregiver.cleanUp()
  }

  /**
   * The caregiver picks a gallery picture and types a description. She tags herself and Tom, then
   * adds Lea through the "+" dialog, which tags her too. She also picks a saved place. The media is
   * stored with all of them.
   */
  @Test
  fun caregiverUploadsAPictureWithPeopleAndAPlace() {
    openUploadPictureAndPick()
    steps.typeInto(UploadPictureScreenTestTags.DESCRIPTION, DESCRIPTION)
    upload.tagPeopleAndAddPerson(NEW_PERSON_NAME)
    upload.pickSavedPlace()

    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.DESCRIPTION)
        .performScrollTo()
        .assert(E2eSteps.hasEditableText(DESCRIPTION))
    upload.assertPeopleAndPlaceSelected()

    val media = upload.uploadAndAwaitStoredMedia(UploadPictureScreenTestTags.UPLOAD_BUTTON)

    val stored = checkNotNull(media as? MediaItem.Picture) { "The media isn't a picture: $media" }
    assertEquals("careCircles/${caregiver.circleId}/media/${stored.id}.jpg", stored.storagePath)
    assertArrayEquals(
        "the gallery picture is in the bucket",
        picture.bytes,
        upload.downloadFromBucket(stored),
    )
    upload.assertStoredWith(stored, DESCRIPTION, NEW_PERSON_NAME)
  }

  /**
   * Goes from the caregiver's home to the Upload Picture screen, picks the gallery picture in the
   * Photo Picker, and waits until the screen shows it.
   */
  private fun openUploadPictureAndPick() {
    steps.waitFor(CaregiverHomeTestTags.TITLE)
    steps.click(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
    steps.click(UploadTestTags.UPLOAD_PICTURE_BUTTON)
    steps.waitFor(UploadPictureScreenTestTags.TITLE)
    steps.click(UploadPictureScreenTestTags.SELECT_PICTURE)
    picture.pickInPhotoPicker(PICKER_TIMEOUT_MILLIS)
    steps.waitFor(UploadPictureScreenTestTags.PICTURE_SELECTED)
    composeTestRule
        .onNodeWithTag(UploadPictureScreenTestTags.PICTURE_SELECTED)
        .performScrollTo()
        .assertIsDisplayed()
  }

  /** Holds the journey's text and timeouts. */
  private companion object {
    const val NEW_PERSON_NAME = "Lea"
    const val DESCRIPTION = "Sunday lunch at Grandma's house with Tom and Lea"
    const val PICKER_TIMEOUT_MILLIS = 15_000L
  }
}
