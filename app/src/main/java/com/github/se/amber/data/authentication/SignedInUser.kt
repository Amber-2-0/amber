// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.authentication

/**
 * The user signed in on this phone, as the repositories see it. They get it from [asSignedInUser],
 * so only [FirebaseAuthRepository] reads FirebaseAuth.
 */
fun interface SignedInUser {
  /** The signed-in user's uid, or null if nobody is signed in. */
  fun uid(): String?
}

/** The user signed in to [this], read again on each call. */
fun AuthRepository.asSignedInUser() = SignedInUser { currentUser?.uid }
