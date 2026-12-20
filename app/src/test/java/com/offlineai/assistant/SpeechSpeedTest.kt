package com.offlineai.assistant

import com.offlineai.assistant.voice.ListenLanguages
import com.offlineai.assistant.voice.SpeechSpeed
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechSpeedTest {
  @Test
  fun unknownOrMissingNamesFallBackToNormal() {
    assertEquals(SpeechSpeed.NORMAL, SpeechSpeed.fromName(null))
    assertEquals(SpeechSpeed.NORMAL, SpeechSpeed.fromName("WARP"))
    assertEquals(SpeechSpeed.FASTER, SpeechSpeed.fromName("FASTER"))
  }

  @Test
  fun speedsGrowInOrder() {
    val rates = SpeechSpeed.entries.map { it.rate }
    assertEquals(rates.sorted(), rates)
    assertEquals(1.0f, SpeechSpeed.NORMAL.rate)
  }

  @Test
  fun listenLanguagesOnlyAllowKnownTags() {
    assertEquals("ar-AE", ListenLanguages.clean("ar-AE"))
    assertEquals("", ListenLanguages.clean("xx-YY"))
    assertEquals("", ListenLanguages.clean(null))
    assertEquals("Arabic", ListenLanguages.label("ar-AE"))
    assertEquals("Phone's language", ListenLanguages.label(""))
  }
}
