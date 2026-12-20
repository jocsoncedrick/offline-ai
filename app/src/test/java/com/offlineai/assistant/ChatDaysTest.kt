package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatDays
import com.offlineai.assistant.chat.ChatMessage
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDaysTest {
  private val zone = ZoneId.of("Asia/Dubai")
  // Sunday 20 December 2026, 3 PM in Dubai.
  private val now = ZonedDateTime.of(2026, 12, 20, 15, 0, 0, 0, zone).toInstant().toEpochMilli()

  private fun at(y: Int, m: Int, d: Int, h: Int = 10) =
    ZonedDateTime.of(y, m, d, h, 0, 0, 0, zone).toInstant().toEpochMilli()

  private fun msg(id: String, time: Long) = ChatMessage(id, fromUser = id.startsWith("u"), text = id, time = time)

  @Test fun labelsReadLikeAPerson() {
    assertEquals("Today", ChatDays.label(at(2026, 12, 20, 1), now, zone))
    assertEquals("Yesterday", ChatDays.label(at(2026, 12, 19, 23), now, zone))
    assertEquals("Tuesday", ChatDays.label(at(2026, 12, 15), now, zone))
    assertEquals("2 Dec", ChatDays.label(at(2026, 12, 2), now, zone))
    assertEquals("30 Dec 2025", ChatDays.label(at(2025, 12, 30), now, zone))
  }

  @Test fun aOneDayChatHasNoHeadings() {
    val list = listOf(msg("u1", at(2026, 12, 20, 9)), msg("a1", at(2026, 12, 20, 9)))
    assertTrue(ChatDays.headings(list, now, zone).isEmpty())
  }

  @Test fun eachNewDayGetsOneHeading() {
    val list =
      listOf(
        msg("u1", at(2026, 12, 18, 9)),
        msg("a1", at(2026, 12, 18, 9)),
        msg("u2", at(2026, 12, 20, 8)),
        msg("a2", at(2026, 12, 20, 8)),
      )
    assertEquals(mapOf("u1" to "Friday", "u2" to "Today"), ChatDays.headings(list, now, zone))
  }

  @Test fun arabicHeadings() {
    val ar = ChatDays.Words("اليوم", "أمس", java.util.Locale.forLanguageTag("ar"))
    assertEquals("اليوم", ChatDays.label(at(2026, 12, 20, 1), now, zone, ar))
    assertEquals("الثلاثاء", ChatDays.label(at(2026, 12, 15), now, zone, ar))
    val date = ChatDays.label(at(2026, 12, 2), now, zone, ar)
    assertTrue(date, date.startsWith("2 "))
  }
}
