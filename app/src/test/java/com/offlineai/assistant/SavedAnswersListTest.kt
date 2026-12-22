package com.offlineai.assistant

import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SavedAnswersListTest {
  private fun chat(id: String, saved: Boolean, title: String = "Chat $id") =
    Chat(
      id = id,
      title = title,
      createdAt = 1L,
      updatedAt = 2L,
      messages =
        listOf(
          ChatMessage(id = "$id-q", fromUser = true, text = "Question", time = 1L),
          ChatMessage(id = "$id-a", fromUser = false, text = "Answer worth keeping", time = 2L, saved = saved),
        ),
    )

  @Test fun followsEachChangeWithoutMissingAny() = runBlocking {
    val repo = ChatRepository(ApplicationProvider.getApplicationContext())
    repo.save(chat("a", saved = true))
    repo.save(chat("b", saved = false))
    assertEquals(listOf("a-a"), repo.savedAnswers().map { it.messageId })

    // Changed straight after being read: the new version counts, not the remembered one.
    repo.save(chat("b", saved = true))
    repo.save(chat("a", saved = false))
    assertEquals(listOf("b-a"), repo.savedAnswers().map { it.messageId })

    repo.save(chat("b", saved = true, title = "Renamed"))
    assertEquals("Renamed", repo.savedAnswers().single().summary.title)

    repo.delete("b")
    assertEquals(emptyList<String>(), repo.savedAnswers().map { it.messageId })
  }
}
