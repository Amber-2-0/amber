// Written by Alaabrine, with assistance from Cursor.
// Modified by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import com.github.se.amber.R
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
class ProfilePhotoGalleryTest {
  @Test
  fun aPictureIsSavedASecondReplacesItAndTheSameFileIsKept() = runTest {
    val first = temp("first")
    val second = temp("second")
    val same = temp("same")
    try {
      val photos = FakePersonPhotoRepository()
      val replaced = gallery(photos) { uri -> img(if (uri.endsWith("1")) first else second) }
      replaced.select("content://gallery/1")
      advanceUntilIdle()
      replaced.select("content://gallery/2")
      advanceUntilIdle()
      assertEquals(second.path, replaced.state.value.previewPath)
      assertFalse(first.exists())
      assertEquals(listOf("savePendingPhoto", "savePendingPhoto"), photos.calls)
      val again = gallery(FakePersonPhotoRepository()) { img(same) }
      again.select("content://gallery/1")
      advanceUntilIdle()
      again.select("content://gallery/2")
      advanceUntilIdle()
      assertTrue(same.exists())
      assertEquals(same.path, again.state.value.previewPath)
    } finally {
      listOf(first, second, same).forEach { it.delete() }
    }
  }

  @Test
  fun aSecondPickWhileBusyIsIgnored() = runTest {
    val file = temp("busy")
    try {
      val photos = FakePersonPhotoRepository()
      val gate = CompletableDeferred<PickedImage>()
      val gallery = gallery(photos) { gate.await() }
      gallery.select("content://gallery/1")
      assertTrue(gallery.state.value.busy)
      gallery.select("content://gallery/2")
      gate.complete(img(file))
      advanceUntilIdle()
      assertEquals(file.path, gallery.state.value.previewPath)
      assertFalse(gallery.state.value.busy)
      assertEquals(listOf("savePendingPhoto"), photos.calls)
    } finally {
      file.delete()
    }
  }

  @Test
  fun saveFailuresKeepTheRightFileAndSetTheRightMessage() = runTest {
    val kept = temp("kept")
    val rejected = temp("rejected")
    val current = temp("current")
    val generic = temp("generic")
    try {
      val prepared = FakePersonPhotoRepository()
      val cannotPrepare =
          gallery(prepared) { uri -> img(if (uri.endsWith("1")) kept else rejected) }
      cannotPrepare.select("content://gallery/1")
      advanceUntilIdle()
      prepared.error = PersonPhotoError.CannotPreparePhoto
      cannotPrepare.select("content://gallery/2")
      advanceUntilIdle()
      assertEquals(
          R.string.createProfileErrorCannotPreparePhoto,
          cannotPrepare.state.value.errorRes,
      )
      assertEquals(kept.path, cannotPrepare.state.value.previewPath)
      assertTrue(kept.exists())
      assertFalse(rejected.exists())

      val sameFile = FakePersonPhotoRepository()
      val keepCurrent = gallery(sameFile) { img(current) }
      keepCurrent.select("content://gallery/1")
      advanceUntilIdle()
      sameFile.error = PersonPhotoError.Network
      keepCurrent.select("content://gallery/2")
      advanceUntilIdle()
      assertTrue(current.exists())

      val other = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }
      val failed = gallery(other) { img(generic) }
      failed.select("content://gallery/1")
      advanceUntilIdle()
      assertEquals(R.string.createProfileErrorPhoto, failed.state.value.errorRes)
      assertNull(failed.state.value.previewPath)
      failed.clearError()
      assertNull(failed.state.value.errorRes)
    } finally {
      listOf(kept, rejected, current, generic).forEach { it.delete() }
    }
  }

  @Test
  fun aPictureThatCannotBeReadOrIsCancelledSetsNoPreview() = runTest {
    val unreadable = gallery(FakePersonPhotoRepository()) { throw IOException("unreadable") }
    unreadable.select("content://gallery/1")
    advanceUntilIdle()
    assertEquals(R.string.createProfileErrorPhoto, unreadable.state.value.errorRes)
    assertFalse(unreadable.state.value.busy)

    val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
    val cancelled =
        ProfilePhotoGallery(
            photos = { FakePersonPhotoRepository() },
            pictures = { SelectedPictureReader { throw CancellationException("stop") } },
            scope = scope,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
    cancelled.select("content://gallery/1")
    advanceUntilIdle()
    assertNull(cancelled.state.value.errorRes)
    assertFalse(cancelled.state.value.busy)
  }

  @Test
  fun releaseDeletesThePreview() = runTest {
    val file = temp("release")
    try {
      val gallery = gallery(FakePersonPhotoRepository()) { img(file) }
      val cleanup = CoroutineScope(StandardTestDispatcher(testScheduler))
      gallery.release(cleanup)
      gallery.select("content://gallery/1")
      advanceUntilIdle()
      gallery.release(cleanup)
      advanceUntilIdle()
      assertFalse(file.exists())
    } finally {
      file.delete()
    }
  }

  private fun TestScope.gallery(
      photos: FakePersonPhotoRepository,
      read: suspend (String) -> PickedImage,
  ) =
      ProfilePhotoGallery(
          photos = { photos },
          pictures = { SelectedPictureReader { uri -> read(uri) } },
          scope = this,
          ioDispatcher = StandardTestDispatcher(testScheduler),
      )

  private fun img(file: File) = PickedImage(file, TEST_PICKED_IMAGE_SIDE, TEST_PICKED_IMAGE_SIDE)

  private fun temp(name: String) = File.createTempFile("gallery-$name-", ".jpg")
}
