// Written by Yuhan YANG, with assistance from Cursor.
// Modified by Yuhan YANG, with assistance from Grok Build.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.common.people

import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Unit tests for [PersonPhotoDraft]: replacing drafts, clearing in-flight captures, and logging.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PersonPhotoDraftTest {

  @get:Rule val folder = TemporaryFolder()

  private val captures = lazy { FakeCapturedPictureSource() }
  private val camera by captures
  private val dispatcher = UnconfinedTestDispatcher()
  private val cleanupScope = CoroutineScope(SupervisorJob() + dispatcher)

  private fun draft() = PersonPhotoDraft(captures, cleanupScope, dispatcher)

  @Test
  fun consumeInFlight_acceptsTheMatchingResultOnlyOnce() {
    val draft = draft()
    val uri = "content://capture/1"
    draft.markInFlight(uri)

    assertTrue(draft.consumeInFlight(uri))
    assertNull(draft.inFlightCapture)
    assertFalse(draft.consumeInFlight(uri))
  }

  @Test
  fun consumeInFlight_staleResultLeavesTheCurrentCapturePending() {
    val draft = draft()
    val current = "content://capture/2"
    draft.markInFlight(current)

    assertFalse(draft.consumeInFlight("content://capture/1"))
    assertEquals(current, draft.inFlightCapture)
  }

  @Test
  fun remember_replacingAGalleryDraft_deletesThePreviousFile() =
      runTest(dispatcher) {
        val first = folder.newFile("first.jpg").also { it.writeText("1") }
        val second = folder.newFile("second.jpg").also { it.writeText("2") }
        val draft = draft()

        draft.remember(file = first, captureUri = null)
        assertEquals(first, draft.file)
        assertNull(draft.captureUri)

        draft.remember(file = second, captureUri = null)
        assertEquals(second, draft.file)
        assertNull(draft.captureUri)
        assertFalse(first.exists())
        assertTrue(second.exists())
        assertFalse(captures.isInitialized())
      }

  @Test
  fun remember_replacingACaptureDraft_discardsThePreviousCapture() =
      runTest(dispatcher) {
        val first = folder.newFile("cap1.jpg")
        val second = folder.newFile("cap2.jpg")
        val draft = draft()

        draft.remember(file = first, captureUri = "content://capture/1")
        assertFalse(captures.isInitialized())
        draft.remember(file = second, captureUri = "content://capture/2")

        assertEquals(second, draft.file)
        assertEquals("content://capture/2", draft.captureUri)
        assertTrue(captures.isInitialized())
        assertEquals(listOf("content://capture/1"), camera.discarded)
        assertTrue(first.exists())
      }

  @Test
  fun clear_withAnInFlightCapture_discardsItAndTheDraft() =
      runTest(dispatcher) {
        val file = folder.newFile("draft.jpg").also { it.writeText("x") }
        val draft = draft()
        draft.remember(file = file, captureUri = "content://capture/1")
        draft.markInFlight("content://capture/2")

        draft.clear()

        assertNull(draft.file)
        assertNull(draft.captureUri)
        assertNull(draft.inFlightCapture)
        assertEquals(listOf("content://capture/2", "content://capture/1"), camera.discarded)
      }

  @Test
  fun clear_withOnlyAGalleryDraft_deletesTheFile() =
      runTest(dispatcher) {
        val file = folder.newFile("gallery.jpg").also { it.writeText("x") }
        val draft = draft()
        draft.remember(file = file, captureUri = null)

        draft.clear()

        assertNull(draft.file)
        assertNull(draft.captureUri)
        assertFalse(file.exists())
        assertFalse(captures.isInitialized())
      }

  @Test
  fun clear_whenInFlightMatchesTheDraftCapture_discardsItOnce() =
      runTest(dispatcher) {
        val file = folder.newFile("same.jpg")
        val draft = draft()
        draft.remember(file = file, captureUri = "content://capture/1")
        draft.markInFlight("content://capture/1")

        draft.clear()

        assertNull(draft.file)
        assertNull(draft.captureUri)
        assertNull(draft.inFlightCapture)
        assertEquals(listOf("content://capture/1"), camera.discarded)
      }

  @Test
  fun clear_withNothingHeld_doesNothing() =
      runTest(dispatcher) {
        val draft = draft()

        draft.clear()

        assertNull(draft.file)
        assertNull(draft.captureUri)
        assertNull(draft.inFlightCapture)
        assertFalse(captures.isInitialized())
      }

  @Test
  fun remember_sameCaptureUri_doesNotDiscardAgain() =
      runTest(dispatcher) {
        val first = folder.newFile("cap-a.jpg")
        val second = folder.newFile("cap-b.jpg")
        val draft = draft()

        draft.remember(file = first, captureUri = "content://capture/1")
        draft.remember(file = second, captureUri = "content://capture/1")

        assertEquals(second, draft.file)
        assertEquals("content://capture/1", draft.captureUri)
        assertTrue(camera.discarded.isEmpty())
        assertTrue(first.exists())
      }

  @Test
  fun remember_sameGalleryFile_doesNotDeleteAgain() =
      runTest(dispatcher) {
        val file = folder.newFile("same-gallery.jpg").also { it.writeText("x") }
        val draft = draft()

        draft.remember(file = file, captureUri = null)
        draft.remember(file = file, captureUri = null)

        assertEquals(file, draft.file)
        assertNull(draft.captureUri)
        assertTrue(file.exists())
        assertFalse(captures.isInitialized())
      }

  @Test
  fun discardCapture_whenDiscardFails_logsAndDoesNotThrow() =
      runTest(dispatcher) {
        camera.failDiscard = IOException("busy")
        val draft = draft()

        draft.discardCapture("content://capture/1")

        assertEquals(listOf("content://capture/1"), camera.discarded)
      }

  @Test
  fun discardCapture_whenCancelled_rethrows() =
      runTest(dispatcher) {
        val failure = CancellationException("stop")
        camera.failDiscard = failure
        val draft = draft()

        val thrown = runCatching { draft.discardCapture("content://capture/1") }.exceptionOrNull()

        assertSame(failure, thrown)
        assertEquals(listOf("content://capture/1"), camera.discarded)
      }

  @Test
  fun deleteFile_whenTheFileStays_logsAndDoesNotThrow() =
      runTest(dispatcher) {
        // A non-empty directory cannot be deleted with File.delete(); deleteOrWarn only logs.
        val stuck = folder.newFolder("stuck.jpg")
        File(stuck, "child").writeText("x")
        val draft = draft()

        draft.deleteFile(stuck)

        assertTrue(stuck.exists())
      }

  @Test
  fun deleteFile_withDefaultIoDispatcher_deletesTheFile() = runBlocking {
    val draft = PersonPhotoDraft(captures, cleanupScope)
    val file = folder.newFile("default-io.jpg").also { it.writeText("x") }

    draft.deleteFile(file)

    assertFalse(file.exists())
    assertFalse(captures.isInitialized())
  }
}
