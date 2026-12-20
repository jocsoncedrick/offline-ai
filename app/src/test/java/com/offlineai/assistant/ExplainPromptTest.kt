package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplainPromptTest {
  @Test fun explainAsksForSimpleWordsAndKeepsTheTextLast() {
    val prompt = Prompts.build(QuickAction.EXPLAIN, "  compound interest  ")
    assertTrue(prompt.contains("simple, everyday words"))
    assertTrue(prompt.endsWith("Text or topic:\ncompound interest"))
    assertEquals(QuickAction.EXPLAIN, QuickAction.byId("explain"))
    assertEquals("Explain simply", Prompts.describe(QuickAction.EXPLAIN, emptyMap()))
  }
}
