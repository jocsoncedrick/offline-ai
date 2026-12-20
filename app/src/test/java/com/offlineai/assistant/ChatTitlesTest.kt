package com.offlineai.assistant

import com.offlineai.assistant.chat.Attachment
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatTitles
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTitlesTest {
  @Test fun autoTitleIsTheStartOfTheFirstQuestion() {
    val messages =
      listOf(
        ChatMessage("0", false, "Hello", 0),
        ChatMessage("1", true, "  Plan a trip\nto Oman  ", 1),
      )
    assertEquals("Plan a trip to Oman", ChatTitles.auto(messages))
    assertEquals("Chat", ChatTitles.auto(emptyList()))
    assertEquals(48, ChatTitles.auto(listOf(ChatMessage("1", true, "x".repeat(100), 1))).length)
  }

  @Test fun autoTitlesCutAtAWordAndNameActionsAndFiles() {
    val long = "Please help me write a polite message to the building manager about the noise"
    assertEquals("Please help me write a polite message to the…", ChatTitles.auto(listOf(ChatMessage("1", true, long, 1))))
    assertEquals(
      "Summarise: Minutes of the meeting",
      ChatTitles.auto(listOf(ChatMessage("1", true, "Minutes of the meeting", 1, action = "summarise"))),
    )
    assertEquals(
      "Photo",
      ChatTitles.auto(listOf(ChatMessage("1", true, "", 1, attachments = listOf(Attachment("a", "x.jpg", true))))),
    )
    assertEquals(
      "lease.pdf",
      ChatTitles.auto(listOf(ChatMessage("1", true, " ", 1, attachments = listOf(Attachment("a", "lease.pdf", false))))),
    )
  }

  @Test fun typedNamesAreTidied() {
    assertEquals("Trip to Oman", ChatTitles.clean("  Trip \n to   Oman "))
    assertNull(ChatTitles.clean("   \n "))
    assertEquals(ChatTitles.MAX_LENGTH, ChatTitles.clean("y".repeat(200))!!.length)
  }

  @Test fun renamedFlagIsSavedAndReadBack() {
    val chat = Chat("c", "My name", 1, 2, emptyList(), renamed = true)
    val back = Chat.fromJson(JSONObject(chat.toJson().toString()))
    assertTrue(back.renamed)
    assertEquals("My name", back.title)
    assertFalse(Chat.fromJson(JSONObject("""{"id":"c","title":"T"}""")).renamed)
  }

  @Test
  fun fileNamesDropCharactersPhonesAndComputersRefuse() {
    assertEquals("Trip to Oman.pdf", ChatTitles.fileName("Trip to Oman", "pdf"))
    assertEquals("AED EUR rate.pdf", ChatTitles.fileName("AED/EUR: rate?", "pdf"))
    assertEquals("Chat.pdf", ChatTitles.fileName("  ***  ", "pdf"))
  }
}
