package com.offlineai.assistant

import com.offlineai.assistant.voice.SpeechLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechLanguageTest {
  @Test fun findsTheLanguageFromTheLetters() {
    assertEquals("ar", SpeechLanguage.detect("مرحبا، كيف يمكنني مساعدتك اليوم؟"))
    assertEquals("hi", SpeechLanguage.detect("नमस्ते, मैं आपकी कैसे मदद कर सकता हूँ?"))
    assertEquals("ml", SpeechLanguage.detect("നമസ്കാരം, സുഖമാണോ?"))
    assertEquals("ta", SpeechLanguage.detect("வணக்கம், எப்படி இருக்கிறீர்கள்?"))
    assertEquals("ru", SpeechLanguage.detect("Привет, как дела?"))
    assertEquals("ja", SpeechLanguage.detect("今日はいい天気ですね。"))
    assertEquals("zh", SpeechLanguage.detect("今天天气很好。"))
    assertEquals("ko", SpeechLanguage.detect("안녕하세요"))
  }

  @Test fun tellsUrduAndPersianFromArabic() {
    assertEquals("ur", SpeechLanguage.detect("آپ کیسے ہیں؟ میں ٹھیک ہوں۔"))
    assertEquals("fa", SpeechLanguage.detect("حال شما چطور است؟"))
  }

  @Test fun latinTextAndAFewForeignWordsKeepThePhoneLanguage() {
    assertNull(SpeechLanguage.detect("Hello, how are you today?"))
    assertNull(SpeechLanguage.detect("Marhaba is written مرحبا in Arabic, and it means hello to you."))
    assertNull(SpeechLanguage.detect("123 + 456 = 579"))
  }
}
