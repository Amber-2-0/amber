// Written by Alaabrine, with assistance from Cursor

package com.github.se.amber.data.media.picture

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.github.se.amber.model.circle.CareCircle
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import okio.buffer
import okio.source

/** A profile photo Coil can load: its circle, the bucket, and the full Storage path. */
data class PersonPhotoFile(
    val circleId: String,
    val storageBucket: String,
    val storagePath: String,
)

/**
 * Opens a [PersonPhotoFile] with [PersonPhotoRepository.getPhotoFile] and hands Coil the bytes. Any
 * failure is a [PersonPhotoUnavailableException], so the photo shows an initial instead.
 */
class PersonPhotoFetcher(
    private val data: PersonPhotoFile,
    private val repository: PersonPhotoRepository,
    private val options: Options,
) : Fetcher {

  override suspend fun fetch(): FetchResult {
    val circle = CareCircle(id = data.circleId, storageBucket = data.storageBucket)
    val file =
        repository.getPhotoFile(circle, data.storagePath).getOrElse {
          throw PersonPhotoUnavailableException(it)
        }
    try {
      return SourceFetchResult(
          source = ImageSource(file.source().buffer(), options.fileSystem),
          mimeType = null,
          dataSource = DataSource.DISK,
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      throw PersonPhotoUnavailableException(e)
    }
  }

  /** [repository] is called only when a photo is loaded. */
  class Factory(private val repository: () -> PersonPhotoRepository) :
      Fetcher.Factory<PersonPhotoFile> {
    override fun create(
        data: PersonPhotoFile,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher = PersonPhotoFetcher(data, repository(), options)
  }
}

/** The profile photo could not be read. The composable shows an initial. */
class PersonPhotoUnavailableException(cause: Throwable) :
    IOException("Couldn't load the profile photo", cause)
