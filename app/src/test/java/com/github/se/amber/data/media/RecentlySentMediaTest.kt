// Written by Neha Chakraborty, with assistance from Claude (Anthropic) via Claude Code.

package com.github.se.amber.data.media

import com.github.se.amber.model.media.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecentlySentMediaTest {

  private val recentlySent = RecentlySentMedia()

  private fun text(id: String) = MediaItem.Text(id = id, authorId = AUTHOR, text = TEXT)

  private val first = text("m1")
  private val second = text("m2")
  private val other = text("m3")

  @Test
  fun remembersEachMediaByCircleThenId() {
    recentlySent.remember(CIRCLE, first)
    recentlySent.remember(CIRCLE, second)
    recentlySent.remember(OTHER_CIRCLE, other)

    assertEquals(
        mapOf(
            CIRCLE to mapOf(first.id to first, second.id to second),
            OTHER_CIRCLE to mapOf(other.id to other),
        ),
        recentlySent.all.value,
    )
  }

  @Test
  fun forgettingMediaKeepsTheRestAndForgettingTheLastRemovesTheCircle() {
    recentlySent.remember(CIRCLE, first)
    recentlySent.remember(CIRCLE, second)
    recentlySent.remember(OTHER_CIRCLE, other)

    recentlySent.forget(CIRCLE, listOf(first.id))
    assertEquals(mapOf(second.id to second), recentlySent.all.value[CIRCLE])

    recentlySent.forget(CIRCLE, listOf(second.id))
    assertEquals(mapOf(OTHER_CIRCLE to mapOf(other.id to other)), recentlySent.all.value)
  }

  @Test
  fun forgettingACircleWithoutIdsClearsItAndForgetAllClearsEveryCircle() {
    recentlySent.remember(CIRCLE, first)
    recentlySent.remember(CIRCLE, second)
    recentlySent.remember(OTHER_CIRCLE, other)

    recentlySent.forget(CIRCLE)
    assertEquals(mapOf(OTHER_CIRCLE to mapOf(other.id to other)), recentlySent.all.value)

    recentlySent.forgetAll()
    assertTrue(recentlySent.all.value.isEmpty())
  }

  private companion object {
    const val CIRCLE = "circle-1"
    const val OTHER_CIRCLE = "circle-2"
    const val AUTHOR = "u1"
    const val TEXT = "Hi!"
  }
}
