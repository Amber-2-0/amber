// Written by Alaabrine, with assistance from Cursor.

package com.github.se.amber.ui.onboarding.createProfile

import android.content.ActivityNotFoundException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for [openGalleryPicker], the gallery-launch helper used by [ProfilePhotoField]. */
class OpenGalleryPickerTest {
  @Test
  fun successfulLaunchDoesNotCallUnavailable() {
    var launched = false
    var unavailable = 0
    openGalleryPicker(launch = { launched = true }, onUnavailable = { unavailable++ })
    assertTrue(launched)
    assertEquals(0, unavailable)
  }

  @Test
  fun activityNotFoundCallsUnavailable() {
    var unavailable = 0
    openGalleryPicker(
        launch = { throw ActivityNotFoundException("no gallery") },
        onUnavailable = { unavailable++ },
    )
    assertEquals(1, unavailable)
  }

  @Test
  fun securityExceptionCallsUnavailable() {
    var unavailable = 0
    openGalleryPicker(
        launch = { throw SecurityException("blocked") },
        onUnavailable = { unavailable++ },
    )
    assertEquals(1, unavailable)
  }
}
