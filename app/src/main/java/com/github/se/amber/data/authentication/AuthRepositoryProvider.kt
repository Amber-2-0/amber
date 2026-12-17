// Written by MeiliV, with assistance from OpenAI Codex
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.authentication

import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.app
import com.google.firebase.auth.auth

/**
 * Provides a shared [AuthRepository], initialized lazily on first access.
 *
 * Uses the default Firebase app's application context to create Credential Manager. The default
 * Firebase app must be initialized before [repository] is first accessed.
 */
class AuthRepositoryProvider(
    factory: () -> AuthRepository = {
      FirebaseAuthRepository(
          auth = Firebase.auth,
          credentialManager = CredentialManager.create(Firebase.app.applicationContext),
      )
    },
) {
  val repository: AuthRepository by lazy(factory)

  companion object {
    /** The app-wide instance. Don't use it in tests. */
    val default = AuthRepositoryProvider()
  }
}
