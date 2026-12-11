// Written by Alaabrine, with assistance from Cursor.
// Modified by camomille299, with assistance from Claude (Anthropic) via claude.ai.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Yuhan YANG, with assistance from Cursor.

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
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Photo behaviour of [CreateProfileViewModel]: the busy flag, the error message, and the photo
 * shown. The photo shown is always the pending copy, so a picked file is dropped once it is saved.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateProfilePhotoTest {
  @get:Rule val folder = TemporaryFolder()

  private val photos = FakePersonPhotoRepository()
  private val camera = FakeCapturedPictureSource()
  private lateinit var pendingCopy: File

  @Before
  fun keepPendingCopiesInOneFile() {
    pendingCopy = File(folder.root, "pending-person-photo.jpg")
    photos.pendingCopy = pendingCopy
  }

  // ---------- Gallery ----------

  @Test
  fun aChosenPictureIsSavedAndShown() = photoTest {
    val file = folder.newFile("chosen.jpg")
    val vm = photoViewModel { pickedImage(file) }
    choose(vm, "content://gallery/1")
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(1, vm.uiState.value.photoVersion)
    assertFalse(file.exists())
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertNull(vm.uiState.value.photoErrorMsgRes)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
  }

  @Test
  fun aSecondChoiceKeepsThePathAndRaisesTheVersion() = photoTest {
    val first = folder.newFile("first.jpg")
    val second = folder.newFile("second.jpg")
    val vm = photoViewModel { uri -> pickedImage(if (uri.endsWith("1")) first else second) }
    choose(vm, "content://gallery/1")
    choose(vm, "content://gallery/2")
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(2, vm.uiState.value.photoVersion)
    assertFalse(first.exists())
    assertFalse(second.exists())
    assertEquals(listOf("savePendingPhoto", "savePendingPhoto"), photos.calls)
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
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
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
  fun aRejectedChoiceKeepsThePreviousPhotoAndDeletesTheRejectedFile() = photoTest {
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
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(1, vm.uiState.value.photoVersion)
    assertSame(pendingCopy, photos.pendingPhoto)
    assertFalse(rejected.exists())
    assertFalse(vm.uiState.value.isPhotoBusy)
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
  fun takePhotoClickAndPermissionResultOpenConsentSettingsOrCapture() = photoTest {
    val vm = photoViewModel()
    val requests = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      vm.captureRequests.collect { requests += it }
    }

    assertFalse(vm.uiState.value.isCameraConsentOpen)
    assertFalse(vm.uiState.value.isCameraSettingsOpen)

    vm.onTakePhotoClick(granted = false, androidWillAsk = true)
    assertTrue(vm.uiState.value.isCameraConsentOpen)
    assertFalse(vm.uiState.value.isCameraSettingsOpen)
    assertFalse(vm.uiState.value.isPhotoBusy)
    vm.dismissCameraConsent()
    assertFalse(vm.uiState.value.isCameraConsentOpen)

    vm.onTakePhotoClick(granted = false, androidWillAsk = false)
    assertTrue(vm.uiState.value.isCameraSettingsOpen)
    assertFalse(vm.uiState.value.isCameraConsentOpen)
    vm.dismissCameraSettings()
    assertFalse(vm.uiState.value.isCameraSettingsOpen)

    vm.onCameraPermissionResult(granted = false, canAskAgain = true)
    assertFalse(vm.uiState.value.isCameraSettingsOpen)
    assertTrue(requests.isEmpty())

    vm.onCameraPermissionResult(granted = false, canAskAgain = false)
    assertTrue(vm.uiState.value.isCameraSettingsOpen)
    vm.dismissCameraSettings()

    vm.onTakePhotoClick(granted = true, androidWillAsk = false)
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), requests)
    assertTrue(vm.uiState.value.isPhotoBusy)
    assertFalse(vm.uiState.value.isCameraConsentOpen)
  }

  @Test
  fun allowingTheCameraOpensIt() = photoTest {
    val vm = photoViewModel()
    val requests = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      vm.captureRequests.collect { requests += it }
    }

    vm.onCameraPermissionResult(granted = true, canAskAgain = false)
    advanceUntilIdle()

    assertEquals(listOf("content://capture/1"), requests)
    assertTrue(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun takePhotoClickAndPermissionResult_defaultArgumentsCoverKotlinDefaults() = photoTest {
    val vm = photoViewModel()
    val requests = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      vm.captureRequests.collect { requests += it }
    }

    vm.onTakePhotoClick()
    assertTrue(vm.uiState.value.isCameraConsentOpen)
    vm.dismissCameraConsent()

    vm.onCameraPermissionResult()
    assertFalse(vm.uiState.value.isCameraSettingsOpen)
    assertTrue(requests.isEmpty())

    vm.onCameraPermissionResult(granted = true)
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), requests)
    assertTrue(vm.uiState.value.isPhotoBusy)
  }

  @Test
  fun takePhotoClick_whileBusy_doesNotOpenConsent() = photoTest {
    val vm = photoViewModel()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      vm.captureRequests.collect {}
    }

    vm.onTakePhoto()
    assertTrue(vm.uiState.value.isPhotoBusy)

    vm.onTakePhotoClick(granted = false, androidWillAsk = true)
    assertFalse(vm.uiState.value.isCameraConsentOpen)
  }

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
  fun aSavedCaptureIsShownAsThePendingCopyAndDiscarded() = photoTest {
    val file = folder.newFile("capture.jpg")
    camera.files["content://capture/1"] = file
    val vm = photoViewModel()
    capture(vm, saved = true)
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(1, vm.uiState.value.photoVersion)
    assertFalse(vm.uiState.value.isPhotoBusy)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun aSecondCaptureKeepsNoEarlierCapture() = photoTest {
    camera.files["content://capture/1"] = folder.newFile("first-capture.jpg")
    camera.files["content://capture/2"] = folder.newFile("second-capture.jpg")
    val vm = photoViewModel()
    capture(vm, saved = true)
    capture(vm, saved = true)
    assertEquals(listOf<String?>(null, null), camera.kept)
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(2, vm.uiState.value.photoVersion)
  }

  @Test
  fun aCancelledCaptureIsDiscardedAndThePhotoStays() = photoTest {
    camera.files["content://capture/1"] = folder.newFile("kept-capture.jpg")
    val vm = photoViewModel()
    capture(vm, saved = true)
    capture(vm, saved = false)
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(1, vm.uiState.value.photoVersion)
    assertFalse(vm.uiState.value.isPhotoBusy)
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
  fun aCaptureThatCannotBeDiscardedIsStillShown() = photoTest {
    camera.files["content://capture/1"] = folder.newFile("stuck-capture.jpg")
    camera.failDiscard = IOException("busy")
    val vm = photoViewModel()
    capture(vm, saved = true)
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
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
  fun aChoiceAndACaptureShareThePendingCopy() = photoTest {
    val chosen = folder.newFile("gallery-then-capture.jpg")
    camera.files["content://capture/1"] = folder.newFile("capture-after-gallery.jpg")
    val vm = photoViewModel { pickedImage(chosen) }
    choose(vm, "content://gallery/1")
    capture(vm, saved = true)
    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(2, vm.uiState.value.photoVersion)
    assertFalse(chosen.exists())
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun leavingDiscardsTheCaptureStillAtTheCameraAndKeepsThePhoto() = photoTest {
    camera.files["content://capture/1"] = folder.newFile("release-first.jpg")
    val vm = photoViewModel()
    capture(vm, saved = true)
    vm.onTakePhoto()
    advanceUntilIdle()
    release(vm)
    assertEquals(listOf("content://capture/1", "content://capture/2"), camera.discarded)
    assertSame(pendingCopy, photos.pendingPhoto)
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
  fun leavingAfterAChoiceKeepsThePhotoForTheUpload() = photoTest {
    val vm = photoViewModel { pickedImage(folder.newFile("release-gallery.jpg")) }
    choose(vm, "content://gallery/1")
    release(vm)
    assertSame(pendingCopy, photos.pendingPhoto)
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

    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
  }

  @Test
  fun aPhotoPickedBeforeThePendingReadEndsStaysShown() = photoTest {
    val readGate = CompletableDeferred<File?>()
    val slowRead =
        object : PersonPhotoRepository by photos {
          override suspend fun pendingPhoto(): File? = readGate.await()
        }
    val vm = photoViewModel(repository = slowRead) { pickedImage(folder.newFile("chosen.jpg")) }

    choose(vm, "content://gallery/1")
    readGate.complete(File(folder.root, "stale.jpg"))
    advanceUntilIdle()

    assertEquals(pendingCopy.path, vm.uiState.value.photoPreviewPath)
    assertEquals(1, vm.uiState.value.photoVersion)
  }

  @Test
  fun aPhotoRemovedBeforeThePendingReadEndsStaysRemoved() = photoTest {
    val readGate = CompletableDeferred<File?>()
    val slowRead =
        object : PersonPhotoRepository by photos {
          override suspend fun pendingPhoto(): File? = readGate.await()
        }
    val vm = photoViewModel(repository = slowRead) { pickedImage(folder.newFile("chosen.jpg")) }
    choose(vm, "content://gallery/1")
    vm.onRemovePhoto()
    advanceUntilIdle()

    // The read saw the file before the remove deleted it
    readGate.complete(pendingCopy)
    advanceUntilIdle()

    assertNull(vm.uiState.value.photoPreviewPath)
    assertNull(photos.pendingPhoto)
    assertEquals(listOf("savePendingPhoto", "removePendingPhoto"), photos.calls)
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
