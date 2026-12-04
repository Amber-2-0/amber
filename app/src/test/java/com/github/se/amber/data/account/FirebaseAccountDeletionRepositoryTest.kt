// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.
// Modified by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.account

import com.github.se.amber.model.authentication.AuthRepository
import com.github.se.amber.model.authentication.AuthUser
import com.google.android.gms.tasks.Tasks
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.FirebaseFunctionsException.Code
import com.google.firebase.functions.HttpsCallableReference
import com.google.firebase.functions.HttpsCallableResult
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`

class FirebaseAccountDeletionRepositoryTest {
  private lateinit var callable: HttpsCallableReference
  private lateinit var repository: FirebaseAccountDeletionRepository
  private var clears = 0
  private var clearLocalData: suspend () -> Unit = {}
  private var markerSaves = true
  private val marker =
      object : DeletionMarker {
        override var isSet = false

        override fun set() {
          if (!markerSaves) throw IOException("Disk full")
          isSet = true
        }

        override fun remove() {
          isSet = false
        }
      }
  /** What the server says about the signed-in account: null if it's gone or nobody signed in. */
  private var refreshedUser: suspend () -> AuthUser? = { AuthUser("uid") }
  private var refreshes = 0
  private val authRepository =
      object : AuthRepository by mock(AuthRepository::class.java) {
        override suspend fun refreshCurrentUser(): AuthUser? {
          refreshes++
          return refreshedUser()
        }
      }

  @Before
  fun setUp() {
    val functions = mock(FirebaseFunctions::class.java)
    callable = mock(HttpsCallableReference::class.java)
    `when`(functions.getHttpsCallable("deleteAccount")).thenReturn(callable)
    val localData = LocalAccountData {
      clears++
      clearLocalData()
    }
    repository = FirebaseAccountDeletionRepository(localData, marker, authRepository, functions)
  }

  private fun respondWith(data: Any?) {
    val result = HttpsCallableResult::class.java.getConstructor(Any::class.java).newInstance(data)
    `when`(callable.call()).thenReturn(Tasks.forResult(result))
  }

  private fun functionsException(code: Code, details: Any? = null): FirebaseFunctionsException =
      FirebaseFunctionsException::class
          .java
          .getConstructor(String::class.java, Code::class.java, Any::class.java)
          .newInstance(code.name, code, details)

  /** A request the SDK couldn't send: it wraps the IOException, as it does when offline. */
  private fun offlineException(): FirebaseFunctionsException =
      FirebaseFunctionsException::class
          .java
          .getConstructor(
              String::class.java,
              Code::class.java,
              Any::class.java,
              Throwable::class.java,
          )
          .newInstance("INTERNAL", Code.INTERNAL, null, IOException("Offline"))

  @Test
  fun deleteAccount_mapsEveryFunctionsCodeAsBefore() = runBlocking {
    for (code in Code.entries - Code.OK) {
      `when`(callable.call()).thenReturn(Tasks.forException(functionsException(code)))

      val error = repository.deleteAccount().exceptionOrNull()

      // INTERNAL without an IOException cause and FAILED_PRECONDITION without a known reason are
      // Unknown
      val expected =
          when (code) {
            Code.UNAVAILABLE,
            Code.DEADLINE_EXCEEDED -> AccountDeletionError.Network::class
            Code.UNAUTHENTICATED -> AccountDeletionError.ReauthenticationRequired::class
            else -> AccountDeletionError.Unknown::class
          }
      assertEquals(code.name, expected, error?.let { it::class })
    }
  }

  @Test
  fun confirmedDeletionClearsTheDeviceAndGivesTheFunctionTimeToFinish() = runBlocking {
    respondWith(mapOf("deleted" to true))

    assertTrue(repository.deleteAccount().isSuccess)

    assertEquals(1, clears)
    verify(callable).setTimeout(550L, TimeUnit.SECONDS)
  }

  @Test
  fun everyBackendFailureMapsToItsErrorAndLeavesTheDeviceAlone() = runBlocking {
    val expected =
        listOf(
            functionsException(Code.UNAVAILABLE) to AccountDeletionError.Network,
            functionsException(Code.DEADLINE_EXCEEDED) to AccountDeletionError.Network,
            offlineException() to AccountDeletionError.Network,
            functionsException(Code.UNAUTHENTICATED) to
                AccountDeletionError.ReauthenticationRequired,
            functionsException(
                Code.FAILED_PRECONDITION,
                details = mapOf("reason" to "RECENT_SIGN_IN_REQUIRED"),
            ) to AccountDeletionError.ReauthenticationRequired,
        )
    for ((failure, error) in expected) {
      `when`(callable.call()).thenReturn(Tasks.forException(failure))

      assertSame(failure.code.name, error, repository.deleteAccount().exceptionOrNull())
    }

    assertEquals(0, clears)
  }

  @Test
  fun unexpectedFailuresAndUnconfirmedResponsesAreUnknownAndLeaveTheDeviceAlone() = runBlocking {
    val failures =
        listOf(
            functionsException(Code.INTERNAL),
            functionsException(Code.NOT_FOUND),
            functionsException(Code.PERMISSION_DENIED),
            functionsException(Code.FAILED_PRECONDITION, details = mapOf("reason" to "OTHER")),
            functionsException(Code.FAILED_PRECONDITION, details = "not a map"),
            IllegalStateException("Boom"),
        )
    for (failure in failures) {
      `when`(callable.call()).thenReturn(Tasks.forException(failure))

      val error = repository.deleteAccount().exceptionOrNull() as AccountDeletionError.Unknown

      // not the same instance: coroutines may copy an exception they rethrow
      assertEquals(failure.message, error.source.message)
    }

    for (response in listOf(null, "deleted", mapOf("deleted" to false), emptyMap<String, Any>())) {
      respondWith(response)

      val error = repository.deleteAccount().exceptionOrNull() as AccountDeletionError.Unknown

      assertEquals("deleteAccount returned an invalid response", error.source.message)
    }

    assertEquals(0, clears)
  }

  @Test
  fun cancellingBeforeTheConfirmationLeavesTheDeviceAlone() {
    `when`(callable.call()).thenReturn(Tasks.forException(CancellationException("Cancelled")))

    assertThrows(CancellationException::class.java) { runBlocking { repository.deleteAccount() } }

    assertEquals(0, clears)
  }

  @Test
  fun theMarkerIsSetBeforeTheBackendAndOnlyRemovedWhenItRefusedToStart() = runBlocking {
    // whether the backend may have started deleting the account
    val failures =
        listOf(
            functionsException(Code.UNAVAILABLE) to true,
            offlineException() to true,
            functionsException(Code.INTERNAL) to true,
            functionsException(Code.UNAUTHENTICATED) to false,
            functionsException(
                Code.FAILED_PRECONDITION,
                details = mapOf("reason" to "RECENT_SIGN_IN_REQUIRED"),
            ) to false,
        )
    for ((failure, mayHaveStarted) in failures) {
      marker.remove()
      var markedWhenCalled = false
      `when`(callable.call()).thenAnswer {
        markedWhenCalled = marker.isSet
        Tasks.forException<HttpsCallableResult>(failure)
      }

      repository.deleteAccount()

      assertTrue(failure.code.name, markedWhenCalled)
      assertEquals(failure.code.name, mayHaveStarted, marker.isSet)
    }
  }

  @Test
  fun aMarkerThatCouldNotBeSavedStopsTheDeletionBeforeTheBackend() = runBlocking {
    markerSaves = false

    val error = repository.deleteAccount().exceptionOrNull() as AccountDeletionError.Unknown

    assertEquals("Disk full", error.source.message)
    verifyNoInteractions(callable)
    assertEquals(0, clears)
  }

  @Test
  fun anInterruptedDeletionClearsTheDeviceOnlyIfMarkedAndTheAccountIsGone() = runBlocking {
    refreshedUser = { null }

    repository.finishInterruptedDeletion()
    assertEquals(0, clears)
    assertEquals("the account isn't checked without the marker", 0, refreshes)

    marker.set()
    repository.finishInterruptedDeletion()
    assertEquals(1, clears)
    verifyNoInteractions(callable)
  }

  @Test
  fun anAccountThatMayStillExistKeepsItsDataAndItsMarker() = runBlocking {
    marker.set()
    // still there, or it couldn't be checked: AuthRepositoryFirebaseTest covers which is which
    refreshedUser = { AuthUser("uid") }

    repository.finishInterruptedDeletion()

    assertEquals(0, clears)
    assertTrue(marker.isSet)
  }

  @Test
  fun cancellingWhileCheckingTheAccountOrClearingTheDeviceIsNotReportedAsAFailure() {
    marker.set()
    refreshedUser = { throw CancellationException("Cancelled") }
    assertThrows(CancellationException::class.java) {
      runBlocking { repository.finishInterruptedDeletion() }
    }
    assertEquals(0, clears)

    clearLocalData = { throw CancellationException("Cancelled") }
    assertThrows(CancellationException::class.java) { runBlocking { repository.clearLocalData() } }
  }

  @Test
  fun aDeviceThatCouldNotBeClearedIsReportedAsSuch() = runBlocking {
    respondWith(mapOf("deleted" to true))
    val failure = IOException("Files left")
    clearLocalData = { throw failure }

    val error = repository.deleteAccount().exceptionOrNull()

    assertEquals(
        failure.message,
        (error as AccountDeletionError.LocalDataNotCleared).source.message,
    )
  }

  @Test
  fun clearLocalDataRetriesTheDeviceWithoutCallingTheBackend() = runBlocking {
    val failure = IOException("Files left")
    clearLocalData = { throw failure }
    val error = repository.clearLocalData().exceptionOrNull()
    assertEquals(
        failure.message,
        (error as AccountDeletionError.LocalDataNotCleared).source.message,
    )

    clearLocalData = {}
    assertTrue(repository.clearLocalData().isSuccess)

    assertEquals(2, clears)
    verifyNoInteractions(callable)
  }

  @Test
  fun aGoneAccountThatCouldNotBeClearedIsClearedAgainOnTheNextLaunch() = runBlocking {
    clearLocalData = { throw IOException("Files left") }

    val error = repository.clearGoneAccount().exceptionOrNull()

    assertTrue(error is AccountDeletionError.LocalDataNotCleared)
    assertTrue("the next launch must find the marker", marker.isSet)

    // the next launch: the user was signed out, so nobody is signed in
    refreshedUser = { null }
    clearLocalData = {}
    repository.finishInterruptedDeletion()

    assertEquals(2, clears)
    verifyNoInteractions(callable)
  }

  @Test
  fun aGoneAccountIsClearedEvenIfTheMarkerCannotBeSaved() = runBlocking {
    markerSaves = false

    assertTrue(repository.clearGoneAccount().isSuccess)

    assertEquals(1, clears)
  }

  @Test
  fun aSecondClearWaitsForTheFirstToFinish() = runTest {
    val firstMayFinish = CompletableDeferred<Unit>()
    clearLocalData = { if (clears == 1) firstMayFinish.await() }

    launch { repository.clearLocalData() }
    launch { repository.clearLocalData() }
    runCurrent()
    assertEquals("the second clear waits for the lock", 1, clears)

    firstMayFinish.complete(Unit)
    advanceUntilIdle()
    assertEquals(BOTH_CLEARS, clears)
  }

  private companion object {
    const val BOTH_CLEARS = 2
  }
}
