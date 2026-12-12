// Written by Alaabrine, with assistance from Cursor Agent.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.media.FirebaseMediaFileStorage
import com.github.se.amber.data.media.MediaFileCache
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.firestore.firestore
import java.io.File

/**
 * Holds a single [PersonPhotoRepository], built lazily by `factory` on first access.
 *
 * ViewModels should receive the repository as a constructor parameter (their factory reads it from
 * [default]), so tests can pass a fake instead. With the default factory, the default Firebase app
 * must be initialized before [repository] is first accessed; if building fails, the next access
 * tries again.
 */
class PersonPhotoRepositoryProvider(
    factory: () -> PersonPhotoRepository = {
      val context = Firebase.app.applicationContext
      FirebasePersonPhotoRepository(
          fileStorage = FirebaseMediaFileStorage(ConnectivityMonitorProvider.default.monitor),
          cache = MediaFileCache(File(context.cacheDir, CACHE_DIR)),
          firestore = Firebase.firestore,
          authRepository = AuthRepositoryProvider.default.repository,
          pendingPhoto = File(context.filesDir, PENDING_PHOTO_FILE),
      )
    },
) {
  val repository: PersonPhotoRepository by lazy(factory)

  companion object {
    /** The app-wide instance. Don't use it in tests. */
    val default = PersonPhotoRepositoryProvider()

    private const val CACHE_DIR = "people"
    private const val PENDING_PHOTO_FILE = "pending-person-photo.jpg"
  }
}
