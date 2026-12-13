// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.profile

import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.github.se.amber.data.connectivity.FakeConnectivityMonitor
import com.google.firebase.firestore.FirebaseFirestore
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ProfileRepositoryProviderTest {
  private val fake: ProfileRepository = mockk()

  @After
  fun tearDown() {
    unmockkObject(ConnectivityMonitorProvider)
    unmockkStatic(FirebaseFirestore::class)
    unmockkObject(AuthRepositoryProvider)
  }

  @Test
  fun repositoryIsBuiltByFactory() {
    val provider = ProfileRepositoryProvider { fake }

    assertSame(fake, provider.repository)
  }

  @Test
  fun repositoryIsBuiltOnlyOnce() {
    var builds = 0
    val provider = ProfileRepositoryProvider {
      builds++
      fake
    }

    provider.repository
    provider.repository

    assertEquals(1, builds)
  }

  @Test
  fun repositoryIsRebuiltAfterFactoryFailure() {
    var attempts = 0
    val provider = ProfileRepositoryProvider {
      if (attempts++ == 0) throw IllegalStateException("Firebase not initialized")
      fake
    }

    runCatching { provider.repository }

    assertSame(fake, provider.repository)
  }

  @Test
  fun defaultFactoryBuildsFirebaseRepository() {
    // The real monitor needs Android's network service: the repository only keeps it
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.default.monitor } returns FakeConnectivityMonitor()
    mockkStatic(FirebaseFirestore::class)
    // The real one needs the Firebase app: the repository only reads its user
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns mockk()
    every { FirebaseFirestore.getInstance() } returns mockk()

    val provider = ProfileRepositoryProvider()

    assertEquals(FirebaseProfileRepository::class.java, provider.repository.javaClass)
  }
}
