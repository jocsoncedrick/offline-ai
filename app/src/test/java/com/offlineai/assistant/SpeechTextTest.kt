package com.offlineai.assistant

import com.offlineai.assistant.voice.SpeechText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {
  @Test fun shortTextIsOnePiece() {
    assertEquals(listOf("Hello there."), SpeechText.chunk("  Hello there. "))
    assertTrue(SpeechText.chunk("   ").isEmpty())
  }

  @Test fun longTextIsSplitAtSentencesAndLosesNothing() {
    val text = (1..200).joinToString(" ") { "This is sentence number $it." }
    val parts = SpeechText.chunk(text, 500)
    assertTrue(parts.size > 1)
    assertTrue(parts.all { it.length <= 500 })
    assertTrue(parts.dropLast(1).all { it.endsWith(".") })
    assertEquals(text.split(" ").size, parts.joinToString(" ").split(" ").size)
  }

  @Test fun textWithoutSpacesStillSplits() {
    val parts = SpeechText.chunk("a".repeat(1000), 300)
    assertTrue(parts.all { it.length <= 300 })
    assertEquals(1000, parts.sumOf { it.length })
  }

  @Test fun dictationIsAppended() {
    assertEquals("hello", SpeechText.append("", "hello"))
    assertEquals("hi there", SpeechText.append("hi", " there "))
    assertEquals("hi there", SpeechText.append("hi ", "there"))
    assertEquals("hi", SpeechText.append("hi", "  "))
  }

  @Test fun stopPhrasesEndHandsFreeButQuestionsDoNot() {
    assertTrue(SpeechText.isStopPhrase("Stop."))
    assertTrue(SpeechText.isStopPhrase("OK, that’s all"))
    assertTrue(SpeechText.isStopPhrase("  Thank you, that's all!  "))
    assertTrue(SpeechText.isStopPhrase("خلاص"))
    assertFalse(SpeechText.isStopPhrase("How do I stop a leaking tap?"))
    assertFalse(SpeechText.isStopPhrase("Is that all I need for the visa?"))
    assertFalse(SpeechText.isStopPhrase(""))
  }
}
