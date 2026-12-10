// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import android.util.Log
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.io.File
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
 * Covers [PendingProfilePhoto]: the photo shown is always the repository's pending copy, a picked
 * file is dropped once saved, [PendingProfilePhoto.version] counts the changes, and a start-up read
 * is ignored once the photo changed. Also covers the escape paths: a store that throws, a discard
 * that throws, and cancellation that must leave.
 */
class PendingProfilePhotoTest {
  @get:Rule val folder = TemporaryFolder()

  private val photos = FakePersonPhotoRepository()
  private val camera = FakeCapturedPictureSource()
  private lateinit var pendingCopy: File

  @Before
  fun setUp() {
    mockkStatic(Log::class)
    every { Log.e(any(), any(), any()) } returns 0
    every { Log.w(any<String>(), any<String>()) } returns 0
    pendingCopy = File(folder.root, "pending-person-photo.jpg")
    photos.pendingCopy = pendingCopy
  }

  @After fun tearDown() = unmockkAll()

  @Test
  fun aSavedGalleryFileShowsThePendingCopyAndIsDeleted() = runTest {
    val gallery = folder.newFile("gallery.jpg")
    val pending = PendingProfilePhoto(photos, camera)

    assertTrue(pending.saveGalleryFile(gallery).isSuccess)

    assertEquals(pendingCopy, pending.shown)
    assertEquals(1, pending.version)
    assertFalse(gallery.exists())
  }

  @Test
  fun aSavedCaptureShowsThePendingCopyAndIsDiscarded() = runTest {
    val capture = folder.newFile("capture.jpg")
    val pending = PendingProfilePhoto(photos, camera)

    assertTrue(pending.saveCapture("content://capture/1", capture).isSuccess)

    assertEquals(pendingCopy, pending.shown)
    assertEquals(1, pending.version)
    assertEquals(listOf("content://capture/1"), camera.discarded)
  }

  @Test
  fun eachSaveKeepsTheSamePathButRaisesTheVersion() = runTest {
    val pending = PendingProfilePhoto(photos, camera)

    pending.saveGalleryFile(folder.newFile("first.jpg"))
    pending.saveGalleryFile(folder.newFile("second.jpg"))

    assertEquals(pendingCopy, pending.shown)
    assertEquals(2, pending.version)
  }

  @Test
  fun aRefusedGallerySaveKeepsTheCurrentPhotoAndDeletesTheFile() = runTest {
    val pending = PendingProfilePhoto(photos, camera)
    pending.saveGalleryFile(folder.newFile("kept.jpg"))
    val refused = folder.newFile("refused.jpg")
    photos.error = PersonPhotoError.CannotPreparePhoto

    val result = pending.saveGalleryFile(refused)

    assertSame(PersonPhotoError.CannotPreparePhoto, result.exceptionOrNull())
    assertEquals(pendingCopy, pending.shown)
    assertEquals(1, pending.version)
    assertFalse(refused.exists())
  }

  @Test
  fun aGallerySaveThatThrowsDeletesTheFileAndReturnsFailure() = runTest {
    val file = folder.newFile("gallery-throw.jpg")
    val failure = IOException("disk")
    photos.saveFailure = failure
    val pending = PendingProfilePhoto(photos, camera)

    val result = pending.saveGalleryFile(file)

    assertSame(failure, result.exceptionOrNull())
    assertFalse(file.exists())
    assertNull(pending.shown)
    assertEquals(0, pending.version)
  }

  @Test
  fun aGalleryFileThatCannotBeDeletedIsOnlyLogged() = runTest {
    val stuck = folder.newFolder("stuck.jpg").also { File(it, "inside").createNewFile() }
    val pending = PendingProfilePhoto(photos, camera)

    assertTrue(pending.saveGalleryFile(stuck).isSuccess)

    assertEquals(pendingCopy, pending.shown)
    verify { Log.w("PendingProfilePhoto", "Couldn't delete stuck.jpg") }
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
    assertNull(pending.shown)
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
  fun thePendingCopyReadOnStartIsShownWhileNothingChanged() {
    val pending = PendingProfilePhoto(photos, camera)

    assertTrue(pending.showPending(pendingCopy))

    assertEquals(pendingCopy, pending.shown)
    assertEquals(0, pending.version)
  }

  @Test
  fun aReadThatEndsAfterASaveIsIgnored() = runTest {
    val pending = PendingProfilePhoto(photos, camera)
    pending.saveGalleryFile(folder.newFile("gallery.jpg"))

    assertFalse(pending.showPending(File(folder.root, "stale.jpg")))

    assertEquals(pendingCopy, pending.shown)
  }

  @Test
  fun aReadThatEndsAfterARemoveIsIgnored() = runTest {
    val pending = PendingProfilePhoto(photos, camera)
    pending.saveGalleryFile(folder.newFile("gallery.jpg"))
    assertTrue(pending.removePending().isSuccess)

    assertFalse(pending.showPending(pendingCopy))

    assertNull(pending.shown)
  }

  @Test
  fun removePendingDeletesItAndShowsNoPhoto() = runTest {
    val pending = PendingProfilePhoto(photos, camera)
    pending.showPending(pendingCopy)

    assertTrue(pending.removePending().isSuccess)

    assertEquals(listOf("removePendingPhoto"), photos.calls)
    assertNull(pending.shown)
    assertEquals(1, pending.version)
  }

  @Test
  fun aFailedRemoveKeepsThePhoto() = runTest {
    val pending = PendingProfilePhoto(photos, camera)
    pending.saveGalleryFile(folder.newFile("gallery.jpg"))
    photos.error = PersonPhotoError.Network

    val result = pending.removePending()

    assertSame(PersonPhotoError.Network, result.exceptionOrNull())
    assertEquals(pendingCopy, pending.shown)
    assertEquals(1, pending.version)
    assertSame(pendingCopy, photos.pendingPhoto)
  }
}
