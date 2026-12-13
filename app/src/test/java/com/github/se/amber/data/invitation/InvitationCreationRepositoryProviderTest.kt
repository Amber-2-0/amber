// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.invitation

import com.github.se.amber.data.authentication.AuthRepositoryProvider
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

class InvitationCreationRepositoryProviderTest {
  private val fake: InvitationCreationRepository = mockk()

  @After
  fun tearDown() {
    unmockkStatic(FirebaseFirestore::class)
    unmockkObject(AuthRepositoryProvider)
  }

  @Test
  fun repositoryIsBuiltByFactory() {
    val provider = InvitationCreationRepositoryProvider { fake }

    assertSame(fake, provider.repository)
  }

  @Test
  fun repositoryIsBuiltOnlyOnce() {
    var builds = 0
    val provider = InvitationCreationRepositoryProvider {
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
    val provider = InvitationCreationRepositoryProvider {
      if (attempts++ == 0) throw IllegalStateException("Firebase not initialized")
      fake
    }

    runCatching { provider.repository }

    assertSame(fake, provider.repository)
  }

  @Test
  fun defaultFactoryBuildsFirebaseRepository() {
    mockkStatic(FirebaseFirestore::class)
    // The real one needs the Firebase app: the repository only reads its user
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns mockk()
    every { FirebaseFirestore.getInstance() } returns mockk()

    val provider = InvitationCreationRepositoryProvider()

    assertEquals(FirebaseInvitationCreationRepository::class.java, provider.repository.javaClass)
  }
}
