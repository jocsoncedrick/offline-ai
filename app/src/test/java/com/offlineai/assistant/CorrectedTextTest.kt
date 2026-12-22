package com.offlineai.assistant

import com.offlineai.assistant.chat.CorrectedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectedTextTest {
  @Test
  fun picksTheTextAfterTheChangesList() {
    val answer = "Changes:\n- me → I (pronoun)\n- buyed → bought (past tense)\n\nCorrected text:\nMy friend and I went to the mall yesterday and we bought two shirts."
    assertEquals("My friend and I went to the mall yesterday and we bought two shirts.", CorrectedText.of(answer))
  }

  @Test
  fun takesBoldHeadingsAndTextOnTheSameLine() {
    val answer = "**Changes:**\n* freind → friend\n\n**Corrected text:** \"My friend went home.\""
    assertEquals("My friend went home.", CorrectedText.of(answer))
  }

  @Test
  fun readsArabicHeadings() {
    val answer = "التغييرات:\n- ذهبو ← ذهبوا\n\nالنص المصحح:\nذهبوا إلى السوق."
    assertEquals("ذهبوا إلى السوق.", CorrectedText.of(answer))
  }

  @Test
  fun nothingWithoutAChangesList() {
    assertNull(CorrectedText.of("Corrected text:\nHello there."))
    assertNull(CorrectedText.of("Nothing needed fixing."))
    assertNull(CorrectedText.of("Changes:\n- a → b\n\nCorrected text:\n"))
  }

  @Test fun changesThatChangeNothingAreLeftOut() {
    val answer =
      """
      Changes:
      أنا → أنا (Corrected the spelling)
      امس → أمس (Corrected the spelling)
      - "teh" → "teh"
      freind → friend (Spelling correction)

      Corrected text:
      أنا ذهبت إلى السوق أمس
      """.trimIndent()
    val tidy = CorrectedText.dropUnchanged(answer)
    assertFalse(tidy.contains("أنا → أنا"))
    assertFalse(tidy.contains("\"teh\" → \"teh\""))
    assertTrue(tidy.contains("امس → أمس"))
    assertTrue(tidy.contains("freind → friend"))
    assertEquals("أنا ذهبت إلى السوق أمس", CorrectedText.of(tidy))
  }

  @Test fun otherAnswersAreLeftAlone() {
    val answer = "Use a → b to show the change.\nx → x is fine here."
    assertEquals(answer, CorrectedText.dropUnchanged(answer))
  }
}
