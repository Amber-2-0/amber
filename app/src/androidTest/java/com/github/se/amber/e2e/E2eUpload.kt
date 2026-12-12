// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import com.github.se.amber.data.connectivity.AlwaysOnlineMonitor
import com.github.se.amber.data.media.FirebaseMediaFileStorage
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.caregiver.CaregiverHomeTestTags
import com.github.se.amber.ui.caregiver.upload.media.AddPersonDialogTestTags
import com.github.se.amber.ui.caregiver.upload.media.DisplayWhoIsInvolvedTestTags
import com.github.se.amber.ui.common.location.LocationFieldTestTags
import java.io.File
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals

/**
 * The steps the upload screens share, on the app's own screens, for a caregiver set up by
 * [E2eCaregiver]: tagging people, picking her saved place, and waiting for the background send to
 * store the media.
 *
 * The picture and audio screens show the same people chips, "+" dialog and location, so their
 * end-to-end tests fill them the same way.
 *
 * @param rule the compose rule the app runs in
 * @param steps the steps to take, on [rule]
 * @param caregiver the signed-in caregiver, already set up
 */
class E2eUpload(
    private val rule: ComposeContentTestRule,
    private val steps: E2eSteps,
    private val caregiver: E2eCaregiver,
) {

  /**
   * Tags the caregiver and Tom, then adds [newPersonName] through the "+" dialog, which tags them
   * too, and waits for their chip.
   *
   * @param newPersonName the first name of the person to add to the circle
   */
  fun tagPeopleAndAddPerson(newPersonName: String) {
    steps.click(DisplayWhoIsInvolvedTestTags.personInvolved(caregiver.uid))
    steps.click(DisplayWhoIsInvolvedTestTags.personInvolved(caregiver.tom.id))
    steps.click(DisplayWhoIsInvolvedTestTags.ADD_PERSON)
    steps.typeInto(AddPersonDialogTestTags.FIRST_NAME, newPersonName)
    steps.click(AddPersonDialogTestTags.SAVE)
    // the person is saved in the circle, then shown as a chip, already selected
    steps.waitForNode(
        hasText(newPersonName) and isSelected(),
        "the selected chip of $newPersonName",
    )
  }

  /** Picks the caregiver's saved place as the media's place. */
  fun pickSavedPlace() {
    steps.click(LocationFieldTestTags.SAVED_PLACE)
  }

  /** Checks the caregiver's and Tom's chips and the saved place's chip are selected. */
  fun assertPeopleAndPlaceSelected() {
    assertSelected(DisplayWhoIsInvolvedTestTags.personInvolved(caregiver.uid), E2eCaregiver.NAME)
    assertSelected(
        DisplayWhoIsInvolvedTestTags.personInvolved(caregiver.tom.id),
        E2eCaregiver.PERSON_NAME,
    )
    assertSelected(LocationFieldTestTags.SAVED_PLACE, E2eCaregiver.PLACE_NAME)
  }

  /**
   * Taps [uploadButtonTag], waits for the caregiver's home, then waits for the background send to
   * store the media, reading it through the app's media repository. Checks it is by the caregiver
   * and dated this year.
   *
   * @param uploadButtonTag the test tag of the screen's upload button
   * @return the stored media
   */
  fun uploadAndAwaitStoredMedia(uploadButtonTag: String): MediaItem {
    steps.click(uploadButtonTag)
    steps.waitFor(CaregiverHomeTestTags.TITLE)

    val media = runBlocking {
      withTimeout(SEND_TIMEOUT_MILLIS.milliseconds) {
        // the approved media are those in Firestore: the send is over once one shows
        MediaRepositoryProvider.default.repository.observeApprovedMedia(caregiver.circleId).first {
          it.isNotEmpty()
        }
      }
    }
    val stored = media.single()
    assertEquals(caregiver.uid, stored.authorId)
    assertEquals(LocalDate.now().year, stored.date?.year)
    return stored
  }

  /**
   * Checks [media] holds what the caregiver chose: [description], herself, Tom and [newPersonName],
   * and her saved place.
   *
   * @param media the stored media
   * @param description the description she typed
   * @param newPersonName the first name of the person she added with the "+" dialog
   */
  fun assertStoredWith(media: MediaItem, description: String, newPersonName: String) {
    val newPerson = circle().people.values.single { it.firstName == newPersonName }
    assertEquals(description, media.description)
    assertEquals(
        setOf(caregiver.uid, caregiver.tom.id, newPerson.id),
        media.shownIds.toSet(),
    )
    assertEquals(
        caregiver.savedPlace.location.copy(placeName = E2eCaregiver.PLACE_NAME),
        media.location,
    )
  }

  /**
   * Downloads [media]'s file from the circle's bucket, with the app's Storage code.
   *
   * @param media the stored media, with a file
   * @return the bytes in the bucket
   */
  fun downloadFromBucket(media: MediaItem): ByteArray {
    val file = File.createTempFile("e2e-", ".${media.storagePath.substringAfterLast('.')}")
    try {
      runBlocking {
        FirebaseMediaFileStorage(AlwaysOnlineMonitor).download(circle(), media.storagePath, file)
      }
      return file.readBytes()
    } finally {
      file.delete()
    }
  }

  /** The caregiver's circle, as stored now. */
  fun circle(): CareCircle = runBlocking {
    caregiver.circleRepository.getCircle(caregiver.circleId).getOrThrow()
  }

  /**
   * Checks a chip (a person or a saved place) shows its name and is selected.
   *
   * @param tag the chip's test tag
   * @param name the name the chip shows
   */
  private fun assertSelected(tag: String, name: String) {
    rule.onNodeWithTag(tag).performScrollTo().assertIsSelected().assert(hasText(name))
  }

  /** Holds the upload's timeouts. */
  private companion object {
    // the send is a WorkManager job: it uploads the file, then creates the document
    const val SEND_TIMEOUT_MILLIS = 60_000L
  }
}
