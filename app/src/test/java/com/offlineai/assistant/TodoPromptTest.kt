package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoPromptTest {
  @Test fun todoAsksForANumberedListAndKeepsTheTextLast() {
    val prompt = Prompts.build(QuickAction.TODO, "  call the landlord on Monday  ")
    assertTrue(prompt.contains("to-do list"))
    assertTrue(prompt.contains("do not invent tasks"))
    assertTrue(prompt.endsWith("Text:\ncall the landlord on Monday"))
    assertEquals(QuickAction.TODO, QuickAction.byId("todo"))
    assertEquals("Make to-do list", Prompts.describe(QuickAction.TODO, emptyMap()))
  }
}
