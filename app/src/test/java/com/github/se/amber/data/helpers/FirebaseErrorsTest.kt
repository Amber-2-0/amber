// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import com.github.se.amber.data.functionsException
import com.github.se.amber.data.offlineFunctionsException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.storage.StorageException
import java.io.IOException
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR as HTTP_SERVER_ERROR
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class FirebaseErrorsTest {

  @Test
  fun everyFirestoreCodeHasItsFailure() {
    for (code in FirebaseFirestoreException.Code.entries - FirebaseFirestoreException.Code.OK) {
      val expected =
          when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> FirebaseFailure.PERMISSION_DENIED
            FirebaseFirestoreException.Code.UNAUTHENTICATED -> FirebaseFailure.NOT_AUTHENTICATED
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> FirebaseFailure.NETWORK
            FirebaseFirestoreException.Code.NOT_FOUND -> FirebaseFailure.NOT_FOUND
            else -> FirebaseFailure.UNKNOWN
          }
      assertEquals(code.name, expected, FirebaseFirestoreException("failed", code).failure)
    }
  }

  @Test
  fun everyFunctionsCodeHasItsFailure() {
    for (code in FirebaseFunctionsException.Code.entries - FirebaseFunctionsException.Code.OK) {
      val expected =
          when (code) {
            FirebaseFunctionsException.Code.PERMISSION_DENIED -> FirebaseFailure.PERMISSION_DENIED
            FirebaseFunctionsException.Code.UNAUTHENTICATED -> FirebaseFailure.NOT_AUTHENTICATED
            FirebaseFunctionsException.Code.UNAVAILABLE,
            FirebaseFunctionsException.Code.DEADLINE_EXCEEDED -> FirebaseFailure.NETWORK
            FirebaseFunctionsException.Code.NOT_FOUND -> FirebaseFailure.NOT_FOUND
            // INTERNAL without an IOException cause is a server error
            else -> FirebaseFailure.UNKNOWN
          }
      assertEquals(code.name, expected, functionsException(code).failure)
    }
  }

  @Test
  fun aFunctionsRequestThatCouldNotBeSentIsANetworkFailure() {
    val offline = offlineFunctionsException()

    assertEquals(FirebaseFailure.NETWORK, offline.failure)
  }

  @Test
  fun everyStorageCodeTheAppReadsHasItsFailure_andNoAnswerIsANetworkFailure() {
    val expected =
        mapOf(
            HTTP_FORBIDDEN to FirebaseFailure.PERMISSION_DENIED,
            HTTP_UNAUTHORIZED to FirebaseFailure.NOT_AUTHENTICATED,
            HTTP_NOT_FOUND to FirebaseFailure.NOT_FOUND,
            HTTP_SERVER_ERROR to FirebaseFailure.UNKNOWN,
        )
    for ((httpCode, failure) in expected) {
      assertEquals("$httpCode", failure, storageException(httpCode).failure)
    }
    // Storage gives no answer its own code: the platform's network error under it says so
    val noAnswer =
        StorageException.fromExceptionAndHttpCode(UnknownHostException("down"), HTTP_SERVER_ERROR)
    assertEquals(FirebaseFailure.NETWORK, checkNotNull(noAnswer).failure)
  }

  @Test
  fun theReasonIsReadFromTheDetails() {
    val code = FirebaseFunctionsException.Code.FAILED_PRECONDITION

    assertEquals("EXPIRED", functionsException(code, mapOf("reason" to "EXPIRED")).reason)
    assertNull(functionsException(code, details = "not a map").reason)
    assertNull(functionsException(code).reason)
  }

  @Test
  fun malformedResponseNamesTheFunction() {
    assertEquals(
        "deleteAccount returned an invalid response",
        malformedResponse("deleteAccount").message,
    )
  }

  @Test
  fun resultOfGivesTheValueOrTheException() {
    val failure = IllegalStateException("failed")

    assertEquals(SUCCESS, resultOf { SUCCESS }.getOrNull())
    assertSame(failure, resultOf<Int> { throw failure }.exceptionOrNull())
  }

  @Test
  fun resultOfRethrowsCancellationAndErrors() {
    assertThrows(CancellationException::class.java) {
      resultOf<Int> { throw CancellationException("stopped") }
    }
    assertThrows(OutOfMemoryError::class.java) { resultOf<Int> { throw OutOfMemoryError() } }
  }

  @Test
  fun mapFailureReplacesOnlyTheFailure() {
    val replacement = IllegalArgumentException("replaced")

    assertEquals(SUCCESS, Result.success(SUCCESS).mapFailure { replacement }.getOrNull())
    assertSame(
        replacement,
        Result.failure<Int>(IOException("failed")).mapFailure { replacement }.exceptionOrNull(),
    )
  }

  private companion object {
    const val SUCCESS = 42
  }

  private fun storageException(httpCode: Int): StorageException =
      checkNotNull(StorageException.fromExceptionAndHttpCode(null, httpCode))
}
