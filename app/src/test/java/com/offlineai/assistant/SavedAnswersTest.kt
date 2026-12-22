package com.offlineai.assistant

import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.SavedAnswers
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import android.app.Application
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SavedAnswersTest {
  private fun msg(id: String, fromUser: Boolean, text: String, saved: Boolean = false) =
    ChatMessage(id = id, fromUser = fromUser, text = text, time = 1L, saved = saved)

  @Test fun savedIsKeptWhenTheChatIsSavedAndLoaded() {
    val m = msg("a", false, "Hello", saved = true)
    assertTrue(ChatMessage.fromJson(JSONObject(m.toJson().toString())).saved)
    assertFalse(ChatMessage.fromJson(JSONObject(msg("b", false, "Hi").toJson().toString())).saved)
  }

  @Test fun onlySavedAnswersAreListedNewestFirst() {
    val chat =
      Chat(
        id = "c",
        title = "Trip",
        createdAt = 1,
        updatedAt = 2,
        messages =
          listOf(
            msg("1", true, "Where to eat?", saved = true),
            msg("2", false, "Try **Al Ustad** in Bur Dubai.", saved = true),
            msg("3", true, "And a beach?"),
            msg("4", false, "Kite Beach is free.", saved = true),
            msg("5", false, "Not saved."),
          ),
      )
    val found = SavedAnswers.of(chat)
    assertEquals(listOf("4", "2"), found.map { it.messageId })
    assertEquals("Try Al Ustad in Bur Dubai.", found[1].snippet)
    assertEquals("Trip", found[0].summary.title)
  }
}
