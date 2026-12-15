// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.appointment

import com.github.se.amber.data.appointment.reminder.ReminderCheckingAppointmentRepository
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

class AppointmentRepositoryProviderTest {
  private val fake: AppointmentRepository = FakeAppointmentRepository()

  @After
  fun tearDown() {
    unmockkObject(ConnectivityMonitorProvider)
    unmockkStatic(FirebaseFirestore::class)
    unmockkObject(AuthRepositoryProvider)
  }

  @Test
  fun repositoryIsBuiltOnlyOnce() {
    var builds = 0
    val provider = AppointmentRepositoryProvider {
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
    val provider = AppointmentRepositoryProvider {
      if (attempts++ == 0) throw IllegalStateException("Firebase not initialized")
      fake
    }

    runCatching { provider.repository }

    assertSame(fake, provider.repository)
  }

  @Test
  fun defaultFactoryBuildsTheFirebaseRepositoryThatChecksTheReminders() {
    // The real monitor needs Android's network service: the repository only keeps it
    mockkObject(ConnectivityMonitorProvider)
    every { ConnectivityMonitorProvider.default.monitor } returns FakeConnectivityMonitor()
    mockkStatic(FirebaseFirestore::class)
    // The real one needs the Firebase app: the repository only reads its user
    mockkObject(AuthRepositoryProvider)
    every { AuthRepositoryProvider.default.repository } returns mockk()
    every { FirebaseFirestore.getInstance() } returns mockk()

    val provider = AppointmentRepositoryProvider()

    assertEquals(ReminderCheckingAppointmentRepository::class.java, provider.repository.javaClass)
  }
}
