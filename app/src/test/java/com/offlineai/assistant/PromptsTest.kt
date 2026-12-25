package com.offlineai.assistant

import com.offlineai.assistant.chat.Prompts
import com.offlineai.assistant.chat.QuickAction
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptsTest {
  @Test fun dateLineNamesTheDayDateAndTime() {
    val now = ZonedDateTime.of(2026, 12, 20, 9, 5, 0, 0, ZoneId.of("Asia/Dubai"))
    assertEquals(
      " Today is Sunday 20 December 2026 and the time is 09:05.",
      Prompts.dateLine(now),
    )
  }

  @Test fun grammarSpellsOutWordOrderOnlyWhenTheWriterIsInAList() {
    val withList = Prompts.build(QuickAction.GRAMMAR, "me and my freind goes to the mall yesterday")
    assertTrue(withList.contains("put the others first"))
    val without = Prompts.build(QuickAction.GRAMMAR, "she dont like coffee")
    assertFalse(without.contains("put the others first"))
  }

  @Test
  fun messagesWithFiguresAreAnsweredSteadily() {
    assertEquals(0.3, Prompts.temperatureFor(1.0, listOf("How far is 5 miles?")), 0.0)
    assertEquals(0.3, Prompts.temperatureFor(1.0, listOf("It costs 40 a month", "and in a year?")), 0.0)
    assertEquals(1.0, Prompts.temperatureFor(1.0, listOf("Write a poem about the sea")), 0.0)
    assertEquals(0.3, Prompts.temperatureFor(0.3, listOf("Fix this")), 0.0)
  }
}
