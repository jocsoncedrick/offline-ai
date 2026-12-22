package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import com.offlineai.assistant.chat.TextLanguage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLanguageTest {
  @Test fun arabicTextIsArabic() {
    assertTrue(TextLanguage.isArabic("اخبر المدير اني مريض اليوم"))
    assertTrue(TextLanguage.isArabic("موعد في DEWA يوم الأحد"))
  }

  @Test fun englishAndNumbersAreNot() {
    assertFalse(TextLanguage.isArabic("Tell my manager I'm sick today"))
    assertFalse(TextLanguage.isArabic("1250.50 AED"))
    assertFalse(TextLanguage.isArabic(""))
  }

  @Test fun anArabicEmailIsAskedForInArabic() {
    val prompt = Prompts.build(QuickAction.EMAIL, "اخبر المدير اني مريض اليوم")
    assertTrue(prompt.contains("write the subject and the whole email in Arabic"))
    val english = Prompts.build(QuickAction.EMAIL, "tell my manager I'm sick")
    assertFalse(english.contains("in Arabic"))
  }

  @Test fun arabicGrammarGetsArabicHints() {
    assertTrue(Prompts.build(QuickAction.GRAMMAR, "انا ذهبت الى السوق").contains("hamza"))
    assertFalse(Prompts.build(QuickAction.GRAMMAR, "I goed to the shop").contains("hamza"))
  }
}
