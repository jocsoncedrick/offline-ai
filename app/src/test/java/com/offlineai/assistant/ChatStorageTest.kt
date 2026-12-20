package com.offlineai.assistant

import com.offlineai.assistant.chat.ChatStorage
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatStorageTest {
  @Test fun sizesReadNaturally() {
    assertEquals("0 KB", ChatStorage.size(0))
    assertEquals("1 KB", ChatStorage.size(100))
    assertEquals("820 KB", ChatStorage.size(820L * 1024))
    assertEquals("3.4 MB", ChatStorage.size((3.4 * 1024 * 1024).toLong()))
    assertEquals("18 MB", ChatStorage.size(18L * 1024 * 1024 + 1000))
    assertEquals("1.5 GB", ChatStorage.size(1536L * 1024 * 1024))
  }

  @Test fun describeCountsChats() {
    assertEquals("No chats are saved on this phone.", ChatStorage.describe(0, 0))
    assertEquals("1 chat is saved on this phone, using 2 KB.", ChatStorage.describe(1, 2048))
    assertEquals("12 chats are saved on this phone, using 3.0 MB.", ChatStorage.describe(12, 3L * 1024 * 1024))
  }

  @Test fun bytesInAddsFilesFromEveryFolder() {
    val a = Files.createTempDirectory("a").toFile()
    val b = Files.createTempDirectory("b").toFile()
    File(a, "x.json").writeBytes(ByteArray(10))
    File(b, "y.jpg").writeBytes(ByteArray(5))
    assertEquals(15L, ChatStorage.bytesIn(a, b, File(a, "missing")))
  }
}
