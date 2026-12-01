// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.data.media.picture

import android.util.Log
import com.github.se.amber.data.circle.CareCircleRepository
import com.github.se.amber.model.circle.CareCircle
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Checks that a pending-photo upload is logged and does not escape, except when cancelled. */
class PendingPhotoUploadTest {
  private val circle = CareCircle(id = "circle-1", storageBucket = "bucket")

  @Before
  fun setUp() {
    mockkStatic(Log::class)
    every { Log.e(any(), any(), any()) } returns 0
  }

  @After fun tearDown() = unmockkAll()

  @Test
  fun aFailedUploadIsLogged() = runTest {
    val photos = FakePersonPhotoRepository().apply { error = PersonPhotoError.Network }

    uploadPendingProfilePhoto(photos, circle)

    verify { Log.e("PendingPhoto", "Couldn't upload the pending photo", PersonPhotoError.Network) }
  }

  @Test
  fun anUploadThatThrowsIsLogged() = runTest {
    val failure = IllegalStateException("down")
    val photos = FakePersonPhotoRepository().apply { uploadFailure = failure }

    uploadPendingProfilePhoto(photos, circle)

    verify { Log.e("PendingPhoto", "Couldn't upload the pending photo", failure) }
  }

  @Test
  fun aCancelledUploadIsRethrown() = runTest {
    val failure = CancellationException("stopped")
    val photos = FakePersonPhotoRepository().apply { uploadFailure = failure }

    val thrown = runCatching { uploadPendingProfilePhoto(photos, circle) }.exceptionOrNull()

    assertSame(failure, thrown)
    verify(exactly = 0) { Log.e("PendingPhoto", "Couldn't upload the pending photo", failure) }
  }

  @Test
  fun aCircleThatCannotBeLoadedIsLoggedAndUploadsNothing() = runTest {
    val error = IllegalStateException("down")
    val circles = mockk<CareCircleRepository>()
    val photos = FakePersonPhotoRepository()
    coEvery { circles.getCircle("circle-1") } returns Result.failure(error)

    uploadPendingProfilePhoto(circles, photos, "circle-1")

    assertTrue(photos.calls.isEmpty())
    verify { Log.e("PendingPhoto", "Couldn't upload the pending photo", error) }
  }
}
