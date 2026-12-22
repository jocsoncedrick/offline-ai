package com.offlineai.assistant

import com.offlineai.assistant.llm.FasterAnswers
import org.junit.Assert.assertEquals
import org.junit.Test

class FasterAnswersTest {
  @Test fun offMeansTheNormalWayOnly() {
    assertEquals(listOf(false), FasterAnswers.attempts(false))
  }

  @Test fun onTriesFasterFirstThenFallsBack() {
    assertEquals(listOf(true, false), FasterAnswers.attempts(true))
  }
}
