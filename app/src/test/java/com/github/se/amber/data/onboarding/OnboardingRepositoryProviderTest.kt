// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.onboarding

import com.github.se.amber.model.authentication.AuthRepositoryProvider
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

class OnboardingRepositoryProviderTest {
  private val fake: OnboardingRepository = mockk()

  @After
  fun tearDown() {
    unmockkStatic(FirebaseFirestore::class)
    unmockkObject(AuthRepositoryProvider)
  }

  @Test
  fun repositoryIsBuiltByFactory() {
    val provider = OnboardingRepositoryProvider { fake }

    assertSame(fake, provider.repository)
  }

  @Test
  fun repositoryIsBuiltOnlyOnce() {
    var builds = 0
    val provider = OnboardingRepositoryProvider {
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
    val provider = OnboardingRepositoryProvider {
      if (attempts++ == 0) throw IllegalStateException("Firebase not initialized")
      fake
    }

    runCatching { provider.repository }

    assertSame(fake, provider.repository)
  }

  @Test
  fun defaultFactoryBuildsFirebaseRepository() {
    // The app's auth repository needs Firebase: the repository only keeps it
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.repository } returns mockk()
    mockkStatic(FirebaseFirestore::class)
    every { FirebaseFirestore.getInstance() } returns mockk()

    val provider = OnboardingRepositoryProvider()

    assertEquals(FirebaseOnboardingRepository::class.java, provider.repository.javaClass)
  }
}
