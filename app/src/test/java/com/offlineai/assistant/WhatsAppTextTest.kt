package com.offlineai.assistant

import com.offlineai.assistant.chat.WhatsAppText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppTextTest {
  private val android =
    """
    20/12/2026, 09:12 - Messages and calls are end-to-end encrypted. No one outside of this chat can read them.
    20/12/2026, 09:12 - Sara: Are we still on for Friday?
    20/12/2026, 09:15 - Mark: Yes, 7 pm at the Marina
    Bring the tickets
    20/12/2026, 09:16 - Sara: <Media omitted>
    21/12/2026, 18:02 - Sara: This message was deleted
    21/12/2026, 18:03 - Sara: Running 10 minutes late
    """.trimIndent()

  @Test fun androidExportGetsOneDateADayAndNoTimes() {
    assertTrue(WhatsAppText.isChat(android))
    assertEquals(
      "20/12/2026\nSara: Are we still on for Friday?\nMark: Yes, 7 pm at the Marina\nBring the tickets" +
        "\n\n21/12/2026\nSara: Running 10 minutes late",
      WhatsAppText.compact(android),
    )
  }

  @Test fun iPhoneExportWithSecondsAndHiddenMarks() {
    val chat =
      "[20/12/2026, 21:41:05] Ahmed: Plumber comes Tuesday\n" +
        "[20/12/2026, 21:42:00] Ahmed: \u200eimage omitted\n" +
        "[20/12/2026, 21:43:10] Mark: Ok, I'll leave the key with security\n"
    assertTrue(WhatsAppText.isChat(chat))
    assertEquals(
      "20/12/2026\nAhmed: Plumber comes Tuesday\nMark: Ok, I'll leave the key with security",
      WhatsAppText.compact(chat),
    )
  }

  @Test fun twelveHourClock() {
    val chat =
      "12/20/26, 9:41 PM - Mark: Hi\n12/20/26, 9:42\u202fPM - Sara: Hello\n12/21/26, 8:00 AM - Mark: Morning\n"
    assertTrue(WhatsAppText.isChat(chat))
    assertEquals("12/20/26\nMark: Hi\nSara: Hello\n\n12/21/26\nMark: Morning", WhatsAppText.compact(chat))
  }

  @Test fun isMuchShorter() {
    val long = (1..200).joinToString("\n") { "20/12/2026, 21:${(it % 60).toString().padStart(2, '0')} - Sara: ok $it" }
    assertTrue(WhatsAppText.compact(long).length * 10 < long.length * 6)
  }

  @Test fun ordinaryTextIsLeftAlone() {
    assertFalse(WhatsAppText.isChat("Meeting notes\n20/12/2026 budget review\nAli: send forecast\nSara: wait for Q1"))
    assertFalse(WhatsAppText.isChat("Just one line 20/12/2026, 09:12 - Sara: hi"))
  }
}
