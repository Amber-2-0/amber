// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.profile

import com.github.se.amber.data.authentication.AuthRepositoryProvider
import com.github.se.amber.data.connectivity.ConnectivityMonitorProvider
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore

/**
 * Holds a single [ProfileRepository], built lazily by `factory` on first access.
 *
 * ViewModels should receive the repository as a constructor parameter (their factory reads it from
 * [default]), so tests can pass a fake instead. With the default factory, the default Firebase app
 * must be initialized before [repository] is first accessed; if building fails, the next access
 * tries again.
 */
class ProfileRepositoryProvider(
    factory: () -> ProfileRepository = {
      FirebaseProfileRepository(
          connectivityMonitor = ConnectivityMonitorProvider.default.monitor,
          authRepository = AuthRepositoryProvider.default.repository,
          firestore = Firebase.firestore,
      )
    },
) {
  val repository: ProfileRepository by lazy(factory)

  companion object {
    /** The app-wide instance. Don't use it in tests. */
    val default = ProfileRepositoryProvider()
  }
}
