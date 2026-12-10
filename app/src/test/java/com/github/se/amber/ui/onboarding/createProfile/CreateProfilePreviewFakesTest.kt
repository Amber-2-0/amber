// Written by Alaabrine, with assistance from Cursor.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.ui.onboarding.createProfile

import com.github.se.amber.model.circle.CareCircle
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The in-memory fakes behind [CreateProfilePreview] keep nothing and refuse every picture. */
class CreateProfilePreviewFakesTest {
  private val circle = CareCircle(id = "circle", name = "Circle")

  @Test
  fun thePhotoStoreSucceedsWithoutKeepingAnything() = runTest {
    assertTrue(PreviewPersonPhotoRepository.setPhoto(circle, "person", File("photo")).isSuccess)
    assertTrue(PreviewPersonPhotoRepository.savePendingPhoto(File("photo")).isSuccess)
    assertTrue(PreviewPersonPhotoRepository.uploadPendingPhoto(circle).isSuccess)
    assertNull(PreviewPersonPhotoRepository.pendingPhoto())
    assertTrue(PreviewPersonPhotoRepository.removePendingPhoto().isSuccess)
    assertTrue(PreviewPersonPhotoRepository.getPhotoFile(circle, "path").isFailure)
    PreviewPersonPhotoRepository.clearLocalPhotos()
  }

  @Test
  fun theGalleryReaderAndTheCameraRefusePictures() = runTest {
    PreviewCapturedPictureSource.discard("content://capture/1")
    assertThrows(UnsupportedOperationException::class.java) {
      runBlocking { PreviewPictureReader.read("content://gallery/1") }
    }
    assertThrows(UnsupportedOperationException::class.java) {
      runBlocking { PreviewCapturedPictureSource.newCaptureUri() }
    }
    assertThrows(UnsupportedOperationException::class.java) {
      runBlocking { PreviewCapturedPictureSource.read("content://capture/1") }
    }
  }
}
