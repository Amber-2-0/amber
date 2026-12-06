// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.Source
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FirestoreReadsTest {
  private val fromServer = mockk<DocumentSnapshot>()
  private val fromCache = mockk<DocumentSnapshot>()
  private val document = mockk<DocumentReference>()

  private fun offline(message: String) = FirebaseFirestoreException(message, Code.UNAVAILABLE)

  @Test
  fun serverAnswers_returnsItWithoutReadingTheCache() = runTest {
    every { document.get(Source.SERVER) } returns Tasks.forResult(fromServer)

    assertSame(fromServer, document.getFromServerOrCache())
    verify(exactly = 0) { document.get(Source.CACHE) }
  }

  @Test
  fun serverUnreachable_readsTheCache() = runTest {
    every { document.get(Source.SERVER) } returns Tasks.forException(offline("offline"))
    every { document.get(Source.CACHE) } returns Tasks.forResult(fromCache)

    assertSame(fromCache, document.getFromServerOrCache())
  }

  @Test
  fun serverSlow_readsTheCacheOnceTheWaitIsOver() = runTest {
    // A server read that never answers, like a phone that doesn't know yet that it is offline
    every { document.get(Source.SERVER) } returns TaskCompletionSource<DocumentSnapshot>().task
    every { document.get(Source.CACHE) } returns Tasks.forResult(fromCache)

    val read = async { document.getFromServerOrCache() }
    advanceTimeBy(SERVER_READ_WAIT.inWholeMilliseconds - 1)
    runCurrent()
    assertFalse(read.isCompleted)

    advanceTimeBy(2)
    runCurrent()
    assertTrue(read.isCompleted)
    assertSame(fromCache, read.await())
  }

  @Test
  fun serverSlowAndNotInTheCache_waitsForTheServer() = runTest {
    // A slow connection on the first read of a document: only the server has it
    val serverRead = TaskCompletionSource<DocumentSnapshot>()
    every { document.get(Source.SERVER) } returns serverRead.task
    every { document.get(Source.CACHE) } returns Tasks.forException(offline("not in cache"))

    val read = async { document.getFromServerOrCache() }
    advanceTimeBy(SERVER_READ_WAIT.inWholeMilliseconds + 1)
    runCurrent()
    assertFalse(read.isCompleted)

    serverRead.setResult(fromServer)
    assertSame(fromServer, read.await())
    // The read that was waiting is used, not a new one
    verify(exactly = 1) { document.get(Source.SERVER) }
  }

  @Test
  fun neverReadOnThisPhone_failsAsUnavailable() = runTest {
    every { document.get(Source.SERVER) } returns Tasks.forException(offline("offline"))
    every { document.get(Source.CACHE) } returns Tasks.forException(offline("not in cache"))

    try {
      document.getFromServerOrCache()
      fail("A document missing from the cache should fail")
    } catch (exception: FirebaseFirestoreException) {
      assertEquals(Code.UNAVAILABLE, exception.code)
    }
  }

  @Test
  fun serverRefusesTheRead_failsWithoutReadingTheCache() = runTest {
    val denied = FirebaseFirestoreException("denied", Code.PERMISSION_DENIED)
    every { document.get(Source.SERVER) } returns Tasks.forException(denied)

    try {
      document.getFromServerOrCache()
      fail("A refused read should fail")
    } catch (exception: FirebaseFirestoreException) {
      assertSame(denied, exception)
    }
    // The cache could hold a document the user may no longer read
    verify(exactly = 0) { document.get(Source.CACHE) }
  }
}
