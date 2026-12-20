package com.offlineai.assistant

import com.offlineai.assistant.chat.SharedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedTextTest {
  @Test
  fun nothingSharedGivesNothing() {
    assertNull(SharedText.compose(null, null))
    assertNull(SharedText.compose("  ", "\n"))
  }

  @Test
  fun subjectGoesAboveTheText() {
    assertEquals(
      "Dubai Metro hours\nhttps://example.com/metro",
      SharedText.compose("Dubai Metro hours", "https://example.com/metro"),
    )
  }

  @Test
  fun subjectIsNotRepeated() {
    assertEquals(
      "Dubai Metro hours: https://example.com/metro",
      SharedText.compose("Dubai metro hours", "Dubai Metro hours: https://example.com/metro"),
    )
  }

  @Test
  fun onlyOneOfThem() {
    assertEquals("Hello", SharedText.compose(null, " Hello "))
    assertEquals("Title", SharedText.compose("Title", ""))
  }

  @Test
  fun longTextIsCut() {
    assertEquals(SharedText.MAX_CHARS, SharedText.compose(null, "a".repeat(20_000))!!.length)
  }
}
