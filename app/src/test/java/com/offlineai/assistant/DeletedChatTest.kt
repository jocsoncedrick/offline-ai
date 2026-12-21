package com.offlineai.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A chat you delete stays deleted, even if an answer for it finishes afterwards. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DeletedChatTest {
  private val context: Application = ApplicationProvider.getApplicationContext()

  private fun chat(id: String, vararg texts: String) =
    Chat(id, "Trip", 1L, 2L, texts.mapIndexed { i, t -> ChatMessage("$id-$i", i % 2 == 0, t, 1L + i) })

  @Test fun anAnswerThatEndsAfterTheChatIsDeletedDoesNotBringItBack() = runBlocking {
    val chats = ChatRepository(context)
    chats.save(chat("c1", "How far is Muscat?"))
    chats.delete("c1")
    // The answer for c1 finishes now and tries to save the chat.
    chats.save(chat("c1", "How far is Muscat?", "About 450 km."))
    assertNull(chats.load("c1"))
    assertEquals(emptyList<String>(), chats.summaries.value.map { it.id })
  }

  @Test fun deletingEverythingKeepsEveryChatDeleted() = runBlocking {
    val chats = ChatRepository(context)
    chats.save(chat("a", "One"))
    chats.save(chat("b", "Two"))
    chats.deleteAll()
    chats.save(chat("b", "Two", "Answer"))
    assertNull(chats.load("b"))
    // A new chat is saved as usual.
    chats.save(chat("c", "Three"))
    assertNotNull(chats.load("c"))
  }

  @Test fun aChatBroughtBackFromABackupCanBeSavedAgain() = runBlocking {
    val chats = ChatRepository(context)
    chats.save(chat("r1", "Keep me"))
    val backup = ByteArrayOutputStream().also { chats.backupTo(it) }.toByteArray()
    chats.delete("r1")
    assertNotNull(chats.restoreFrom(ByteArrayInputStream(backup)))
    chats.save(chat("r1", "Keep me", "Kept"))
    assertEquals(2, chats.load("r1")?.messages?.size)
  }
}
