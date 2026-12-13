// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthRepositoryFirebase
import com.google.firebase.auth.FirebaseAuth
import io.mockk.mockk

/**
 * The app's [AuthRepository] over [auth], for repository tests that sign the user in and out by
 * stubbing `auth.currentUser`. Only [AuthRepository.currentUser] is meant to be used: the
 * credential manager is a relaxed mock.
 */
fun authOf(auth: FirebaseAuth): AuthRepository =
    AuthRepositoryFirebase(credentialManager = mockk(relaxed = true), auth = auth)
