// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.e2e

import android.Manifest
import android.os.SystemClock
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.se.amber.AmberApp
import com.github.se.amber.data.media.MediaRepositoryProvider
import com.github.se.amber.data.storage.bucketUrl
import com.github.se.amber.model.media.MediaItem
import com.github.se.amber.ui.caregiver.CaregiverHomeTestTags
import com.github.se.amber.ui.caregiver.upload.UploadTestTags
import com.github.se.amber.ui.caregiver.upload.audios.UploadAudioScreenTestTags
import com.github.se.amber.ui.media.audio.AudioRecorderTestTags
import com.github.se.amber.ui.navigation.BottomNavigationMenuTestTags
import com.github.se.amber.ui.navigation.CaregiverTab
import com.github.se.amber.ui.theme.AmberAppTheme
import com.google.firebase.storage.FirebaseStorage
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end journey of a caregiver recording an audio memo and uploading it.
 *
 * The app runs as on a phone, against the Firebase emulators (see [FirebaseEmulator]), and records
 * with the phone's real microphone. [E2eCaregiver] sets up the signed-in caregiver and her circle,
 * so the app opens on her home. The microphone permission is granted before the app starts: the
 * consent dialogs before the system's popup have tests of their own.
 *
 * Tapping Upload puts the memo in the outbox, and a WorkManager job then sends it: the .m4a to
 * Storage, then its details to Firestore. The test waits for it through the app's media repository.
 * It then checks the stored details, that the bucket holds an MP4 audio file sent as `audio/mp4`,
 * and that the phone kept the same file, so the memo plays without downloading it again.
 *
 * What is recorded isn't known in advance (the emulator's microphone may only give silence), so the
 * file is checked by its MP4 header and against the phone's copy, not byte for byte against a known
 * file.
 *
 * Not covered yet: the patient's side and playing the memo back.
 *
 * Skipped when the emulators are not running, unless `requireFirebaseEmulators=true` (see
 * [FirebaseEmulator.requireOrSkip]).
 */
@RunWith(AndroidJUnit4::class)
class UploadAudioEndToEndTest {

  @get:Rule val composeTestRule = createComposeRule()
  /** Never given an account: it stops the app from opening the real account picker. */
  private val googleAccount = FakeGoogleAccount(ApplicationProvider.getApplicationContext())
  private val steps = E2eSteps(composeTestRule)
  private val runId = UUID.randomUUID().toString().take(8)
  private val caregiver = E2eCaregiver(runId)
  private val upload = E2eUpload(composeTestRule, steps, caregiver)

