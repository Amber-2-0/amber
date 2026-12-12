// Written by Alaabrine, with assistance from Cursor Agent.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media.picture

import android.content.Context
import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PersonPhotoRepositoryProviderTest {
  private val fake: PersonPhotoRepository = mockk()

  @After
  fun tearDown() {
    unmockkObject(ConnectivityMonitorProvider)
    unmockkStatic(FirebaseApp::class, FirebaseFirestore::class)
    unmockkObject(AuthRepositoryProvider)
  }

  @Test
  fun repositoryIsBuiltOnlyOnce() {
    var builds = 0
    val provider = PersonPhotoRepositoryProvider {
      builds++
      fake
    }

    assertSame(fake, provider.repository)
    assertSame(fake, provider.repository)
    assertEquals(1, builds)
  }

  @Test
  fun repositoryIsBuiltAgainAfterAFactoryFailure() {
    var attempts = 0
    val provider = PersonPhotoRepositoryProvider {
      if (attempts++ == 0) throw IllegalStateException("Firebase not initialized")
      fake
    }

    runCatching { provider.repository }

    assertSame(fake, provider.repository)
  }

  @Test
  fun defaultFactoryBuildsTheFirebaseRepository() {
    // The real monitor needs Android's network service: the repository only keeps it
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.default.monitor } returns FakeConnectivityMonitor()
    val context = mockk<Context>()
    val app = mockk<FirebaseApp>()
    every { app.applicationContext } returns context
    every { context.cacheDir } returns File("people-cache")
    every { context.filesDir } returns File("people-files")
    mockkStatic(FirebaseApp::class, FirebaseFirestore::class)
    every { FirebaseApp.getInstance() } returns app
    every { FirebaseFirestore.getInstance() } returns mockk()
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns mockk()

    val provider = PersonPhotoRepositoryProvider()

    assertEquals(FirebasePersonPhotoRepository::class.java, provider.repository.javaClass)
  }
}
