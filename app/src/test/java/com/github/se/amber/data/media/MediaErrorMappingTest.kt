// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.net.UnknownHostException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.test.runTest
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaErrorMappingTest {

  private fun storageError(code: Int): StorageException = mockk {
    every { errorCode } returns code
    every { isRecoverableException } returns false
    every { cause } returns null
  }

  private fun firestoreError(code: FirebaseFirestoreException.Code) =
      FirebaseFirestoreException("failed", code)

  @Test
  fun everyKindOfFailure_becomesItsMediaError_keepingItAsCause() {
    val cases =
        listOf(
            IllegalArgumentException("no author") to MediaError.InvalidMedia::class,
            IOException("cut", UnknownHostException("firebasestorage.googleapis.com")) to
                MediaError.Network::class,
            firestoreError(FirebaseFirestoreException.Code.UNAVAILABLE) to
                MediaError.Network::class,
            firestoreError(FirebaseFirestoreException.Code.PERMISSION_DENIED) to
                MediaError.PermissionDenied::class,
            firestoreError(FirebaseFirestoreException.Code.UNAUTHENTICATED) to
                MediaError.NotAuthenticated::class,
            firestoreError(FirebaseFirestoreException.Code.NOT_FOUND) to MediaError.NotFound::class,
            firestoreError(FirebaseFirestoreException.Code.INTERNAL) to MediaError.Unknown::class,
            storageError(StorageException.ERROR_NOT_AUTHORIZED) to
                MediaError.PermissionDenied::class,
            storageError(StorageException.ERROR_NOT_AUTHENTICATED) to
                MediaError.NotAuthenticated::class,
            storageError(StorageException.ERROR_OBJECT_NOT_FOUND) to MediaError.NotFound::class,
            storageError(StorageException.ERROR_UNKNOWN) to MediaError.Unknown::class,
            IOException("disk full") to MediaError.LocalStorage::class,
            JSONException("NaN latitude") to MediaError.LocalStorage::class,
            IllegalStateException("bug") to MediaError.Unknown::class,
        )

    for ((failure, expected) in cases) {
      val error = failure.toMediaError()
      assertEquals("$failure", expected, error::class)
      assertSame("$failure", failure, error.cause)
    }
  }

  @Test
  fun aMediaError_staysAsItIs() {
    val error = MediaError.NotFound(IOException("gone"))

    assertSame(error, error.toMediaError())
  }

  @Test
  fun mediaResultOf_givesTheValue_orTheFailureAsAMediaError_andRethrowsACancellation() = runTest {
    assertEquals(Result.success("file"), mediaResultOf { "file" })

    val failure = mediaResultOf { throw IllegalArgumentException("a text has no file") }
    assertTrue(failure.exceptionOrNull() is MediaError.InvalidMedia)

    val stopped = CancellationException("left the screen")
    assertSame(
        stopped,
        assertThrows(CancellationException::class.java) { mediaResultOf { throw stopped } },
    )
  }
}
