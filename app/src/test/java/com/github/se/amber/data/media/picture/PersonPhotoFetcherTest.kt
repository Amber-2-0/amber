// Written by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor

package com.github.se.amber.data.media.picture

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.github.se.amber.model.circle.CareCircle
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.io.File
import java.io.FileNotFoundException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import okio.source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Checks how [PersonPhotoFetcher] opens a profile photo, and how it fails. */
@RunWith(RobolectricTestRunner::class)
class PersonPhotoFetcherTest {
  @get:Rule val tempFolder = TemporaryFolder()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val repository = FakePersonPhotoRepository()
  private val photo = PersonPhotoFile("c1", "bucket", "careCircles/c1/people/p/1.jpg")

  private fun fetcher(repository: PersonPhotoRepository = this.repository) =
      PersonPhotoFetcher.Factory { repository }
          .create(photo, Options(context), ImageLoader(context))

  private suspend fun fetchText(): String {
    val result = fetcher().fetch() as SourceFetchResult
    assertEquals(DataSource.DISK, result.dataSource)
    return result.source.use { it.source().readUtf8() }
  }

  @Test
  fun givesTheBytesOfTheFileFromGetPhotoFile() = runTest {
    val file = tempFolder.newFile().apply { writeText("photo bytes") }
    repository.files[photo.storagePath] = file

    assertEquals("photo bytes", fetchText())
    assertEquals(listOf("getPhotoFile c1:${photo.storagePath}"), repository.calls)
  }

  @Test
  fun aRepositoryFailureIsWrapped() = runTest {
    repository.error = PersonPhotoError.Network

    val error = runCatching { fetcher().fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertSame(PersonPhotoError.Network, error?.cause)
  }

  @Test
  fun aFileThatCannotBeOpenedIsWrapped() = runTest {
    repository.files[photo.storagePath] = File(tempFolder.root, "missing.jpg")

    val error = runCatching { fetcher().fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertTrue(error?.cause is FileNotFoundException)
  }

  @Test
  fun cancellationIsRethrown() = runTest {
    val started = CompletableDeferred<Unit>()
    val hanging =
        object : PersonPhotoRepository {
          override suspend fun setPhoto(circle: CareCircle, personId: String, file: File) =
              error("unused")

          override suspend fun getPhotoFile(circle: CareCircle, storagePath: String): Result<File> {
            started.complete(Unit)
            awaitCancellation()
          }

          override suspend fun savePendingPhoto(file: File) = error("unused")

          override suspend fun uploadPendingPhoto(circle: CareCircle) = error("unused")

          override suspend fun clearLocalPhotos() = error("unused")
        }
    val fetch = async { fetcher(hanging).fetch() }
    started.await()

    fetch.cancel()
    val error = runCatching { fetch.await() }.exceptionOrNull()

    assertTrue(error is kotlin.coroutines.cancellation.CancellationException)
  }

  @Test
  fun readingTheFileRethrowsCancellation() = runTest {
    val file = tempFolder.newFile().apply { writeText("photo") }
    repository.files[photo.storagePath] = file
    mockkStatic("okio.Okio__JvmOkioKt")
    every { file.source() } throws CancellationException("stopped")
    try {
      val error = runCatching { fetcher().fetch() }.exceptionOrNull()

      assertTrue(error is CancellationException)
      assertTrue(error !is PersonPhotoUnavailableException)
    } finally {
      unmockkStatic("okio.Okio__JvmOkioKt")
    }
  }

  @Test
  fun theKeyIsTheCircleAndTheStoragePath() {
    val key = PersonPhotoKeyer().key(photo, Options(context))

    assertEquals("person/c1/${photo.storagePath}", key)
  }

  @Test
  fun theFactoryAsksForTheRepositoryWhenThePhotoIsLoaded() {
    var calls = 0
    val factory = PersonPhotoFetcher.Factory {
      calls++
      repository
    }

    factory.create(photo, Options(context), ImageLoader(context))

    assertEquals(1, calls)
  }
}
