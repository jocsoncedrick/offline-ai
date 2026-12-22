package com.offlineai.assistant

import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatHead
import com.offlineai.assistant.chat.ChatMessage
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ChatHeadTest {
  private fun chat(title: String = "Trip to Oman", renamed: Boolean = false) =
    Chat(
      id = "c1",
      title = title,
      renamed = renamed,
      createdAt = 1_000L,
      updatedAt = 2_000L,
      messages = listOf(ChatMessage(id = "m1", fromUser = true, text = "Hello \"there\"", time = 1_500L)),
    )

  @Test fun readsTheStartOfASavedChat() {
    val head = ChatHead.read(StringReader(chat().toJson().toString()))
    assertEquals(ChatHead.Head("c1", "Trip to Oman", 2_000L), head)
  }

  @Test fun readsARenamedChatToo() {
    val head = ChatHead.read(StringReader(chat("My notes", renamed = true).toJson().toString()))
    assertEquals("My notes", head?.title)
  }

  @Test fun stopsBeforeTheMessages() {
    // Broken after the start: still read, because the messages are never reached.
    val json = chat().toJson().toString()
    val cut = json.substring(0, json.indexOf("\"messages\"")) + "\"messages\": [ {broken"
    assertEquals("c1", ChatHead.read(StringReader(cut))?.id)
  }

  @Test fun keysInAnotherOrderStillWork() {
    val json = """{"messages":[{"id":"m","text":"x"}],"updatedAt":5,"title":"Later","id":"c9"}"""
    assertEquals(ChatHead.Head("c9", "Later", 5L), ChatHead.read(StringReader(json)))
  }

  @Test fun aDamagedFileGivesNothing() {
    assertNull(ChatHead.read(StringReader("not json")))
    assertNull(ChatHead.read(StringReader("""{"title":"no id"}""")))
  }
}
