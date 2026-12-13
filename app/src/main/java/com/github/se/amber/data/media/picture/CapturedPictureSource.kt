// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Alaabrine, with assistance from Cursor.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import android.content.ContentResolver
import android.content.Context
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.github.se.amber.data.helpers.deleteOrWarn
import com.github.se.amber.data.media.PICTURE_EXTENSION
import com.google.firebase.Firebase
import com.google.firebase.app
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The folder in the application cache that holds captured pictures. Must match the path in
 * res/xml/file_paths.xml; `CapturedPictureSourceAndroidTest` fails if they differ, as the
 * FileProvider then refuses to share a capture.
 */
const val CAPTURED_PICTURES_DIR = "captured_pictures"

/**
 * The folder for add-person photo captures, kept apart from [CAPTURED_PICTURES_DIR] so a person's
 * capture never deletes a memory capture. Must also match res/xml/file_paths.xml.
 */
const val CAPTURED_PERSON_PICTURES_DIR = "captured_person_pictures"

/**
 * Provides the temporary files the camera app saves captured pictures to. It has a single owner:
 * each new capture deletes every other one, so only the picture passed as `keeping` survives.
 */
interface CapturedPictureSource {
  /**
   * Creates an empty temporary picture for the camera app to write to. Older captures are deleted:
   * private pictures can be left behind if the app dies before they are used.
   *
   * @param keeping A URI from an earlier call whose picture is still in use, if any.
   * @return The string representation of the picture's content URI.
   */
  suspend fun newCaptureUri(keeping: String? = null): String

  /**
   * Reads a picture the camera app finished writing.
   *
   * @param uri A URI returned by [newCaptureUri].
   * @return The local picture and its pixel dimensions.
   */
  suspend fun read(uri: String): PickedImage

  /**
   * Deletes a temporary picture that won't be used.
   *
   * @param uri A URI returned by [newCaptureUri].
   */
  suspend fun discard(uri: String)
}

/**
 * Keeps captured pictures in the application cache and shares them through the app's FileProvider.
 *
 * @param context The context used to access the application cache and the FileProvider.
 * @param ioDispatcher The dispatcher used for file operations.
 * @param captureDirectory The cache folder this source owns. Each source needs its own folder, as a
 *   new capture deletes everything else in it.
 */
class CapturedPictureSourceAndroid(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    captureDirectory: String = CAPTURED_PICTURES_DIR,
) : CapturedPictureSource {
  private val appContext = context.applicationContext
  private val captureDir = File(appContext.cacheDir, captureDirectory)
  private val authority = "${appContext.packageName}.fileprovider"

  override suspend fun newCaptureUri(keeping: String?): String =
      withContext(ioDispatcher) {
        captureDir.mkdirs()
        val kept = keeping?.let(::fileOf)
        captureDir.listFiles()?.filter { it != kept }?.forEach(::delete)
        val file = File.createTempFile("captured_", ".$PICTURE_EXTENSION", captureDir)
        FileProvider.getUriForFile(appContext, authority, file).toString()
      }

  override suspend fun read(uri: String): PickedImage =
      withContext(ioDispatcher) { decodePickedImage(fileOf(uri)) }

  override suspend fun discard(uri: String) {
    withContext(ioDispatcher) { delete(fileOf(uri)) }
  }

  /** A file that can't be deleted is deleted with the next capture's leftovers. */
  private fun delete(file: File) {
    file.deleteOrWarn(TAG, "Couldn't delete the capture ${file.name}")
  }

  /**
   * The file behind a URI from [newCaptureUri]: it is named after the URI's last segment.
   *
   * @throws IllegalArgumentException If the URI isn't one of this source's captures, so a segment
   *   such as `..%2Fx` can't reach a file outside the capture folder.
   */
  private fun fileOf(uri: String): File {
    val parsed = uri.toUri()
    require(parsed.scheme == ContentResolver.SCHEME_CONTENT && parsed.authority == authority) {
      "Not a captured picture URI"
    }
    require(parsed.pathSegments.size == 2 && parsed.pathSegments.first() == captureDir.name) {
      "Not a capture belonging to this source"
    }
    val file = File(captureDir, requireNotNull(parsed.lastPathSegment) { "Invalid picture URI" })
    require(file.canonicalFile.parentFile == captureDir.canonicalFile) {
      "Not a captured picture URI"
    }
    return file
  }
}

private const val TAG = "CapturedPictureSource"

/** Lazily initialized provider for the Android captured-picture source. */
val capturedPictures: CapturedPictureSource by lazy {
  CapturedPictureSourceAndroid(Firebase.app.applicationContext)
}

/** Lazily initialized provider for the add-person photo captures, in their own folder. */
val capturedPersonPictures: CapturedPictureSource by lazy {
  CapturedPictureSourceAndroid(
      context = Firebase.app.applicationContext,
      captureDirectory = CAPTURED_PERSON_PICTURES_DIR,
  )
}
