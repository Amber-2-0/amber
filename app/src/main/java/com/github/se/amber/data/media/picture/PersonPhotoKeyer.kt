// Written by Alaabrine, with assistance from Cursor

package com.github.se.amber.data.media.picture

import coil3.key.Keyer
import coil3.request.Options

/**
 * Keys a [PersonPhotoFile] in Coil's memory cache by its circle and storage path, not by the file
 * Coil happens to open. The same photo is decoded once and reused when a card comes back on screen.
 */
class PersonPhotoKeyer : Keyer<PersonPhotoFile> {
  override fun key(data: PersonPhotoFile, options: Options): String =
      "person/${data.circleId}/${data.storagePath}"
}
