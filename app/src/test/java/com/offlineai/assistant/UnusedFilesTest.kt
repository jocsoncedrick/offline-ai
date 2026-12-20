package com.offlineai.assistant

import com.offlineai.assistant.chat.AttachmentStore
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class UnusedFilesTest {
  private fun file(dir: File, name: String, changed: Long) =
    File(dir, name).apply {
      writeText("x")
      setLastModified(changed)
    }

  @Test
  fun onlyOldFilesThatNoChatUsesAreCleared() {
    val dir = Files.createTempDirectory("attachments").toFile()
    val now = 1_800_000_000_000L
    val day = AttachmentStore.UNUSED_AFTER_MS
    val used = file(dir, "a1.jpg", now - 10 * day)
    val unused = file(dir, "b2.txt", now - 2 * day)
    val fresh = file(dir, "c3.wav", now - 1000)
    File(dir, "folder").mkdirs()

    val gone = AttachmentStore.unused(dir.listFiles()!!.toList(), setOf("a1"), now - day)

    assertEquals(listOf(unused), gone)
    assert(used.exists() && fresh.exists())
    dir.deleteRecursively()
  }

  @Test
  fun nothingGoesWhenEveryFileIsInUse() {
    val dir = Files.createTempDirectory("attachments").toFile()
    val now = 1_800_000_000_000L
    file(dir, "a1.jpg", now - 100 * AttachmentStore.UNUSED_AFTER_MS)
    file(dir, "b2.txt", now - 100 * AttachmentStore.UNUSED_AFTER_MS)

    val gone = AttachmentStore.unused(dir.listFiles()!!.toList(), setOf("a1", "b2"), now)

    assertEquals(emptyList<File>(), gone)
    dir.deleteRecursively()
  }
}
