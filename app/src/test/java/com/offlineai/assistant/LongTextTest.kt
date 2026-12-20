package com.offlineai.assistant

import com.offlineai.assistant.chat.LongText
import com.offlineai.assistant.chat.QuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

  @Test fun aLongPastedTextIsReadInPartsOnlyWhereNotesAreEnough() {
    assertTrue(LongText.canReadInParts(null))
    assertTrue(LongText.canReadInParts(QuickAction.SUMMARISE))
    assertTrue(LongText.canReadInParts(QuickAction.EXPLAIN))
    assertFalse(LongText.canReadInParts(QuickAction.TRANSLATE))
    assertFalse(LongText.canReadInParts(QuickAction.GRAMMAR))
  }

  @Test fun pastedTextIsNamedAsPastedNotAsAFile() {
    val p = LongText.withNotes("Go on", listOf(LongText.PASTED_NAME to listOf("one")), skipped = false)
    assertTrue(p, p.startsWith("The person pasted a long text. It was read in 1 parts"))
    val notes = LongText.notesPrompt(LongText.PASTED_NAME, 1, 3, "What is due?", "chunk")
    assertTrue(notes, notes.contains("of a long text the person pasted."))
  }

  @Test fun theOpeningIsShortAndOnOneLine() {
    assertEquals("Please summarise this report", LongText.opening("Please summarise\n\nthis   report"))
    val long = LongText.opening("word ".repeat(200), max = 20)
    assertTrue(long, long.length <= 21 && long.endsWith("…"))
    assertTrue(LongText.pastedStandIn("Hi there").contains("It begins: \"Hi there\""))
  }
}
