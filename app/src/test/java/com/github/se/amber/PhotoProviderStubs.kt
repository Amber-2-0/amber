// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber

import com.github.se.amber.data.media.picture.FakeCapturedPictureSource
import com.github.se.amber.data.media.picture.FakePersonPhotoRepository
import com.github.se.amber.data.media.picture.PersonPhotoRepositoryProvider
import com.github.se.amber.data.media.picture.SelectedPictureReader
import com.github.se.amber.data.media.picture.capturedPictures
import com.github.se.amber.data.media.picture.reader
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic

/**
 * Replaces the app-wide photo providers with fakes, so a screen that builds its ViewModel from the
 * defaults, such as Create Profile, runs without Firebase. Call `unmockkAll()` afterwards.
 */
internal fun stubDefaultPhotoProviders() {
  mockkObject(PersonPhotoRepositoryProvider.Companion)
  every { PersonPhotoRepositoryProvider.default } returns
      PersonPhotoRepositoryProvider { FakePersonPhotoRepository() }
  mockkStatic("com.github.se.amber.data.media.picture.SelectedPictureReaderKt")
  every { reader } returns SelectedPictureReader { error("No gallery picture") }
  mockkStatic("com.github.se.amber.data.media.picture.CapturedPictureSourceKt")
  every { capturedPictures } returns FakeCapturedPictureSource()
}
