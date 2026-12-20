package com.offlineai.assistant

import com.offlineai.assistant.chat.FollowUp
import com.offlineai.assistant.chat.TranslateFollowUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowUpTest {
  @Test fun everyFollowUpHasItsOwnLabelAndAPoliteRequest() {
    assertEquals(FollowUp.entries.size, FollowUp.entries.map { it.label }.toSet().size)
    for (f in FollowUp.entries) {
      assertTrue(f.prompt.startsWith("Please "))
      assertTrue(f.prompt.endsWith("."))
    }
  }

  @Test fun translateOffersTheRightLanguage() {
    // An English answer: the language last used in Translate, or Arabic.
    assertEquals("Arabic", TranslateFollowUp.target("The museum opens at 10.", null))
    assertEquals("Filipino", TranslateFollowUp.target("The museum opens at 10.", "Filipino"))
    assertEquals("Arabic", TranslateFollowUp.target("The museum opens at 10.", "English"))
    assertEquals("Arabic", TranslateFollowUp.target("The museum opens at 10.", "Klingon"))
    // An answer in another script goes to English.
    assertEquals("English", TranslateFollowUp.target("يفتح المتحف الساعة 10", "Arabic"))
    assertEquals("Translate to Arabic", TranslateFollowUp.label("Arabic"))
    assertTrue(TranslateFollowUp.prompt("Arabic").startsWith("Please translate that answer into Arabic."))
  }
}