  /** Sets up the caregiver, grants the microphone, and opens the app. */
  @Before
  fun setUp() {
    caregiver.setUp()
    // the test package data is cleared before each test, the permission with it
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        Manifest.permission.RECORD_AUDIO,
    )
    composeTestRule.setContent { AmberAppTheme { AmberApp(credentialManager = googleAccount) } }
  }

  /** Deletes everything [E2eCaregiver] created. */
  @After
  fun cleanUp() {
    caregiver.cleanUp()
  }

  /**
   * The caregiver records a memo and types a description. She tags herself and Tom, then adds Lea
   * through the "+" dialog, which tags her too. She also picks a saved place. The memo is stored
   * with all of them, and its .m4a is in the bucket and on the phone.
   */
  @Test
  fun caregiverRecordsAnAudioMemoWithPeopleAndAPlace() {
    openUploadAudio()
    record()
    typeDescription()
    upload.tagPeopleAndAddPerson(NEW_PERSON_NAME)
    upload.pickSavedPlace()
    upload.assertPeopleAndPlaceSelected()

    val media = upload.uploadAndAwaitStoredMedia(UploadAudioScreenTestTags.UPLOAD_BUTTON)

    val audio = checkNotNull(media as? MediaItem.Audio) { "The media isn't an audio memo: $media" }
    assertEquals("careCircles/${caregiver.circleId}/media/${audio.id}.m4a", audio.storagePath)
    assertTrue(
        "the memo lasts ${audio.durationMs} ms, recorded for $RECORDING_MILLIS ms",
        audio.durationMs >= MIN_DURATION_MILLIS,
    )
    upload.assertStoredWith(audio, DESCRIPTION, NEW_PERSON_NAME)
    assertTheMemoIsInTheBucketAndOnThePhone(audio)
  }

  /** Goes from the caregiver's home to the Upload Audio screen. */
  private fun openUploadAudio() {
    steps.waitFor(CaregiverHomeTestTags.TITLE)
    steps.click(BottomNavigationMenuTestTags.tabTag(CaregiverTab.Upload))
    steps.click(UploadTestTags.UPLOAD_AUDIO_BUTTON)
    steps.waitFor(UploadAudioScreenTestTags.TITLE)
  }

  /**
   * Taps record, speaks for [RECORDING_MILLIS], taps stop, and waits until the screen shows the
   * recording, without an error.
   */
  private fun record() {
    steps.click(UploadAudioScreenTestTags.RECORD_AUDIO)
    steps.waitFor(UploadAudioScreenTestTags.RECORDING)
    SystemClock.sleep(RECORDING_MILLIS)
    steps.click(AudioRecorderTestTags.STOP_BUTTON)
    steps.waitFor(UploadAudioScreenTestTags.AUDIO_RECORDED)
    steps.waitFor(UploadAudioScreenTestTags.RECORDED_INFO)
    composeTestRule
        .onAllNodesWithTag(UploadAudioScreenTestTags.RECORDING_ERROR)
        .assertCountEquals(0)
  }

  /** Types the description and checks the field shows it. */
  private fun typeDescription() {
    steps.typeInto(UploadAudioScreenTestTags.DESCRIPTION, DESCRIPTION)
    composeTestRule
        .onNodeWithTag(UploadAudioScreenTestTags.DESCRIPTION)
        .performScrollTo()
        .assert(E2eSteps.hasEditableText(DESCRIPTION))
  }

  /**
   * Checks the bucket holds an MP4 audio file, sent as `audio/mp4` as the Storage rules require.
   * Then checks the phone kept the same file: with the bucket's copy deleted, the app's media
   * repository still gives it, so the memo plays without downloading it again.
   *
   * @param audio the stored memo
   */
  private fun assertTheMemoIsInTheBucketAndOnThePhone(audio: MediaItem.Audio) {
    val inBucket = upload.downloadFromBucket(audio)
    assertTrue(
        "the bucket's file is too short to be an MP4: ${inBucket.size} bytes",
        inBucket.size > MP4_HEADER_BYTES,
    )
    assertEquals(
        MP4_FILE_TYPE_BOX,
        String(inBucket, MP4_BOX_SIZE_BYTES, MP4_FILE_TYPE_BOX.length, Charsets.US_ASCII),
    )
    val metadata = runBlocking {
      FirebaseStorage.getInstance(bucketUrl(caregiver.bucket))
          .reference
          .child(audio.storagePath)
          .metadata
          .await()
    }
    assertEquals("audio/mp4", metadata.contentType)

    EmulatorAdmin.deleteBucketFiles(caregiver.bucket)
    val onPhone = runBlocking {
      MediaRepositoryProvider.default.repository
          .getFile(upload.circle(), audio)
          .getOrThrow()
          .readBytes()
    }
    assertArrayEquals("the phone kept the memo it sent", inBucket, onPhone)
  }

  /** Holds the journey's text and durations. */
  private companion object {
    const val NEW_PERSON_NAME = "Lea"
    const val DESCRIPTION = "Grandma singing Tom's lullaby with Lea at Grandma's house"
    const val RECORDING_MILLIS = 2_000L
    // the duration is measured from the recorder's start to its stop: about RECORDING_MILLIS
    const val MIN_DURATION_MILLIS = 1_000L
    // An MP4 file starts with the size of its first box, on 4 bytes. Then comes the type of
    // that box, "ftyp", which says the file is an MP4.
    const val MP4_BOX_SIZE_BYTES = 4
    const val MP4_FILE_TYPE_BOX = "ftyp"
    const val MP4_HEADER_BYTES = MP4_BOX_SIZE_BYTES + MP4_FILE_TYPE_BOX.length
  }
}
