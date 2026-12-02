// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import com.github.se.amber.R
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePhotoTest {
  @get:Rule val folder = TemporaryFolder()

  private val photos = FakePersonPhotoRepository()
  private val camera = FakeCapturedPictureSource()

  // ---------- Gallery ----------

  @Test
  fun aChosenPictureIsSavedAndShown() = runTest {
    val file = folder.newFile("chosen.jpg")
    val profilePhoto = profilePhoto { img(file) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    assertEquals(file.path, profilePhoto.state.value.previewPath)
    assertFalse(profilePhoto.state.value.busy)
    assertNull(profilePhoto.state.value.errorRes)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
  }

  @Test
  fun aSecondChoiceReplacesThePreviewAndDeletesTheFirstFile() = runTest {
    val first = folder.newFile("first.jpg")
    val second = folder.newFile("second.jpg")
    val profilePhoto = profilePhoto { uri -> img(if (uri.endsWith("1")) first else second) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    profilePhoto.choose("content://gallery/2")
    advanceUntilIdle()
    assertEquals(second.path, profilePhoto.state.value.previewPath)
    assertFalse(first.exists())
    assertTrue(second.exists())
    assertEquals(listOf("savePendingPhoto", "savePendingPhoto"), photos.calls)
  }

  @Test
  fun choosingTheSameFileAgainKeepsIt() = runTest {
    val same = folder.newFile("same.jpg")
    val profilePhoto = profilePhoto { img(same) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    profilePhoto.choose("content://gallery/2")
    advanceUntilIdle()
    assertTrue(same.exists())
    assertEquals(same.path, profilePhoto.state.value.previewPath)
  }

  @Test
  fun aChoiceWhileBusyIsIgnored() = runTest {
    val file = folder.newFile("busy.jpg")
    val gate = CompletableDeferred<PickedImage>()
    var reads = 0
    val profilePhoto = profilePhoto {
      reads++
      gate.await()
    }
    profilePhoto.choose("content://gallery/1")
    assertTrue(profilePhoto.state.value.busy)
    profilePhoto.choose("content://gallery/2")
    gate.complete(img(file))
    advanceUntilIdle()
    assertEquals(1, reads)
    assertEquals(file.path, profilePhoto.state.value.previewPath)
    assertFalse(profilePhoto.state.value.busy)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
  }

  @Test
  fun aRejectedChoiceKeepsThePreviousPreviewAndDeletesTheRejectedFile() = runTest {
    val kept = folder.newFile("kept.jpg")
    val rejected = folder.newFile("rejected.jpg")
    val profilePhoto = profilePhoto { uri -> img(if (uri.endsWith("1")) kept else rejected) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    photos.error = PersonPhotoError.CannotPreparePhoto
    profilePhoto.choose("content://gallery/2")
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorCannotPreparePhoto, profilePhoto.state.value.errorRes)
    assertEquals(kept.path, profilePhoto.state.value.previewPath)
    assertTrue(kept.exists())
    assertFalse(rejected.exists())
    assertFalse(profilePhoto.state.value.busy)
  }

  @Test
  fun aRejectedChoiceOfTheCurrentFileDoesNotDeleteIt() = runTest {
    val current = folder.newFile("current.jpg")
    val profilePhoto = profilePhoto { img(current) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    photos.error = PersonPhotoError.Network
    profilePhoto.choose("content://gallery/2")
    advanceUntilIdle()
    assertTrue(current.exists())
    assertEquals(current.path, profilePhoto.state.value.previewPath)
    assertEquals(R.string.createProfileErrorPhoto, profilePhoto.state.value.errorRes)
  }

  @Test
  fun aFailedFirstChoiceShowsTheGenericMessageAndClearErrorRemovesIt() = runTest {
    val file = folder.newFile("generic.jpg")
    photos.error = PersonPhotoError.Network
    val profilePhoto = profilePhoto { img(file) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, profilePhoto.state.value.errorRes)
    assertNull(profilePhoto.state.value.previewPath)
    assertFalse(file.exists())
    profilePhoto.clearError()
    assertNull(profilePhoto.state.value.errorRes)
  }

  @Test
  fun anUnreadableChoiceSetsTheMessageAndNoPreview() = runTest {
    val profilePhoto = profilePhoto { throw IOException("unreadable") }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, profilePhoto.state.value.errorRes)
    assertNull(profilePhoto.state.value.previewPath)
    assertFalse(profilePhoto.state.value.busy)
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun aCancelledChoiceClearsBusyWithoutAMessage() = runTest {
    val profilePhoto =
        ProfilePhoto(
            photos = photos,
            gallery = SelectedPictureReader { throw CancellationException("stop") },
            camera = camera,
            scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    assertNull(profilePhoto.state.value.errorRes)
    assertFalse(profilePhoto.state.value.busy)
  }

  // ---------- Camera ----------

  @Test
  fun takeEmitsACaptureRequestAndStaysBusyUntilTheResult() = runTest {
    val profilePhoto = profilePhoto()
    val requests = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      profilePhoto.captureRequests.collect { requests += it }
    }
    profilePhoto.take()
    assertTrue(profilePhoto.state.value.busy)
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), requests)
    assertTrue(profilePhoto.state.value.busy)
    assertEquals(listOf<String?>(null), camera.kept)
  }

  @Test
  fun aSavedCaptureBecomesThePreview() = runTest {
    val file = folder.newFile("capture.jpg")
    camera.files["content://capture/1"] = file
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    assertEquals(file.path, profilePhoto.state.value.previewPath)
    assertFalse(profilePhoto.state.value.busy)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
    assertTrue(camera.discarded.isEmpty())
  }

  @Test
  fun aSecondCaptureKeepsTheFirstUriWhileTakingAndThenDiscardsIt() = runTest {
    val first = folder.newFile("first-capture.jpg")
    val second = folder.newFile("second-capture.jpg")
    camera.files["content://capture/1"] = first
    camera.files["content://capture/2"] = second
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    profilePhoto.take()
    advanceUntilIdle()
    assertEquals(listOf<String?>(null, "content://capture/1"), camera.kept)
    profilePhoto.onCaptureResult(saved = true)
    advanceUntilIdle()
    assertEquals(second.path, profilePhoto.state.value.previewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(first.exists())
  }

  @Test
  fun aCancelledCaptureIsDiscardedAndThePreviewStays() = runTest {
    val file = folder.newFile("kept-capture.jpg")
    camera.files["content://capture/1"] = file
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    capture(profilePhoto, saved = false)
    assertEquals(listOf("content://capture/2"), camera.discarded)
    assertEquals(file.path, profilePhoto.state.value.previewPath)
    assertFalse(profilePhoto.state.value.busy)
    assertTrue(file.exists())
  }

  @Test
  fun takeIsIgnoredWhileBusy() = runTest {
    val gate = CompletableDeferred<Unit>()
    camera.createGate = gate
    val profilePhoto = profilePhoto()
    profilePhoto.take()
    profilePhoto.take()
    advanceUntilIdle()
    assertEquals(1, camera.kept.size)
    assertTrue(profilePhoto.state.value.busy)
    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(1, camera.kept.size)
  }

  @Test
  fun aResultWithoutARequestIsIgnored() = runTest {
    val profilePhoto = profilePhoto()
    profilePhoto.onCaptureResult(saved = true)
    profilePhoto.onCaptureResult(saved = false)
    advanceUntilIdle()
    assertTrue(photos.calls.isEmpty())
    assertTrue(camera.discarded.isEmpty())
    assertFalse(profilePhoto.state.value.busy)
  }

  @Test
  fun aResultIsHandledOnlyOncePerRequest() = runTest {
    val file = folder.newFile("once.jpg")
    camera.files["content://capture/1"] = file
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    profilePhoto.onCaptureResult(saved = true)
    advanceUntilIdle()
    assertEquals(listOf("savePendingPhoto"), photos.calls)
  }

  @Test
  fun aCaptureThatCannotBeCreatedShowsTheGenericMessage() = runTest {
    camera.failCreate = IOException("full")
    val profilePhoto = profilePhoto()
    profilePhoto.take()
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, profilePhoto.state.value.errorRes)
    assertFalse(profilePhoto.state.value.busy)
    profilePhoto.onCaptureResult(saved = true)
    advanceUntilIdle()
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun aCancelledPrepareClearsBusyWithoutAMessage() = runTest {
    camera.failCreate = CancellationException("stop")
    val profilePhoto =
        ProfilePhoto(
            photos = photos,
            gallery = SelectedPictureReader { error("unused") },
            camera = camera,
            scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
    profilePhoto.take()
    advanceUntilIdle()
    assertFalse(profilePhoto.state.value.busy)
    assertNull(profilePhoto.state.value.errorRes)
  }

  @Test
  fun anUnreadableCaptureIsDiscardedWithTheGenericMessage() = runTest {
    camera.failRead = true
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    assertEquals(R.string.createProfileErrorPhoto, profilePhoto.state.value.errorRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(profilePhoto.state.value.previewPath)
    assertFalse(profilePhoto.state.value.busy)
  }

  @Test
  fun aRejectedCaptureIsDiscardedAndClearErrorRemovesTheMessage() = runTest {
    photos.error = PersonPhotoError.CannotPreparePhoto
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    assertEquals(R.string.createProfileErrorCannotPreparePhoto, profilePhoto.state.value.errorRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(profilePhoto.state.value.previewPath)
    profilePhoto.clearError()
    assertNull(profilePhoto.state.value.errorRes)
  }

  @Test
  fun aFailureWhileReleasingThePreviousCaptureKeepsThePreview() = runTest {
    val first = folder.newFile("first-release.jpg")
    val second = folder.newFile("second-release.jpg")
    camera.files["content://capture/1"] = first
    camera.files["content://capture/2"] = second
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    camera.failDiscard = IOException("busy")
    capture(profilePhoto, saved = true)
    assertEquals(second.path, profilePhoto.state.value.previewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertEquals(R.string.createProfileErrorPhoto, profilePhoto.state.value.errorRes)
    assertFalse(profilePhoto.state.value.busy)
  }

  @Test
  fun anUnavailableCameraShowsTheCameraMessageAndDiscardsTheCapture() = runTest {
    val profilePhoto = profilePhoto()
    profilePhoto.take()
    advanceUntilIdle()
    profilePhoto.onCameraUnavailable()
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorCamera, profilePhoto.state.value.errorRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(profilePhoto.state.value.busy)
  }

  @Test
  fun anUnavailableCameraBeforeTheCaptureIsReadyClearsBusy() = runTest {
    val gate = CompletableDeferred<Unit>()
    camera.createGate = gate
    val profilePhoto = profilePhoto()
    profilePhoto.take()
    advanceUntilIdle()
    assertTrue(profilePhoto.state.value.busy)
    profilePhoto.onCameraUnavailable()
    assertEquals(R.string.createProfileErrorCamera, profilePhoto.state.value.errorRes)
    assertFalse(profilePhoto.state.value.busy)
    assertTrue(camera.discarded.isEmpty())
    gate.complete(Unit)
    advanceUntilIdle()
  }

  // ---------- Both ----------

  @Test
  fun aChoiceAfterACaptureDeletesTheCaptureAndTheNextTakeKeepsNothing() = runTest {
    val capture = folder.newFile("capture-then-gallery.jpg")
    val chosen = folder.newFile("gallery-after-capture.jpg")
    camera.files["content://capture/1"] = capture
    val profilePhoto = profilePhoto { img(chosen) }
    capture(profilePhoto, saved = true)
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    assertEquals(chosen.path, profilePhoto.state.value.previewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(capture.exists())
    profilePhoto.take()
    advanceUntilIdle()
    assertEquals(listOf<String?>(null, null), camera.kept)
  }

  @Test
  fun aCaptureAfterAChoiceDeletesTheChosenFile() = runTest {
    val chosen = folder.newFile("gallery-then-capture.jpg")
    val capture = folder.newFile("capture-after-gallery.jpg")
    camera.files["content://capture/1"] = capture
    val profilePhoto = profilePhoto { img(chosen) }
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    capture(profilePhoto, saved = true)
    assertEquals(capture.path, profilePhoto.state.value.previewPath)
    assertFalse(chosen.exists())
    assertTrue(camera.discarded.isEmpty())
  }

  @Test
  fun releaseDiscardsTheCapturesAndDeletesThePreview() = runTest {
    val first = folder.newFile("release-first.jpg")
    camera.files["content://capture/1"] = first
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    profilePhoto.take()
    advanceUntilIdle()
    profilePhoto.release(CoroutineScope(StandardTestDispatcher(testScheduler)))
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
    assertFalse(first.exists())
  }

  @Test
  fun releaseDiscardsASavedCaptureOnlyOnce() = runTest {
    val file = folder.newFile("release-once.jpg")
    camera.files["content://capture/1"] = file
    val profilePhoto = profilePhoto()
    capture(profilePhoto, saved = true)
    profilePhoto.release(CoroutineScope(StandardTestDispatcher(testScheduler)))
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun releaseDeletesAChosenPreviewAndDoesNothingWhenThereIsNone() = runTest {
    val file = folder.newFile("release-gallery.jpg")
    val profilePhoto = profilePhoto { img(file) }
    val cleanup = CoroutineScope(StandardTestDispatcher(testScheduler))
    profilePhoto.release(cleanup)
    advanceUntilIdle()
    assertTrue(file.exists())
    profilePhoto.choose("content://gallery/1")
    advanceUntilIdle()
    profilePhoto.release(cleanup)
    advanceUntilIdle()
    assertFalse(file.exists())
    assertTrue(camera.discarded.isEmpty())
  }

  /** Takes a picture and delivers the camera result, running everything to the end. */
  private fun TestScope.capture(profilePhoto: ProfilePhoto, saved: Boolean) {
    profilePhoto.take()
    advanceUntilIdle()
    profilePhoto.onCaptureResult(saved)
    advanceUntilIdle()
  }

  /** A [ProfilePhoto] on this test scope that reads gallery pictures with [read]. */
  private fun TestScope.profilePhoto(
      read: suspend (String) -> PickedImage = { error("No gallery picture") }
  ) =
      ProfilePhoto(
          photos = photos,
          gallery = SelectedPictureReader { uri -> read(uri) },
          camera = camera,
          scope = this,
          ioDispatcher = StandardTestDispatcher(testScheduler),
      )

  private fun img(file: File) = PickedImage(file, TEST_PICKED_IMAGE_SIDE, TEST_PICKED_IMAGE_SIDE)
}
