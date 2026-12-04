// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data

import android.content.ContentResolver
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalFilesTest {
  @get:Rule val folder = TemporaryFolder()

  @Test
  fun aFileAlreadyGoneCountsAsDeleted() {
    val file = folder.newFile()

    assertTrue(file.deleteIfPresent())
    assertTrue(file.deleteIfPresent())
  }

  @Test
  fun deleteAllTriesEveryFileAndNamesWhatIsLeft() {
    val deleted = folder.newFile()
    // A folder that isn't empty can't be deleted
    val left = folder.newFolder().also { File(it, "inside").createNewFile() }

    val error = assertThrows(IOException::class.java) { deleteAll(listOf(left, deleted), "outbox") }

    assertFalse(deleted.exists())
    assertEquals("Could not delete 1 outbox file(s), e.g. $left", error.message)
  }

  @Test
  fun writeAtomicallyReplacesTheFileAndLeavesNoTemporaryFile() {
    val target = folder.newFile("kept.json").apply { writeText("old") }

    target.writeAtomically("kept", TEMP_SUFFIX, TAG) { it.writeText("new") }

    assertEquals("new", target.readText())
    assertEquals(listOf(target), folder.root.listFiles()?.toList())
  }

  @Test
  fun aFailedWriteKeepsTheOldFileAndLeavesNoTemporaryFile() {
    val target = folder.newFile("kept.json").apply { writeText("old") }

    assertThrows(IOException::class.java) {
      target.writeAtomically("kept", TEMP_SUFFIX, TAG) { throw IOException("Disk full") }
    }

    assertEquals("old", target.readText())
    assertEquals(listOf(target), folder.root.listFiles()?.toList())
  }

  @Test
  fun copyToFileCopiesTheContent() = runBlocking {
    val file = folder.newFile()

    resolverReading(CONTENT).copyToFile(uri, file, cannotOpen = CANNOT_OPEN)

    assertArrayEquals(CONTENT, file.readBytes())
  }

  @Test
  fun copyToFileRefusesContentBiggerThanTheLimit() = runBlocking {
    val error =
        assertThrows(IllegalArgumentException::class.java) {
          runBlocking {
            resolverReading(CONTENT)
                .copyToFile(
                    uri,
                    folder.newFile(),
                    cannotOpen = CANNOT_OPEN,
                    maxBytes = CONTENT.size - 1L,
                    tooBig = TOO_BIG,
                )
          }
        }

    assertEquals(TOO_BIG, error.message)
  }

  @Test
  fun copyToFileRefusesContentItCannotOpen() = runBlocking {
    val resolver = mockk<ContentResolver> { every { openInputStream(uri) } returns null }

    val error =
        assertThrows(IllegalArgumentException::class.java) {
          runBlocking { resolver.copyToFile(uri, folder.newFile(), cannotOpen = CANNOT_OPEN) }
        }

    assertEquals(CANNOT_OPEN, error.message)
  }

  private val uri = mockk<Uri>()

  private fun resolverReading(bytes: ByteArray) =
      mockk<ContentResolver> { every { openInputStream(uri) } returns bytes.inputStream() }

  private companion object {
    const val TAG = "LocalFilesTest"
    const val TEMP_SUFFIX = ".tmp"
    const val CANNOT_OPEN = "Can't open it"
    const val TOO_BIG = "Too big"
    val CONTENT = "some audio".toByteArray()
  }
}
