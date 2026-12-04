// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import com.google.firebase.auth.FirebaseAuth
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignedInUserTest {

  @Test
  fun theUidIsReadAgainOnEachCall() {
    val auth = mockk<FirebaseAuth>()
    val user = firebaseSignedInUser(auth)

    every { auth.currentUser } returns null
    assertNull(user.uid())

    every { auth.currentUser } returns mockk { every { uid } returns UID }
    assertEquals(UID, user.uid())
  }

  private companion object {
    const val UID = "caregiver-1"
  }
}
