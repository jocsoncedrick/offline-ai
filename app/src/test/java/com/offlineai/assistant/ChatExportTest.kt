package com.offlineai.assistant

import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatExport
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.web.WebSource
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatExportTest {
  private val dubai = ZoneId.of("Asia/Dubai")
  private val time = ZonedDateTime.of(2026, 12, 20, 17, 5, 0, 0, dubai).toInstant().toEpochMilli()

  @Test fun writesQuestionsAndPlainAnswersInOrder() {
    val chat =
      Chat(
        id = "c",
        title = "Heater",
        createdAt = time,
        updatedAt = time,
        messages =
          listOf(
            ChatMessage("1", true, "  Write to my landlord  ", 1),
            ChatMessage("2", false, "**Dear landlord,** the heater stopped.", 2),
          ),
      )
    assertEquals(
      "Heater\nOff-Grid AI chat, 20 December 2026, 17:05\n\n" +
        "You:\nWrite to my landlord\n\n" +
        "Off-Grid AI:\nDear landlord, the heater stopped.\n",
      ChatExport.plainText(chat, dubai),
    )
  }

  @Test fun namesAttachmentsAndSourcesAndSkipsErrors() {
    val chat =
      Chat(
        id = "c",
        title = "  ",
        createdAt = time,
        updatedAt = time,
        messages =
          listOf(
            ChatMessage("1", true, "", 1, attachments = listOf(Attachment("a", "bill.jpg", true))),
            ChatMessage("2", false, "The model could not load.", 2, isError = true),
            ChatMessage("3", true, "Weather?", 3, attachments = listOf(Attachment("b", "notes.txt", false))),
            ChatMessage(
              "4",
              false,
              "Sunny",
              4,
              stopped = true,
              sources = listOf(WebSource("Open-Meteo", "https://open-meteo.com")),
              thought = "secret reasoning",
            ),
          ),
      )
    assertEquals(
      "Chat\nOff-Grid AI chat, 20 December 2026, 17:05\n\n" +
        "You:\n[Photo: bill.jpg]\n\n" +
        "You:\n[File: notes.txt]\nWeather?\n\n" +
        "Off-Grid AI:\nSunny\n(Stopped before the end)\nSources:\n- Open-Meteo: https://open-meteo.com\n",
      ChatExport.plainText(chat, dubai),
    )
  }

  @Test fun aChatOverSeveralDaysGetsFullDates() {
    val day1 = ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, dubai).toInstant().toEpochMilli()
    val chat =
      Chat(
        id = "c",
        title = "Move",
        createdAt = day1,
        updatedAt = time,
        messages =
          listOf(
            ChatMessage("1", true, "Deposit?", day1),
            ChatMessage("2", false, "Usually one month.", day1 + 1000),
            ChatMessage("3", true, "Checklist?", time),
          ),
      )
    assertEquals(
      "Move\nOff-Grid AI chat, 20 December 2026, 17:05\n\n" +
        "--- Saturday 19 December 2026 ---\n\n" +
        "You:\nDeposit?\n\n" +
        "Off-Grid AI:\nUsually one month.\n\n" +
        "--- Sunday 20 December 2026 ---\n\n" +
        "You:\nChecklist?\n",
      ChatExport.plainText(chat, dubai),
    )
  }
}
