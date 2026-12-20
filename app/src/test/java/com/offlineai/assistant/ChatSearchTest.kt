package com.offlineai.assistant

import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatSearch
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatSearchTest {
  private val chat =
    Chat(
      id = "c",
      title = "Holiday plans",
      createdAt = 1,
      updatedAt = 2,
      messages =
        listOf(
          ChatMessage("1", true, "Write an email to my landlord about the broken heater", 1),
          ChatMessage("2", false, "Dear landlord, the **heater** stopped working.", 2),
        ),
    )

  @Test fun findsTitlesAndMessagesIgnoringCase() {
    assertEquals(null, ChatSearch.match(chat, "HOLIDAY")?.snippet)
    assertEquals("c", ChatSearch.match(chat, "HOLIDAY")?.summary?.id)
    assertEquals(
      "Write an email to my landlord about the broken heater",
      ChatSearch.match(chat, "heater")?.snippet,
    )
    assertNull(ChatSearch.match(chat, "bicycle"))
    // Words are found as they appear on screen, without the ** marks.
    assertEquals("2", chat.messages[1].id)
    assertEquals(
      "Dear landlord, the heater stopped working.",
      ChatSearch.match(chat.copy(messages = chat.messages.drop(1)), "the heater stopped")?.snippet,
    )
    assertNull(ChatSearch.match(chat, "  "))
  }

  @Test fun resultsPointAtTheMessageThatMatched() {
    assertEquals("1", ChatSearch.match(chat, "landlord about")?.messageId)
    assertEquals("2", ChatSearch.match(chat, "stopped working")?.messageId)
    // A match on the title alone has no message to show.
    assertNull(ChatSearch.match(chat, "plans")?.messageId)
  }

  @Test fun findsEveryWordInAnyOrder() {
    assertEquals("2", ChatSearch.match(chat, "heater landlord stopped")?.messageId)
    assertEquals("1", ChatSearch.match(chat, "heater landlord")?.messageId)
    assertEquals("c", ChatSearch.match(chat, "plans holiday")?.summary?.id)
    assertNull(ChatSearch.match(chat, "heater bicycle"))
  }

  @Test fun accentsAndArabicVowelMarksAreIgnored() {
    val cafe =
      chat.copy(
        title = "Notes",
        messages = listOf(ChatMessage("1", true, "Meet at the Café Nero", 1), ChatMessage("2", false, "مَرْحَبًا بِكَ", 2)),
      )
    assertEquals("1", ChatSearch.match(cafe, "cafe nero")?.messageId)
    assertEquals("2", ChatSearch.match(cafe, "مرحبا")?.messageId)
    assertEquals("Meet at the Café Nero", ChatSearch.match(cafe, "CAFE")?.snippet)
  }

  @Test fun snippetsShowTheWordsAroundTheMatch() {
    val text = "a ".repeat(60) + "needle" + " b".repeat(60)
    val s = ChatSearch.snippet(text, "needle", width = 30)
    assertEquals(true, s.startsWith("…") && s.endsWith("…") && s.contains("needle"))
    assertEquals("the heater stopped", ChatSearch.snippet("the **heater** stopped", "heater"))
  }

  @Test fun groupsByDay() {
    val zone = ZoneId.of("Asia/Dubai")
    val now = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, zone)
    fun ago(days: Long) = now.minusDays(days).toInstant().toEpochMilli()
    val n = now.toInstant().toEpochMilli()
    assertEquals("Today", ChatSearch.group(ago(0), n, zone))
    assertEquals("Yesterday", ChatSearch.group(ago(1), n, zone))
    assertEquals("Previous 7 days", ChatSearch.group(ago(5), n, zone))
    assertEquals("Previous 30 days", ChatSearch.group(ago(20), n, zone))
    assertEquals("Older", ChatSearch.group(ago(90), n, zone))
  }

  @Test fun arabicSpellingVariantsMatch() {
    val notes =
      chat.copy(
        title = "Notes",
        messages =
          listOf(
            ChatMessage("1", true, "موعد في المدرسة يوم الأحد", 1),
            ChatMessage("2", false, "المبلغ ٢٥٠ درهم على مستشفى", 2),
          ),
      )
    assertEquals("1", ChatSearch.match(notes, "المدرسه")?.messageId)
    assertEquals("1", ChatSearch.match(notes, "الاحد")?.messageId)
    assertEquals("2", ChatSearch.match(notes, "250 درهم")?.messageId)
    assertEquals("2", ChatSearch.match(notes, "مستشفي")?.messageId)
  }

  @Test fun attachedFileNamesAreSearched() {
    val withFile =
      chat.copy(
        messages =
          listOf(
            ChatMessage(
              "f",
              true,
              "What do I spend most on?",
              3,
              attachments = listOf(Attachment("a", "Budget 2027.xlsx", false)),
            ),
            ChatMessage("p", true, "", 4, attachments = listOf(Attachment("b", "lease.pdf", false))),
          )
      )
    val byName = ChatSearch.match(withFile, "budget 2027")
    assertEquals("f", byName?.messageId)
    assertEquals("What do I spend most on? · Attached: Budget 2027.xlsx", byName?.snippet)
    assertEquals("Attached: lease.pdf", ChatSearch.match(withFile, "lease")?.snippet)
    assertNull(ChatSearch.match(withFile, "invoice"))
  }
}
