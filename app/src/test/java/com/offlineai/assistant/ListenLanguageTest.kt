package com.offlineai.assistant

import com.offlineai.assistant.voice.ListenLanguages
import org.junit.Assert.assertEquals
import org.junit.Test

class ListenLanguageTest {
  @Test fun aPickedLanguageWins() {
    assertEquals("hi-IN", ListenLanguages.effective("hi-IN", AppLanguage.ARABIC))
    assertEquals("ar-AE", ListenLanguages.effective("ar-AE", AppLanguage.ENGLISH))
  }

  @Test fun otherwiseFollowsTheAppLanguage() {
    assertEquals("ar-AE", ListenLanguages.effective("", AppLanguage.ARABIC))
    assertEquals("en-US", ListenLanguages.effective("", AppLanguage.ENGLISH))
  }

  @Test fun otherwiseThePhoneLanguage() {
    assertEquals("", ListenLanguages.effective("", AppLanguage.SYSTEM))
    assertEquals("", ListenLanguages.effective("xx-YY", AppLanguage.SYSTEM))
  }
}
