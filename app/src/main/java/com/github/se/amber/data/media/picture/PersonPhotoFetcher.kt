// Written by Alaabrine, with assistance from Cursor
// Modified by Alaabrine, with assistance from Cursor

package com.github.se.amber.data.media.picture

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import java.io.IOException
import okio.buffer
import okio.source

/**
 * A person's photo in the signed-in user's active circle.
 *
 * [PersonPhotoRefFetcher] reads the path from that circle. A screen that only has the person id,
 * such as the people board, can show the photo without a storage path.
 */
data class PersonPhotoRef(val personId: String)

/**
 * Opens a [PersonPhotoRef]. It reads the active circle, then the path stored for that person, and
 * hands Coil the bytes from [PersonPhotoRepository.getPhotoFile].
 *
 * No circle, a missing or blank path, or a failed read is a [PersonPhotoUnavailableException], so
 * the photo shows an initial. A blank person id fails before the circle is read. Cancellation is
 * rethrown.
 */
class PersonPhotoRefFetcher(
    private val data: PersonPhotoRef,
    private val circles: ActivePhotoCircle,
    private val repository: PersonPhotoRepository,
    private val options: Options,
) : Fetcher {

  override suspend fun fetch(): FetchResult {
    if (data.personId.isBlank()) {
      throw PersonPhotoUnavailableException(NoSuchElementException(data.personId))
    }
    val circle =
        circles.get()
            ?: throw PersonPhotoUnavailableException(NoSuchElementException("no active circle"))
    val path =
        circle.personPhotos[data.personId]?.takeIf { it.isNotBlank() }
            ?: throw PersonPhotoUnavailableException(NoSuchElementException(data.personId))
    val file =
        repository.getPhotoFile(circle, path).getOrElse {
          throw PersonPhotoUnavailableException(it)
        }
    try {
      return SourceFetchResult(
          source = ImageSource(file.source().buffer(), options.fileSystem),
          mimeType = null,
          dataSource = DataSource.DISK,
      )
    } catch (e: IOException) {
      throw PersonPhotoUnavailableException(e)
    }
  }

  /** [circles] and [repository] are called only when a photo is loaded. */
  class Factory(
      private val circles: () -> ActivePhotoCircle,
      private val repository: () -> PersonPhotoRepository,
  ) : Fetcher.Factory<PersonPhotoRef> {
    override fun create(
        data: PersonPhotoRef,
        options: Options,
        imageLoader: ImageLoader,
    ): Fetcher = PersonPhotoRefFetcher(data, circles(), repository(), options)
  }
}

/** The profile photo could not be read. The composable shows an initial. */
class PersonPhotoUnavailableException(cause: Throwable) :
    IOException("Couldn't load the profile photo", cause)
