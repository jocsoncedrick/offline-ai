package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PromptsTest {
  @Test fun dateLineNamesTheDayDateAndTime() {
    val now = ZonedDateTime.of(2026, 12, 20, 9, 5, 0, 0, ZoneId.of("Asia/Dubai"))
    assertEquals(
      " Today is Sunday 20 December 2026 and the time is 09:05.",
      Prompts.dateLine(now),
    )
  }
}
