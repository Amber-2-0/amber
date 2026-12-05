// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

/**
 * The user signed in on this phone, as the repositories see it, so they don't each read
 * FirebaseAuth.
 */
fun interface SignedInUser {
  /** The signed-in user's uid, or null if nobody is signed in. */
  fun uid(): String?
}

/** The user signed in to [auth], read again on each call. */
fun firebaseSignedInUser(auth: FirebaseAuth = Firebase.auth) = SignedInUser {
  auth.currentUser?.uid
}
