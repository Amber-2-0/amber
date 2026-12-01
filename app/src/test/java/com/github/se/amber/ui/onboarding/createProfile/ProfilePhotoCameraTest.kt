// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import com.github.se.amber.R
import com.github.se.amber.data.media.picture.CapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoError
import com.github.se.amber.data.media.picture.PickedImage
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilePhotoCameraTest {
  @Test
  fun aCaptureIsSavedAndTheNextOneDropsThePreviousFile() = runTest {
    val file = temp()
    val cameraFiles = Cam(file)
    val photos = FakePersonPhotoRepository()
    val camera = camera(photos, cameraFiles)
    camera.take()
    advanceUntilIdle()
    camera.onResult(savedShot = true, blocked = false)
    advanceUntilIdle()
    assertEquals(file.path, camera.state.value.previewPath)
    assertEquals(listOf("savePendingPhoto"), photos.calls)
    camera.take()
    advanceUntilIdle()
    camera.onResult(savedShot = true, blocked = false)
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), cameraFiles.discarded)
    camera.onResult(savedShot = true, blocked = false)
    file.delete()
  }

  @Test
  fun takeIsIgnoredWhileBusyAndABlockedOrCancelledShotIsDropped() = runTest {
    val gate = CompletableDeferred<String>()
    val waiting =
        camera(
            FakePersonPhotoRepository(),
            object : Cam(temp()) {
              override suspend fun newCaptureUri(keeping: String?) = gate.await()
            },
        )
    waiting.take()
    waiting.take()
    gate.complete("content://capture/only")
    advanceUntilIdle()
    assertTrue(waiting.state.value.busy)
    waiting.onResult(savedShot = false, blocked = false)
    advanceUntilIdle()
    assertFalse(waiting.state.value.busy)

    val dropped = Cam(temp())
    val blocked = camera(FakePersonPhotoRepository(), dropped)
    blocked.take()
    advanceUntilIdle()
    blocked.onResult(savedShot = true, blocked = true)
    advanceUntilIdle()
    assertEquals(listOf("content://capture/1"), dropped.discarded)
    assertNull(blocked.state.value.previewPath)
  }

  @Test
  fun failuresSetTheMatchingMessageAndAMissingResultDoesNothing() = runTest {
    val broken = Cam(temp()).apply { failCreate = IOException("full") }
    val cannotOpen = camera(FakePersonPhotoRepository(), broken)
    cannotOpen.take()
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, cannotOpen.state.value.errorRes)
    assertFalse(cannotOpen.state.value.busy)
    cannotOpen.onResult(savedShot = true, blocked = false)

    val unreadable = Cam(temp()).apply { failRead = true }
    val readFails = camera(FakePersonPhotoRepository(), unreadable)
    readFails.take()
    advanceUntilIdle()
    readFails.onResult(savedShot = true, blocked = false)
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, readFails.state.value.errorRes)
    assertEquals(listOf("content://capture/1"), unreadable.discarded)

    val rejected = FakePersonPhotoRepository().apply { error = PersonPhotoError.CannotPreparePhoto }
    val prepare = camera(rejected, Cam(temp()))
    prepare.take()
    advanceUntilIdle()
    prepare.onResult(savedShot = true, blocked = false)
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorCannotPreparePhoto, prepare.state.value.errorRes)
    prepare.clearError()
    assertNull(prepare.state.value.errorRes)

    val cameraFiles = Cam(temp())
    val unavailable = camera(FakePersonPhotoRepository(), cameraFiles)
    unavailable.take()
    advanceUntilIdle()
    unavailable.onUnavailable()
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorCamera, unavailable.state.value.errorRes)
    assertEquals(listOf("content://capture/1"), cameraFiles.discarded)
    unavailable.onUnavailable()
  }

  @Test
  fun aCancelledPrepareClearsTheBusyFlagAndReleaseDropsTheCapture() = runTest {
    val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
    val cancelled =
        ProfilePhotoCamera(
            photos = { FakePersonPhotoRepository() },
            pictures = { Cam(temp()).apply { failCreate = CancellationException("stop") } },
            scope = scope,
        )
    cancelled.take()
    advanceUntilIdle()
    assertFalse(cancelled.state.value.busy)
    assertNull(cancelled.state.value.errorRes)

    val file = temp()
    val cameraFiles = Cam(file)
    val camera = camera(FakePersonPhotoRepository(), cameraFiles)
    camera.release(CoroutineScope(StandardTestDispatcher(testScheduler)))
    camera.take()
    advanceUntilIdle()
    camera.onResult(savedShot = true, blocked = false)
    advanceUntilIdle()
    camera.release(CoroutineScope(StandardTestDispatcher(testScheduler)))
    advanceUntilIdle()
    assertTrue(cameraFiles.discarded.contains("content://capture/1"))
    file.delete()
  }

  private fun TestScope.camera(photos: FakePersonPhotoRepository, pictures: CapturedPictureSource) =
      ProfilePhotoCamera(photos = { photos }, pictures = { pictures }, scope = this)

  private fun temp() = File.createTempFile("camera-", ".jpg")

  private open class Cam(private val file: File) : CapturedPictureSource {
    val discarded = mutableListOf<String>()
    var failCreate: Any? = null
    var failRead = false
    private var next = 0

    override suspend fun newCaptureUri(keeping: String?): String {
      when (val failure = failCreate) {
        is Exception -> throw failure
        else -> Unit
      }
      return "content://capture/${++next}"
    }

    override suspend fun read(uri: String): PickedImage {
      if (failRead) throw IOException("unreadable")
      return PickedImage(file, 4, 6)
    }

    override suspend fun discard(uri: String) {
      discarded += uri
    }
  }
}
