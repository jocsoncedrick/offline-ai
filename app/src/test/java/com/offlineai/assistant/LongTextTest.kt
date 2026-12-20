package com.offlineai.assistant

import com.offlineai.assistant.chat.LongText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LongTextTest {
  @Test fun splitsAtParagraphEnds() {
    val text = ("a".repeat(60) + "\n\n") + ("b".repeat(60) + "\n\n") + "c".repeat(60)
    val parts = LongText.chunks(text, 100)
    assertEquals(listOf("a".repeat(60), "b".repeat(60), "c".repeat(60)), parts)
  }

  @Test fun noTextIsLostWhenThereIsNoGoodPlaceToCut() {
    val text = "x".repeat(250)
    val parts = LongText.chunks(text, 100)
    assertEquals(3, parts.size)
    assertEquals(text, parts.joinToString(""))
  }

  @Test fun shortTextIsOnePart() {
    assertEquals(listOf("hello"), LongText.chunks("hello", 100))
    assertTrue(LongText.chunks("   ", 100).isEmpty())
  }

  @Test fun notesReplaceTheFile() {
    val p = LongText.withNotes("Summarise it", listOf("a.txt" to listOf("one", "two")), skipped = true)
    assertTrue(p, p.contains("\"a.txt\""))
    assertTrue(p, p.contains("Part 2: two"))
    assertTrue(p, p.contains("only the first parts were read"))
    assertTrue(p, p.endsWith("Summarise it"))
  }
}
