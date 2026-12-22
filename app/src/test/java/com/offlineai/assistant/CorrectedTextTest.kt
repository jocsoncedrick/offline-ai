package com.offlineai.assistant

import com.offlineai.assistant.chat.CorrectedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
