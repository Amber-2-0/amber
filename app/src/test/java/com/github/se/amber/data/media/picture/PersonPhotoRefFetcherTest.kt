// Written by Alaabrine, with assistance from Cursor

package com.github.se.amber.data.media.picture

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.user.UserProfile
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Checks how [PersonPhotoRefFetcher] finds a profile photo from a person id, and how it fails. */
@RunWith(RobolectricTestRunner::class)
class PersonPhotoRefFetcherTest {
  @get:Rule val tempFolder = TemporaryFolder()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private val repository = FakePersonPhotoRepository()
  private val auth = FakeCurrentUser("u1")
  private val profiles = FakeCurrentProfile(UserProfile(uid = "u1", circleIds = listOf("c1")))
  private val active = FakeActiveCircle("c1")
  private val circles = FakeCareCircles()
  private val cache = ActivePhotoCircle(profiles, active, circles, auth)
  private val path = "careCircles/c1/people/p/1.jpg"

  init {
    circles.circles["c1"] =
        CareCircle(
            id = "c1",
            storageBucket = "bucket",
            personPhotos = mapOf("p" to path),
        )
  }

  private fun fetcher(ref: PersonPhotoRef = PersonPhotoRef("p")) =
      PersonPhotoRefFetcher.Factory({ cache }, { repository })
          .create(ref, Options(context), ImageLoader(context))

  @Test
  fun givesTheBytesOfTheFileStoredForThatPerson() = runTest {
    val file = tempFolder.newFile().apply { writeText("photo bytes") }
    repository.files[path] = file

    val result = fetcher().fetch() as SourceFetchResult

    assertEquals(DataSource.DISK, result.dataSource)
    assertEquals("photo bytes", result.source.use { it.source().readUtf8() })
    assertEquals(listOf("getPhotoFile c1:$path"), repository.calls)
    assertEquals("c1", repository.lastCircle?.id)
    assertEquals("bucket", repository.lastCircle?.storageBucket)
  }

  @Test
  fun aBlankPersonIdFailsBeforeReadingTheCircle() = runTest {
    val error = runCatching { fetcher(PersonPhotoRef(" ")).fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertTrue(error?.cause is NoSuchElementException)
    assertEquals(0, circles.reads)
    assertEquals(emptyList<String>(), repository.calls)
  }

  @Test
  fun noActiveCircleIsWrapped() = runTest {
    auth.currentUser = null

    val error = runCatching { fetcher().fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertTrue(error?.cause is NoSuchElementException)
    assertEquals(emptyList<String>(), repository.calls)
  }

  @Test
  fun aMissingPathIsWrapped() = runTest {
    circles.circles["c1"] = CareCircle(id = "c1", storageBucket = "bucket")

    val error = runCatching { fetcher().fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertTrue(error?.cause is NoSuchElementException)
    assertEquals(emptyList<String>(), repository.calls)
  }

  @Test
  fun aBlankPathIsWrapped() = runTest {
    circles.circles["c1"] =
        CareCircle(id = "c1", storageBucket = "bucket", personPhotos = mapOf("p" to " "))

    val error = runCatching { fetcher().fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertEquals(emptyList<String>(), repository.calls)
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
    repository.files[path] = File(tempFolder.root, "missing.jpg")

    val error = runCatching { fetcher().fetch() }.exceptionOrNull()

    assertTrue(error is PersonPhotoUnavailableException)
    assertTrue(error?.cause is FileNotFoundException)
  }

  @Test
  fun aCancelledLookupIsNotWrappedAsUnavailable() = runTest {
    val started = CompletableDeferred<Unit>()
    circles.onGet = {
      started.complete(Unit)
      awaitCancellation()
    }
    val fetch = async { fetcher().fetch() }
    started.await()

    fetch.cancel()
    val error = runCatching { fetch.await() }.exceptionOrNull()

    assertTrue(error is kotlin.coroutines.cancellation.CancellationException)
  }

  @Test
  fun theFactoryAsksForTheCircleAndTheRepositoryWhenThePhotoIsLoaded() {
    var circleCalls = 0
    var repositoryCalls = 0
    val factory =
        PersonPhotoRefFetcher.Factory(
            {
              circleCalls++
              cache
            },
            {
              repositoryCalls++
              repository
            },
        )

    factory.create(PersonPhotoRef("p"), Options(context), ImageLoader(context))

    assertEquals(1, circleCalls)
    assertEquals(1, repositoryCalls)
  }
}
