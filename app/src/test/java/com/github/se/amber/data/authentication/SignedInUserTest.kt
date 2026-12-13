// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.authentication

import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SignedInUserTest {

  @Test
  fun theUidIsReadAgainOnEachCall() {
    val authRepository = mockk<AuthRepository>()
    val user = authRepository.asSignedInUser()

    every { authRepository.currentUser } returns null
    assertNull(user.uid())

    every { authRepository.currentUser } returns AuthUser(UID)
    assertEquals(UID, user.uid())
  }

  private companion object {
    const val UID = "caregiver-1"
  }
}
