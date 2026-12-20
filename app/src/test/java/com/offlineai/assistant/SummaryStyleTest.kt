package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.QuickOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryStyleTest {
  @Test fun summaryKindsChangeTheShapeOfTheAnswer() {
    assertTrue(Prompts.build(QuickAction.SUMMARISE, "text").contains("three to five most important points"))
    val brief = Prompts.build(QuickAction.SUMMARISE, "text", mapOf(QuickOptions.SUMMARY to QuickOptions.SUMMARY_BRIEF))
    assertTrue(brief.contains("no more than two sentences"))
    val detailed =
      Prompts.build(QuickAction.SUMMARISE, "text", mapOf(QuickOptions.SUMMARY to QuickOptions.SUMMARY_DETAILED))
    assertTrue(detailed.contains("up to ten important points"))
    assertTrue(detailed.endsWith("Text:\ntext"))
    assertEquals("Summarise", Prompts.describe(QuickAction.SUMMARISE, emptyMap()))
    assertEquals(
      "Summarise · Detailed",
      Prompts.describe(QuickAction.SUMMARISE, mapOf(QuickOptions.SUMMARY to QuickOptions.SUMMARY_DETAILED)),
    )
  }

  @Test fun onlyRealChoicesAreRemembered() {
    assertTrue(QuickOptions.isValid(QuickOptions.LANGUAGE, "Arabic"))
    assertTrue(QuickOptions.isValid(QuickOptions.SUMMARY, QuickOptions.SUMMARY_BRIEF))
    assertTrue(QuickOptions.isValid(QuickOptions.REWRITE_STYLE, QuickOptions.REWRITE_SHORTER))
    assertFalse(QuickOptions.isValid(QuickOptions.LANGUAGE, "Klingon"))
    assertFalse(QuickOptions.isValid(QuickOptions.SUMMARY, null))
    assertFalse(QuickOptions.isValid(QuickOptions.TONE, QuickOptions.TONE_FORMAL))
  }
}
