package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.QuickOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrammarChangesTest {
  private val list = mapOf(QuickOptions.GRAMMAR_CHANGES to QuickOptions.GRAMMAR_CHANGES_LIST)

  @Test fun listingChangesAsksForAChangesListAfterTheText() {
    val plain = Prompts.build(QuickAction.GRAMMAR, "i has a car")
    val listed = Prompts.build(QuickAction.GRAMMAR, "i has a car", list)
    assertTrue(plain.contains("Give only the corrected text"))
    assertFalse(plain.contains("Changes:"))
    assertTrue(listed.contains("Changes:"))
    assertTrue(listed.endsWith("Text:\ni has a car"))
    assertEquals("Fix grammar", Prompts.describe(QuickAction.GRAMMAR, emptyMap()))
    assertEquals("Fix grammar · with changes listed", Prompts.describe(QuickAction.GRAMMAR, list))
  }

  @Test fun theGrammarChoiceIsRemembered() {
    assertTrue(QuickOptions.GRAMMAR_CHANGES in QuickOptions.REMEMBERED)
    assertTrue(QuickOptions.isValid(QuickOptions.GRAMMAR_CHANGES, QuickOptions.GRAMMAR_CHANGES_LIST))
    assertFalse(QuickOptions.isValid(QuickOptions.GRAMMAR_CHANGES, "maybe"))
  }
}
