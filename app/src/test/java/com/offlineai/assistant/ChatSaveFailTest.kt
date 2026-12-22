package com.offlineai.assistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ChatRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ChatSaveFailTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val dir = File(context.filesDir, "chats")

  @After fun writableAgain() {
    dir.setWritable(true)
  }

  private fun chat() =
    Chat("c1", "Visa question", 1L, 2L, listOf(ChatMessage("m1", true, "How long is a visit visa?", 1L)))

  @Test fun saysWhenAChatCannotBeWritten() = runBlocking {
    val repo = ChatRepository(context)
    assertTrue(repo.save(chat()))
    assertTrue(repo.summaries.value.any { it.id == "c1" })
    File(dir, "c1.json").delete()
    // No room to write, as on a full phone.
    dir.setWritable(false)
    assumeTrue("The test computer lets this folder be written anyway", !File(dir, "probe").let { runCatching { it.createNewFile() }.getOrDefault(false) })
    assertFalse(repo.save(chat().copy(id = "c2")))
    assertFalse(repo.summaries.value.any { it.id == "c2" })
  }
}
