// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import android.util.Log
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.After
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
 * Covers the escape paths of [PendingProfilePhoto]: a store that throws, a discard that throws, and
 * cancellation that must leave. Also covers the pending copy shown after a relaunch, which only
 * [PendingProfilePhoto.removePending] may delete.
 */
class PendingProfilePhotoTest {
  @get:Rule val folder = TemporaryFolder()

  private val photos = FakePersonPhotoRepository()
  private val camera = FakeCapturedPictureSource()

  @Before
  fun setUp() {
    mockkStatic(Log::class)
    every { Log.e(any(), any(), any()) } returns 0
  }

  @After fun tearDown() = unmockkAll()

  @Test
  fun aGallerySaveThatThrowsDeletesTheFileAndReturnsFailure() = runTest {
    val file = folder.newFile("gallery-throw.jpg")
    val failure = IOException("disk")
    photos.saveFailure = failure
    val pending = PendingProfilePhoto(photos, camera)

    val result = pending.saveGalleryFile(file)

    assertSame(failure, result.exceptionOrNull())
    assertFalse(file.exists())
    assertNull(pending.previewPath)
  }

  @Test
  fun aCancelledGallerySaveIsRethrown() = runTest {
    val file = folder.newFile("gallery-cancel.jpg")
    val failure = CancellationException("stop")
    photos.saveFailure = failure
    val pending = PendingProfilePhoto(photos, camera)

    val thrown = runCatching { pending.saveGalleryFile(file) }.exceptionOrNull()

    assertSame(failure, thrown)
    assertTrue(file.exists())
  }

  @Test
  fun aCaptureSaveThatThrowsDiscardsTheUriAndReturnsFailure() = runTest {
    val file = folder.newFile("capture-throw.jpg")
    val failure = IOException("disk")
    photos.saveFailure = failure
    val pending = PendingProfilePhoto(photos, camera)

    val result = pending.saveCapture("content://capture/1", file)

    assertSame(failure, result.exceptionOrNull())
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertNull(pending.previewPath)
  }

  @Test
  fun aCancelledCaptureSaveIsRethrown() = runTest {
    val file = folder.newFile("capture-cancel.jpg")
    val failure = CancellationException("stop")
    photos.saveFailure = failure
    val pending = PendingProfilePhoto(photos, camera)

    val thrown = runCatching { pending.saveCapture("content://capture/1", file) }.exceptionOrNull()

    assertSame(failure, thrown)
    assertTrue(camera.discarded.isEmpty())
  }

  @Test
  fun aDiscardThatThrowsIsLogged() = runTest {
    val failure = IOException("busy")
    camera.failDiscard = failure
    val pending = PendingProfilePhoto(photos, camera)

    pending.discard("content://capture/1")

    assertEquals(listOf("content://capture/1"), camera.discarded)
    verify { Log.e("PendingProfilePhoto", "Couldn't discard the capture", failure) }
  }

  @Test
  fun aCancelledDiscardIsRethrown() = runTest {
    val failure = CancellationException("stop")
    camera.failDiscard = failure
    val pending = PendingProfilePhoto(photos, camera)

    val thrown = runCatching { pending.discard("content://capture/1") }.exceptionOrNull()

    assertSame(failure, thrown)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    verify(exactly = 0) { Log.e(any(), any(), any()) }
  }

  @Test
  fun savingTheSameCaptureAgainKeepsIt() = runTest {
    val file = folder.newFile("same-capture.jpg")
    val pending = PendingProfilePhoto(photos, camera)

    assertTrue(pending.saveCapture("content://capture/1", file).isSuccess)
    assertTrue(pending.saveCapture("content://capture/1", file).isSuccess)

    assertEquals("content://capture/1", pending.savedCaptureUri)
    assertTrue(camera.discarded.isEmpty())
    assertTrue(file.exists())
  }

  @Test
  fun aShownPendingCopyIsThePreviewAndReleaseKeepsIt() = runTest {
    val pendingFile = folder.newFile("pending.jpg")
    val pending = PendingProfilePhoto(photos, camera)

    assertTrue(pending.showPending(pendingFile))
    assertEquals(pendingFile.path, pending.previewPath)
    pending.release()

    assertNull(pending.previewPath)
    assertTrue(pendingFile.exists())
  }

  @Test
  fun aPictureSavedAfterThePendingCopyKeepsThatCopy() = runTest {
    val pendingFile = folder.newFile("pending.jpg")
    val gallery = folder.newFile("gallery.jpg")
    val pending = PendingProfilePhoto(photos, camera)
    pending.showPending(pendingFile)

    assertTrue(pending.saveGalleryFile(gallery).isSuccess)
    assertEquals(gallery.path, pending.previewPath)
    assertTrue(pendingFile.exists())

    pending.release()
    assertFalse(gallery.exists())
    assertTrue(pendingFile.exists())
  }

  @Test
  fun thePendingCopyIsNotShownOverAPictureAlreadyChosen() = runTest {
    val gallery = folder.newFile("gallery.jpg")
    val pendingFile = folder.newFile("pending.jpg")
    val pending = PendingProfilePhoto(photos, camera)
    assertTrue(pending.saveGalleryFile(gallery).isSuccess)

    assertFalse(pending.showPending(pendingFile))

    assertEquals(gallery.path, pending.previewPath)
  }

  @Test
  fun removePendingDeletesItThenDropsTheCaptureAndThePreview() = runTest {
    val file = folder.newFile("capture.jpg")
    val pending = PendingProfilePhoto(photos, camera)
    assertTrue(pending.saveCapture("content://capture/1", file).isSuccess)

    assertTrue(pending.removePending().isSuccess)

    assertEquals(listOf("savePendingPhoto", "removePendingPhoto"), photos.calls)
    assertNull(photos.pendingPhoto)
    assertNull(pending.previewPath)
    assertNull(pending.savedCaptureUri)
    assertEquals(listOf("content://capture/1"), camera.discarded)
    assertFalse(file.exists())
  }

  @Test
  fun aFailedRemoveKeepsThePreview() = runTest {
    val gallery = folder.newFile("gallery.jpg")
    val pending = PendingProfilePhoto(photos, camera)
    assertTrue(pending.saveGalleryFile(gallery).isSuccess)
    photos.error = PersonPhotoError.Network

    val result = pending.removePending()

    assertSame(PersonPhotoError.Network, result.exceptionOrNull())
    assertEquals(gallery.path, pending.previewPath)
    assertTrue(gallery.exists())
    assertSame(gallery, photos.pendingPhoto)
  }
}
