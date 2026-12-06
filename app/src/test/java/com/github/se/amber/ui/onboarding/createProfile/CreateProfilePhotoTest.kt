// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createProfile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.github.se.amber.R
import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PersonPhotoRepository
import com.github.se.amber.data.media.picture.PickedImage
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.model.circle.CareCircle
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Photo behaviour of [CreateProfileViewModel]: the busy flag, the toast, and which files are kept.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateProfilePhotoTest {
  @get:Rule val folder = TemporaryFolder()

  private val photos = FakePersonPhotoRepository()
  private val camera = FakeCapturedPictureSource()

  // ---------- Gallery ----------

  @Test
  fun aChosenPictureIsSavedAndShown() = photoTest {
    val file = folder.newFile("chosen.jpg")
    val vm = photoViewModel { pickedImage(file) }
    choose(vm, "content://gallery/1")
    assertEquals(file.path, vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertNull(vm.uiState.value.photoErrorMsgRes)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
  }

  @Test
  fun aSecondChoiceReplacesThePreviewAndDeletesTheFirstFile() = photoTest {
    val first = folder.newFile("first.jpg")
    val second = folder.newFile("second.jpg")
    val vm = photoViewModel { uri -> pickedImage(if (uri.endsWith("1")) first else second) }
    choose(vm, "content://gallery/1")
    choose(vm, "content://gallery/2")
    assertEquals(second.path, vm.uiState.value.photoPreviewPath)
    assertFalse(first.exists())
    assertTrue(second.exists())
    assertEquals(listOf("savePendingPhoto", "savePendingPhoto"), photos.calls)
  }

  @Test
  fun choosingTheSameFileAgainKeepsIt() = photoTest {
    val same = folder.newFile("same.jpg")
    val vm = photoViewModel { pickedImage(same) }
    choose(vm, "content://gallery/1")
    choose(vm, "content://gallery/2")
    assertTrue(same.exists())
    assertEquals(same.path, vm.uiState.value.photoPreviewPath)
  }

  @Test
  fun aChoiceWhileBusyIsIgnored() = photoTest {
    val file = folder.newFile("busy.jpg")
    val gate = CompletableDeferred<PickedImage>()
    var reads = 0
    val vm = photoViewModel {
      reads++
      gate.await()
    }
    assertTrue(vm.onOpenGallery())
    vm.onGalleryResult("content://gallery/1")
    assertTrue(vm.uiState.value.isPhotoBusy)
    assertFalse(vm.onOpenGallery())
    gate.complete(pickedImage(file))
    advanceUntilIdle()
    assertEquals(1, reads)
    assertEquals(file.path, vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
  }

  @Test
  fun aDismissedGalleryClearsBusyWithoutSaving() = photoTest {
    val vm = photoViewModel()
    assertTrue(vm.onOpenGallery())
    assertTrue(vm.uiState.value.isPhotoBusy)
    vm.onGalleryResult(null)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertNull(vm.uiState.value.photoPreviewPath)
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun anUnavailableGalleryClearsBusyWithoutAMessage() = photoTest {
    val vm = photoViewModel()
    assertTrue(vm.onOpenGallery())
    vm.onGalleryUnavailable()
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertNull(vm.uiState.value.photoErrorMsgRes)
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun aRejectedChoiceKeepsThePreviousPreviewAndDeletesTheRejectedFile() = photoTest {
    val kept = folder.newFile("kept.jpg")
    val rejected = folder.newFile("rejected.jpg")
    val vm = photoViewModel { uri -> pickedImage(if (uri.endsWith("1")) kept else rejected) }
    choose(vm, "content://gallery/1")
    photos.error = PersonPhotoError.CannotPreparePhoto
    choose(vm, "content://gallery/2")
    assertEquals(
        R.string.createProfileErrorCannotPreparePhoto,
        vm.uiState.value.photoErrorMsgRes,
    )
    assertEquals(kept.path, vm.uiState.value.photoPreviewPath)
    assertTrue(kept.exists())
    assertFalse(rejected.exists())
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun aRejectedChoiceOfTheCurrentFileDoesNotDeleteIt() = photoTest {
    val current = folder.newFile("current.jpg")
    val vm = photoViewModel { pickedImage(current) }
    choose(vm, "content://gallery/1")
    photos.error = PersonPhotoError.Network
    choose(vm, "content://gallery/2")
    assertTrue(current.exists())
    assertEquals(current.path, vm.uiState.value.photoPreviewPath)
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.photoErrorMsgRes)
  }

  @Test
  fun aFailedFirstChoiceShowsTheGenericMessageAndClearErrorRemovesIt() = photoTest {
    val file = folder.newFile("generic.jpg")
    photos.error = PersonPhotoError.Network
    val vm = photoViewModel { pickedImage(file) }
    choose(vm, "content://gallery/1")
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.photoErrorMsgRes)
    assertNull(vm.uiState.value.photoPreviewPath)
    assertFalse(file.exists())
    vm.clearPhotoErrorMsg()
    assertNull(vm.uiState.value.photoErrorMsgRes)
  }

  @Test
  fun anUnreadableChoiceSetsTheMessageAndNoPreview() = photoTest {
    val vm = photoViewModel { throw IOException("unreadable") }
    choose(vm, "content://gallery/1")
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.photoErrorMsgRes)
    assertNull(vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun aCancelledChoiceClearsBusyWithoutAMessage() = photoTest {
    val vm = photoViewModel { throw CancellationException("stop") }
    choose(vm, "content://gallery/1")
    assertNull(vm.uiState.value.photoErrorMsgRes)
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  // ---------- Camera ----------

  @Test
  fun takeEmitsACaptureRequestAndStaysBusyUntilTheResult() = photoTest {
    val vm = photoViewModel()
    val requests = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      vm.captureRequests.collect { requests += it }
    }
    vm.onTakePhoto()
    assertTrue(vm.uiState.value.isPhotoBusy)
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), requests)
    assertTrue(vm.uiState.value.isPhotoBusy)
    assertEquals(listOf<String?>(null), camera.kept)
  }

  @Test
  fun aSavedCaptureBecomesThePreview() = photoTest {
    val file = folder.newFile("capture.jpg")
    camera.files["content://capture/1"] = file
    val vm = photoViewModel()
    capture(vm, saved = true)
    assertEquals(file.path, vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
    assertTrue(camera.discarded.isEmpty())
  }

  @Test
  fun aSecondCaptureKeepsTheFirstUriWhileTakingAndThenDiscardsIt() = photoTest {
    val first = folder.newFile("first-capture.jpg")
    val second = folder.newFile("second-capture.jpg")
    camera.files["content://capture/1"] = first
    camera.files["content://capture/2"] = second
    val vm = photoViewModel()
    capture(vm, saved = true)
    vm.onTakePhoto()
    advanceUntilIdle()
    assertEquals(listOf<String?>(null, "content://capture/1"), camera.kept)
    vm.onPictureCaptured("content://capture/2")
    advanceUntilIdle()
    assertEquals(second.path, vm.uiState.value.photoPreviewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(first.exists())
  }

  @Test
  fun aCancelledCaptureIsDiscardedAndThePreviewStays() = photoTest {
    val file = folder.newFile("kept-capture.jpg")
    camera.files["content://capture/1"] = file
    val vm = photoViewModel()
    capture(vm, saved = true)
    capture(vm, saved = false)
    assertEquals(listOf("content://capture/2"), camera.discarded)
    assertEquals(file.path, vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertTrue(file.exists())
  }

  @Test
  fun takeIsIgnoredWhileBusy() = photoTest {
    val gate = CompletableDeferred<Unit>()
    camera.createGate = gate
    val vm = photoViewModel()
    vm.onTakePhoto()
    vm.onTakePhoto()
    advanceUntilIdle()
    assertEquals(1, camera.kept.size)
    assertTrue(vm.uiState.value.isPhotoBusy)
    assertFalse(vm.onOpenGallery())
    gate.complete(Unit)
    advanceUntilIdle()
    assertEquals(1, camera.kept.size)
  }

  @Test
  fun aCaptureThatCannotBeCreatedShowsTheGenericMessage() = photoTest {
    camera.failCreate = IOException("full")
    val vm = photoViewModel()
    vm.onTakePhoto()
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.photoErrorMsgRes)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertTrue(photos.calls.isEmpty())
  }

  @Test
  fun aCancelledPrepareClearsBusyWithoutAMessage() = photoTest {
    camera.failCreate = CancellationException("stop")
    val vm = photoViewModel()
    vm.onTakePhoto()
    advanceUntilIdle()
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertNull(vm.uiState.value.photoErrorMsgRes)
  }

  @Test
  fun anUnreadableCaptureIsDiscardedWithTheGenericMessage() = photoTest {
    camera.failRead = true
    val vm = photoViewModel()
    capture(vm, saved = true)
    assertEquals(R.string.createProfileErrorPhoto, vm.uiState.value.photoErrorMsgRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun aRejectedCaptureIsDiscardedAndClearErrorRemovesTheMessage() = photoTest {
    photos.error = PersonPhotoError.CannotPreparePhoto
    val vm = photoViewModel()
    capture(vm, saved = true)
    assertEquals(
        R.string.createProfileErrorCannotPreparePhoto,
        vm.uiState.value.photoErrorMsgRes,
    )
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.photoPreviewPath)
    vm.clearPhotoErrorMsg()
    assertNull(vm.uiState.value.photoErrorMsgRes)
  }

  @Test
  fun aFailureWhileReleasingThePreviousCaptureKeepsThePreview() = photoTest {
    val first = folder.newFile("first-release.jpg")
    val second = folder.newFile("second-release.jpg")
    camera.files["content://capture/1"] = first
    camera.files["content://capture/2"] = second
    val vm = photoViewModel()
    capture(vm, saved = true)
    camera.failDiscard = IOException("busy")
    capture(vm, saved = true)
    assertEquals(second.path, vm.uiState.value.photoPreviewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(vm.uiState.value.photoErrorMsgRes)
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun anUnavailableCameraShowsTheCameraMessageAndDiscardsTheCapture() = photoTest {
    val vm = photoViewModel()
    vm.onTakePhoto()
    advanceUntilIdle()
    vm.onCameraUnavailable("content://capture/1")
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorCamera, vm.uiState.value.photoErrorMsgRes)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  // ---------- Both ----------

  @Test
  fun aChoiceAfterACaptureDeletesTheCaptureAndTheNextTakeKeepsNothing() = photoTest {
    val capture = folder.newFile("capture-then-gallery.jpg")
    val chosen = folder.newFile("gallery-after-capture.jpg")
    camera.files["content://capture/1"] = capture
    val vm = photoViewModel { pickedImage(chosen) }
    capture(vm, saved = true)
    choose(vm, "content://gallery/1")
    assertEquals(chosen.path, vm.uiState.value.photoPreviewPath)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(capture.exists())
    vm.onTakePhoto()
    advanceUntilIdle()
    assertEquals(listOf<String?>(null, null), camera.kept)
  }

  @Test
  fun aCaptureAfterAChoiceDeletesTheChosenFile() = photoTest {
    val chosen = folder.newFile("gallery-then-capture.jpg")
    val captureFile = folder.newFile("capture-after-gallery.jpg")
    camera.files["content://capture/1"] = captureFile
    val vm = photoViewModel { pickedImage(chosen) }
    choose(vm, "content://gallery/1")
    capture(vm, saved = true)
    assertEquals(captureFile.path, vm.uiState.value.photoPreviewPath)
    assertFalse(chosen.exists())
    assertTrue(camera.discarded.isEmpty())
  }

  @Test
  fun releaseDiscardsTheCapturesAndDeletesThePreview() = photoTest {
    val first = folder.newFile("release-first.jpg")
    camera.files["content://capture/1"] = first
    val vm = photoViewModel()
    capture(vm, saved = true)
    vm.onTakePhoto()
    advanceUntilIdle()
    release(vm)
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
    assertFalse(first.exists())
  }

  @Test
  fun releaseDiscardsASavedCaptureOnlyOnce() = photoTest {
    val file = folder.newFile("release-once.jpg")
    camera.files["content://capture/1"] = file
    val vm = photoViewModel()
    capture(vm, saved = true)
    release(vm)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun releaseDeletesAChosenPreviewAndDoesNothingWhenThereIsNone() = photoTest {
    val file = folder.newFile("release-gallery.jpg")
    val untouched = photoViewModel { pickedImage(file) }
    release(untouched)
    assertTrue(file.exists())
    assertTrue(camera.discarded.isEmpty())

    val vm = photoViewModel { pickedImage(file) }
    choose(vm, "content://gallery/1")
    release(vm)
    assertFalse(file.exists())
    assertTrue(camera.discarded.isEmpty())
  }

  // ---------- Pending photo after a relaunch ----------

  @Test
  fun aPendingPhotoFromBeforeARelaunchIsShown() = photoTest {
    val pendingFile = folder.newFile("pending.jpg")
    photos.pendingPhoto = pendingFile

    val vm = photoViewModel()

    assertEquals(pendingFile.path, vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun leavingTheScreenKeepsThePendingPhotoForTheUpload() = photoTest {
    val pendingFile = folder.newFile("pending.jpg")
    photos.pendingPhoto = pendingFile
    val vm = photoViewModel()

    release(vm)
    photos.uploadPendingPhoto(CareCircle(id = "c1", storageBucket = "bucket-c1"))

    assertTrue(pendingFile.exists())
    assertEquals(mapOf("pending" to "careCircles/c1/people/pending/1.jpg"), photos.photos["c1"])
  }

  @Test
  fun removingThePhotoShowsTheInitialAndNothingIsUploaded() = photoTest {
    val pendingFile = folder.newFile("pending.jpg")
    photos.pendingPhoto = pendingFile
    val vm = photoViewModel()

    vm.onRemovePhoto()
    assertTrue(vm.uiState.value.isPhotoBusy)
    advanceUntilIdle()
    photos.uploadPendingPhoto(CareCircle(id = "c1", storageBucket = "bucket-c1"))

    assertNull(vm.uiState.value.photoPreviewPath)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertNull(photos.pendingPhoto)
    assertNull(photos.photos["c1"])
    assertEquals(listOf("removePendingPhoto", "uploadPendingPhoto c1"), photos.calls)
  }

  @Test
  fun aFailedRemoveKeepsThePhotoAndShowsTheRemoveMessage() = photoTest {
    val pendingFile = folder.newFile("pending.jpg")
    photos.pendingPhoto = pendingFile
    val vm = photoViewModel()
    photos.error = PersonPhotoError.Network

    vm.onRemovePhoto()
    advanceUntilIdle()

    assertEquals(pendingFile.path, vm.uiState.value.photoPreviewPath)
    assertEquals(R.string.createProfileErrorRemovePhoto, vm.uiState.value.photoErrorMsgRes)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertTrue(pendingFile.exists())
  }

  @Test
  fun aPendingPhotoThatCannotBeReadKeepsTheInitial() = photoTest {
    val failing =
        object : PersonPhotoRepository by photos {
          override suspend fun pendingPhoto(): File? = throw IOException("disk")
        }

    val vm = photoViewModel(repository = failing)

    assertNull(vm.uiState.value.photoPreviewPath)
    assertNull(vm.uiState.value.photoErrorMsgRes)
    assertFalse(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun aCancelledPendingReadShowsNothingAndPhotosStillWork() = photoTest {
    val file = folder.newFile("chosen.jpg")
    val cancelled =
        object : PersonPhotoRepository by photos {
          override suspend fun pendingPhoto(): File? = throw CancellationException("stop")
        }
    val vm = photoViewModel(repository = cancelled) { pickedImage(file) }
    assertNull(vm.uiState.value.photoPreviewPath)

    choose(vm, "content://gallery/1")

    assertEquals(file.path, vm.uiState.value.photoPreviewPath)
  }

  @Test
  fun aPhotoPickedBeforeThePendingReadEndsStaysShown() = photoTest {
    val chosen = folder.newFile("chosen.jpg")
    val pendingFile = folder.newFile("pending.jpg")
    val readGate = CompletableDeferred<File?>()
    val slowRead =
        object : PersonPhotoRepository by photos {
          override suspend fun pendingPhoto(): File? = readGate.await()
        }
    val vm = photoViewModel(repository = slowRead) { pickedImage(chosen) }

    choose(vm, "content://gallery/1")
    readGate.complete(pendingFile)
    advanceUntilIdle()

    assertEquals(chosen.path, vm.uiState.value.photoPreviewPath)
    assertTrue(pendingFile.exists())
  }

  @Test
  fun removeIsIgnoredWhileAPhotoIsBusy() = photoTest {
    val pendingFile = folder.newFile("pending.jpg")
    photos.pendingPhoto = pendingFile
    val vm = photoViewModel()
    assertTrue(vm.onOpenGallery())

    vm.onRemovePhoto()
    advanceUntilIdle()

    assertTrue(photos.calls.isEmpty())
    assertEquals(pendingFile.path, vm.uiState.value.photoPreviewPath)
    assertTrue(vm.uiState.value.isPhotoBusy)
  }

  /** Runs [block] with [Dispatchers.Main] on this test's scheduler. */
  private fun photoTest(block: suspend TestScope.() -> Unit) = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    try {
      block()
    } finally {
      Dispatchers.resetMain()
    }
  }

  /** Opens the gallery and delivers [uri], running the save to the end. */
  private fun TestScope.choose(vm: CreateProfileViewModel, uri: String) {
    assertTrue(vm.onOpenGallery())
    vm.onGalleryResult(uri)
    advanceUntilIdle()
  }

  /** Takes a picture and delivers the camera result, running everything to the end. */
  private fun TestScope.capture(vm: CreateProfileViewModel, saved: Boolean) {
    vm.onTakePhoto()
    advanceUntilIdle()
    val uri = "content://capture/${camera.kept.size}"
    if (saved) vm.onPictureCaptured(uri) else vm.onCaptureCancelled(uri)
    advanceUntilIdle()
  }

  /** Clears [vm] and runs the cleanup that outlives the screen. */
  private fun TestScope.release(vm: CreateProfileViewModel) {
    val store = ViewModelStore()
    ViewModelProvider(
            store,
            object : ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
            },
        )
        .get(CreateProfileViewModel::class.java)
    store.clear()
    advanceUntilIdle()
  }

  /**
   * A create-profile ViewModel on this test scheduler. [read] supplies gallery pictures.
   *
   * @param repository the photo store. Defaults to [photos].
   * @param read reads the gallery URI and returns its picture.
   */
  private fun TestScope.photoViewModel(
      repository: PersonPhotoRepository = photos,
      read: suspend (String) -> PickedImage = { error("No gallery picture") },
  ): CreateProfileViewModel {
    val vm =
        createProfileViewModel(
            profileRepository = idleProfiles(),
            photoRepository = repository,
            pictureReader = SelectedPictureReader { uri -> read(uri) },
            capturedPictureSource = camera,
            cleanupScope = CoroutineScope(StandardTestDispatcher(testScheduler)),
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
    advanceUntilIdle()
    return vm
  }
}
