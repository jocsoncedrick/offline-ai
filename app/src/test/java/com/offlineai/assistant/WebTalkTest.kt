package com.offlineai.assistant

import com.offlineai.assistant.web.WebIntent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebTalkTest {
  @Test
  fun standingInstructionsDoNotBringUpSearching() {
    val prompt = AppConfig.SYSTEM_PROMPT.lowercase()
    assertFalse("search" in prompt)
    assertFalse("internet" in prompt)
    assertFalse("web" in prompt)
  }

  @Test
  fun onlyQuestionsAboutTheWebAreTold() {
    assertTrue(WebIntent.asksAboutTheWeb("Can you search the web?"))
    assertTrue(WebIntent.asksAboutTheWeb("Are you connected to the internet"))
    assertTrue(WebIntent.asksAboutTheWeb("Can you search for me?"))
    assertTrue(WebIntent.asksAboutTheWeb("هل عندك إنترنت؟"))
    assertFalse(WebIntent.asksAboutTheWeb("Can tell me the word pf hello in korean?"))
    assertFalse(WebIntent.asksAboutTheWeb("What about chinese?"))
    assertFalse(WebIntent.asksAboutTheWeb("How does binary search work?"))
  }
}
