package com.offlineai.assistant

import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.web.WebSource
import com.offlineai.assistant.web.WebUse
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatModelsTest {
  @Test fun chatSurvivesSavingAndLoading() {
    val chat =
      Chat(
        id = "c1",
        title = "Trip",
        createdAt = 10,
        updatedAt = 20,
        messages =
          listOf(
            ChatMessage(
              "m1", true, "Translate this", 11,
              action = "translate",
              options = mapOf("language" to "Arabic"),
              extra = "note",
            ),
            ChatMessage(
              "m2", false, "مرحبا", 12,
              calculations = listOf("2 + 2 = 4"),
              stopped = true,
              isError = true,
              thought = "Two and two make four.",
              sources = listOf(WebSource("Dubai", "https://en.wikipedia.org/wiki/Dubai")),
              web = WebUse.SEARCHED,
            ),
          ),
      )
    val loaded = Chat.fromJson(JSONObject(chat.toJson().toString()))
    assertEquals(chat, loaded)
  }

  @Test fun oldOrPartialFilesStillLoad() {
    val loaded =
      ChatMessage.fromJson(
        JSONObject("""{"id":"m","fromUser":true,"text":"hi","time":5}""")
      )
    assertNull(loaded.action)
    assertNull(loaded.extra)
    assertTrue(loaded.options.isEmpty())
    assertTrue(loaded.calculations.isEmpty())
    assertFalse(loaded.stopped)
    assertFalse(loaded.isError)
    assertEquals("", loaded.thought)
    assertTrue(loaded.sources.isEmpty())
    assertEquals(WebUse.NONE, loaded.web)
    val chat = Chat.fromJson(JSONObject("""{"id":"c"}"""))
    assertEquals("Chat", chat.title)
    assertTrue(chat.messages.isEmpty())
  }
}
