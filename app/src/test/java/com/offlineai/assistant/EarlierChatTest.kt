package com.offlineai.assistant

import com.offlineai.assistant.chat.EarlierChat
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EarlierChatTest {
  private fun pair(n: Int) = EarlierChat.Pair("r$n", "question $n", "answer $n")

  @Test
  fun everythingIsAddedWhenNothingWasSaved() {
    val dropped = listOf(pair(1), pair(2))
    assertEquals(dropped, EarlierChat.toAdd(null, dropped))
    assertFalse(EarlierChat.buildsOn(null, dropped))
  }

  @Test
  fun onlyNewlyDroppedPairsAreAdded() {
    val saved = EarlierChat.Saved("r2", "They own a Suzuki Swift.")
    val dropped = listOf(pair(1), pair(2), pair(3))
    assertEquals(listOf(pair(3)), EarlierChat.toAdd(saved, dropped))
    assertTrue(EarlierChat.buildsOn(saved, dropped))
  }

  @Test
  fun anUpToDateSummaryNeedsNothingMore() {
    val saved = EarlierChat.Saved("r3", "summary")
    assertEquals(emptyList<EarlierChat.Pair>(), EarlierChat.toAdd(saved, listOf(pair(1), pair(2), pair(3))))
  }

  @Test
  fun aSummaryStillHoldsWhenMoreOfTheChatFits() {
    // The summary went up to r3, but a shorter question lets r3 be shown again.
    val saved = EarlierChat.Saved("r3", "summary")
    val dropped = listOf(pair(1), pair(2))
    assertEquals(emptyList<EarlierChat.Pair>(), EarlierChat.toAdd(saved, dropped, listOf("r3", "r4")))
    assertTrue(EarlierChat.buildsOn(saved, dropped, listOf("r3", "r4")))
  }

  @Test
  fun aSummaryOfMessagesNoLongerThereIsStartedAgain() {
    // The chat was edited, so the answer the summary ended at is gone.
    val saved = EarlierChat.Saved("gone", "old summary")
    val dropped = listOf(pair(1), pair(2))
    assertEquals(dropped, EarlierChat.toAdd(saved, dropped))
    assertFalse(EarlierChat.buildsOn(saved, dropped))
  }

  @Test
  fun promptKeepsTheNewestTextAndThePreviousSummary() {
    val long = (1..20).map { EarlierChat.Pair("r$it", "q$it " + "x".repeat(800), "a$it " + "y".repeat(800)) }
    val prompt = EarlierChat.prompt("They live in Dubai.", long)
    assertTrue(prompt.contains("Summary of what came before:\nThey live in Dubai."))
    assertTrue(prompt.contains("Person: q20 "))
    assertFalse(prompt.contains("Person: q1 "))
    assertTrue(prompt.length < EarlierChat.MAX_NEW_CHARS + 1200)
  }

  @Test
  fun aSingleVeryLongPairIsStillIncluded() {
    val prompt = EarlierChat.prompt(null, listOf(EarlierChat.Pair("r1", "z".repeat(9000), "ok")))
    assertTrue(prompt.contains("Person: " + "z".repeat(EarlierChat.MAX_MESSAGE_CHARS) + "\n"))
    assertFalse(prompt.contains("Summary of what came before"))
  }

  @Test
  fun cleanRemovesHeadingsAndCapsLength() {
    assertEquals("They have a cat.", EarlierChat.clean("**Summary:** They have a cat.\n\n\n"))
    assertEquals("They have a cat.", EarlierChat.clean("**Summary**: They have a cat."))
    assertEquals("لديهم قطة.", EarlierChat.clean("ملخص: لديهم قطة."))
    val capped = EarlierChat.clean("word ".repeat(1000))
    assertTrue(capped.length <= EarlierChat.MAX_CHARS + 1)
    assertTrue(capped.endsWith("…"))
  }

  @Test
  fun savedSummaryRoundTrips() {
    val saved = EarlierChat.Saved("r7", "They prefer morning flights.")
    assertEquals(saved, EarlierChat.fromJson(saved.toJson()))
    assertNull(EarlierChat.fromJson(JSONObject().put("covers", "r1")))
  }

  @Test
  fun systemLineCarriesTheSummary() {
    assertTrue(EarlierChat.systemLine("They have two kids.").endsWith("\nThey have two kids."))
  }
}
