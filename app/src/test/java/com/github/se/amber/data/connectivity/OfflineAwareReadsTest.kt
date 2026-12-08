// Written by Viktor Jurczenko, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.connectivity

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

/** Checks that the reads of OfflineAwareReads pick their source from the monitor. */
class OfflineAwareReadsTest {

  private val document = mockk<DocumentReference>()
  private val query = mockk<Query>()

  @Test
  fun onlineADocumentIsReadAsBefore() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { document.get(Source.DEFAULT) } returns Tasks.forResult(snapshot)

    assertSame(snapshot, document.read(FakeConnectivityMonitor(online = true)))
    verify(exactly = 0) { document.get(Source.CACHE) }
  }

  @Test
  fun offlineADocumentIsReadFromThePhonesCopyOnly() = runTest {
    val snapshot = mockk<DocumentSnapshot>()
    every { document.get(Source.CACHE) } returns Tasks.forResult(snapshot)

    assertSame(snapshot, document.read(FakeConnectivityMonitor(online = false)))
    verify(exactly = 0) { document.get(Source.DEFAULT) }
  }

  @Test
  fun offlineADocumentNotOnThePhoneFailsWithFirestoresError() = runTest {
    val missing =
        FirebaseFirestoreException("not on the phone", FirebaseFirestoreException.Code.UNAVAILABLE)
    every { document.get(Source.CACHE) } returns Tasks.forException(missing)

    try {
      document.read(FakeConnectivityMonitor(online = false))
      fail("Expected the read to fail")
    } catch (e: FirebaseFirestoreException) {
      // passed on as is, so repositories map it to their network error
      assertEquals(FirebaseFirestoreException.Code.UNAVAILABLE, e.code)
    }
  }

  @Test
  fun onlineAQueryRunsAsBefore() = runTest {
    val snapshot = mockk<QuerySnapshot>()
    every { query.get(Source.DEFAULT) } returns Tasks.forResult(snapshot)

    assertSame(snapshot, query.read(FakeConnectivityMonitor(online = true)))
    verify(exactly = 0) { query.get(Source.CACHE) }
  }

  @Test
  fun offlineAQueryRunsOnThePhonesCopyOnly() = runTest {
    val snapshot = mockk<QuerySnapshot>()
    every { query.get(Source.CACHE) } returns Tasks.forResult(snapshot)

    assertSame(snapshot, query.read(FakeConnectivityMonitor(online = false)))
    verify(exactly = 0) { query.get(Source.DEFAULT) }
  }

  @Test
  fun theSourceFollowsTheMonitorAtEachRead() {
    val monitor = FakeConnectivityMonitor(online = true)
    assertEquals(Source.DEFAULT, sourceFor(monitor))

    monitor.isOnline.value = false
    assertEquals(Source.CACHE, sourceFor(monitor))

    monitor.isOnline.value = true
    assertEquals(Source.DEFAULT, sourceFor(monitor))
  }
}
