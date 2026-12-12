// Written by GitHub Copilot.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.storage

import com.github.se.amber.model.circle.CareCircle
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.storage.FirebaseStorage
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CircleStorageProviderTest {

  private val provider = CircleStorageProvider()

  @Before
  fun initializeFirebase() {
    val application = RuntimeEnvironment.getApplication()
    if (FirebaseApp.getApps(application).isEmpty()) {
      FirebaseApp.initializeApp(
          application,
          FirebaseOptions.Builder()
              .setApplicationId("1:123456789012:android:abcdef123456")
              .setApiKey("test-api-key")
              .setProjectId("amber-test")
              .build(),
      )
    }
  }

  @Test
  fun forCircleRejectsMissingStorageBucket() {
    val error =
        assertThrows(IllegalArgumentException::class.java) {
          provider.forCircle(CareCircle(id = "circle-1"))
        }

    assertEquals("Storage is not ready for care circle circle-1", error.message)
  }

  @Test
  fun forCircleRejectsWhitespaceOnlyStorageBucket() {
    val error =
        assertThrows(IllegalArgumentException::class.java) {
          provider.forCircle(CareCircle(id = "circle-1", storageBucket = "  "))
        }

    assertEquals("Storage is not ready for care circle circle-1", error.message)
  }

  @Test
  fun forCircleUsesCircleStorageBucket() {
    val storage = provider.forCircle(CareCircle(id = "circle-1", storageBucket = "circle-bucket"))

    assertEquals("circle-bucket", storage.reference.bucket)
  }

  @Test
  fun forCircleAsksForTheStorageOfTheCircleBucket() {
    val storage = mockk<FirebaseStorage>()
    val asked = mutableListOf<String>()
    val provider = CircleStorageProvider { url -> storage.also { asked += url } }

    assertSame(storage, provider.forCircle(CareCircle(id = "circle-1", storageBucket = "bucket")))
    assertEquals(listOf("gs://bucket"), asked)
  }
}
