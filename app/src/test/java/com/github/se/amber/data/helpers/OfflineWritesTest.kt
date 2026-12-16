// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.helpers

import com.google.android.gms.tasks.TaskCompletionSource
import java.io.IOException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class OfflineWritesTest {
  private val writes = OfflineWrites<String>()

  @Test
  fun onlyARefusedWriteIsReported() = runTest {
    val refusals = mutableListOf<String>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
      writes.refusals.toList(refusals)
    }
    val saved = TaskCompletionSource<Void>()
    val refused = TaskCompletionSource<Void>()

    writes.start({ saved.task }) { "saved: ${it.message}" }
    writes.start({ refused.task }) { "refused: ${it.message}" }
    saved.setResult(null)
    refused.setException(IOException("denied"))

    assertEquals(listOf("refused: denied"), refusals)
  }

  @Test
  fun aWriteThatCannotStartThrowsAtOnce() {
    val failure = IllegalStateException("not started")

    val thrown =
        assertThrows(IllegalStateException::class.java) {
          writes.start({ throw failure }) { "refused" }
        }

    assertSame(failure, thrown)
  }
}
