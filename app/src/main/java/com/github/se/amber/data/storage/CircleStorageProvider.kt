// Written by GitHub Copilot.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.storage

import com.github.se.amber.model.circle.CareCircle
import com.github.se.amber.model.circle.hasStorageBucket
import com.google.firebase.storage.FirebaseStorage

/**
 * Resolves the Firebase Storage instance assigned to a care circle.
 *
 * @param storageAt gives the Firebase Storage of a bucket URL (see [bucketUrl]).
 */
class CircleStorageProvider(
    private val storageAt: (String) -> FirebaseStorage = { FirebaseStorage.getInstance(it) },
) {
  fun forCircle(circle: CareCircle): FirebaseStorage {
    require(circle.hasStorageBucket) { "Storage is not ready for care circle ${circle.id}" }
    return storageAt(bucketUrl(circle.storageBucket))
  }

  companion object {
    /** The app-wide instance. Don't use it in tests. */
    val default = CircleStorageProvider()
  }
}

/**
 * The URL Firebase Storage opens the bucket [bucket] by. The emulator set up for a bucket only
 * applies to the instance opened with this same URL.
 */
fun bucketUrl(bucket: String): String = "gs://$bucket"
