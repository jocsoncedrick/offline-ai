package com.offlineai.assistant

import com.offlineai.assistant.chat.TextCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextCountTest {
  @Test fun spotsTheQuestion() {
    assertTrue(TextCount.wanted("How many words is this?"))
    assertTrue(TextCount.wanted("word count please"))
    assertTrue(TextCount.wanted("count the characters in my bio"))
    assertTrue(TextCount.wanted("كم كلمة في هذا النص"))
    assertFalse(TextCount.wanted("Write me 200 words about Dubai"))
    assertFalse(TextCount.wanted("How many people live in Abu Dhabi?"))
  }

  @Test fun countsWordsSentencesAndParagraphs() {
    val c = TextCount.count("Hello there. How are you?\n\nI am fine, thanks!")
    assertEquals(9, c.words)
    assertEquals(3, c.sentences)
    assertEquals(2, c.paragraphs)
    assertEquals(45, c.characters)
    assertEquals(36, c.withoutSpaces)
    assertEquals(1, c.minutesToRead)
  }

  @Test fun textWithoutAFullStopIsStillOneSentence() {
    assertEquals(1, TextCount.count("just a short note").sentences)
    assertEquals(4, TextCount.count("مرحبا كيف حالك اليوم").words)
  }

  @Test fun findsThePastedText() {
    assertEquals("Dear Sam, see you at 3.", TextCount.pasted("How many words is this:\nDear Sam, see you at 3."))
    assertEquals("Dear Sam, see you at 3.", TextCount.pasted("Dear Sam, see you at 3.\nhow many words?"))
    assertEquals("Fast, private, offline", TextCount.pasted("Count the words in \"Fast, private, offline\""))
    assertEquals("one two three", TextCount.pasted("word count: one two three"))
    assertNull(TextCount.pasted("How many words is your answer?"))
  }

  @Test fun noteUsesFilesThenPastedTextThenLastAnswer() {
    val file = TextCount.note("how many words?", listOf("cv.txt" to "one two three"), null)!!
    assertTrue(file.contains("the file \"cv.txt\": 3 words"))
    val last = TextCount.note("How many words is that?", emptyList(), "Short answer here.")!!
    assertTrue(last.contains("your last answer: 3 words, 18 characters (16 without spaces), 1 sentence and 1 paragraph"))
    assertNull(TextCount.note("How many words should a cover letter have?", emptyList(), "Hi"))
    assertNull(TextCount.note("What is the capital of France?", emptyList(), "Paris"))
  }

  @Test fun arabicQuestionsGetTheSentenceToGive() {
    val note = TextCount.note("كم كلمة في هذا النص؟\nتم تأجيل الاجتماع إلى يوم الخميس الساعة الثالثة. يرجى إحضار العقد.", emptyList(), null)!!
    assertTrue(note.contains("11 words"))
    assertTrue(note.contains("عدد الكلمات: 11"))
    assertTrue(!TextCount.note("how many words?", listOf("a.txt" to "one two"), null)!!.contains("عدد"))
  }
}
