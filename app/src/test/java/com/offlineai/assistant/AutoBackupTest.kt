package com.offlineai.assistant

import com.offlineai.assistant.chat.AutoBackup
import com.offlineai.assistant.chat.BackupEvery
import com.offlineai.assistant.chat.BackupFolder
import com.offlineai.assistant.chat.BackupLock
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatBackup
import com.offlineai.assistant.chat.ChatMessage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupTest {
  private val hour = 60L * 60 * 1000
  private val day = 24 * hour
  private val now = 1_800_000_000_000L

  /** A folder in memory. Like Android's, a file's id changes when it is renamed. */
  private class Folder(
    val room: Int = Int.MAX_VALUE,
    val damage: Boolean = false,
    val keeps: Set<String> = emptySet(),
  ) : BackupFolder {
    val files = linkedMapOf<String, ByteArray>()

    override fun create(name: String): String = "id:$name".also { files[it] = ByteArray(0) }

    override fun write(id: String): OutputStream =
      object : ByteArrayOutputStream() {
        override fun write(b: ByteArray, off: Int, len: Int) {
          if (size() + len > room) throw IOException("no room left")
          super.write(b, off, len)
        }

        override fun close() {
          files[id] = toByteArray().also { if (damage && it.size > 200) it[150] = (it[150] + 1).toByte() }
        }
      }

    override fun read(id: String): InputStream = ByteArrayInputStream(files.getValue(id))

    override fun rename(id: String, name: String): String {
      val bytes = files.remove(id)!!
      return "id:$name".also { files[it] = bytes }
    }

    override fun delete(id: String) {
      if (id in keeps) throw IOException("not now")
      files.remove(id)
    }

    override fun find(name: String): List<String> = files.keys.filter { it == "id:$name" }
  }

  private fun chats(count: Int): File {
    val dir = Files.createTempDirectory("chats").toFile()
    for (i in 1..count) {
      val chat = Chat("c-$i", "Chat $i", 1, 2, listOf(ChatMessage("m", true, "Hello $i ".repeat(40), 1)))
      File(dir, "c-$i.json").writeText(chat.toJson().toString())
    }
    return dir
  }

  private fun save(folder: Folder, name: String, made: List<String>, count: Int = 2): AutoBackup.Saved {
    val dir = chats(count)
    return AutoBackup.save(folder, name, made, { ChatBackup.write(it, dir, dir) }, ChatBackup::count)
  }

  @Test fun aCopyIsDueOnlyWhenAChatChangedAndTimeHasPassed() {
    assertFalse("No chats", AutoBackup.isDue(BackupEvery.DAY, null, null, now))
    assertTrue("The first one", AutoBackup.isDue(BackupEvery.WEEK, null, now, now))
    assertFalse("Nothing new", AutoBackup.isDue(BackupEvery.DAY, now - 9 * day, now - 10 * day, now))
    assertFalse("Too soon", AutoBackup.isDue(BackupEvery.WEEK, now - 2 * day, now, now))
    assertTrue(AutoBackup.isDue(BackupEvery.DAY, now - 2 * day, now, now))
    assertTrue(AutoBackup.isDue(BackupEvery.WEEK, now - 7 * day, now, now))
    assertTrue("A daily look a little early", AutoBackup.isDue(BackupEvery.DAY, now - day + hour, now, now))
    assertTrue("The clock was set back", AutoBackup.isDue(BackupEvery.WEEK, now + 90 * day, now, now))
  }

  @Test fun theNameSaysWhenItWasMade() {
    assertEquals(
      "Off-Grid AI chats 2026-12-25 18.05.zip",
      AutoBackup.nameFor(LocalDateTime.of(2026, 12, 25, 18, 5)),
    )
  }

  @Test fun theLastThreeCopiesAreKept() {
    val folder = Folder()
    var made = emptyList<String>()
    for (i in 1..5) made = save(folder, "copy $i", made).made
    assertEquals(listOf("id:copy 3", "id:copy 4", "id:copy 5"), made)
    assertEquals(made, folder.files.keys.toList())
  }

  @Test fun copiesFromAnotherPhoneAreLeftAlone() {
    val folder = Folder()
    folder.files["id:Off-Grid AI chats 2025-01-01 10.00.zip"] = byteArrayOf(1)
    folder.files["id:holiday.jpg"] = byteArrayOf(2)
    var made = emptyList<String>()
    for (i in 1..5) made = save(folder, "copy $i", made).made
    assertTrue("id:Off-Grid AI chats 2025-01-01 10.00.zip" in folder.files)
    assertTrue("id:holiday.jpg" in folder.files)
  }

  @Test fun aCopyThatFailsCostsNoGoodOne() {
    val good = Folder()
    val made = (1..3).fold(emptyList<String>()) { list, i -> save(good, "copy $i", list).made }
    for (bad in listOf(Folder(room = 300), Folder(damage = true))) {
      bad.files.putAll(good.files)
      assertThrows(IOException::class.java) { save(bad, "copy 4", made) }
      assertEquals("Nothing added, nothing lost", made, bad.files.keys.toList())
    }
  }

  @Test fun aCopyCutOffHalfwayIsClearedAwayNextTime() {
    val folder = Folder()
    folder.files["id:${AutoBackup.UNFINISHED}"] = byteArrayOf(1, 2)
    save(folder, "copy 1", emptyList())
    assertEquals(listOf("id:copy 1"), folder.files.keys.toList())
  }

  @Test fun anOldCopyThatCannotBeRemovedIsTriedAgain() {
    val folder = Folder(keeps = setOf("id:copy 1"))
    var made = emptyList<String>()
    for (i in 1..5) made = save(folder, "copy $i", made).made
    assertEquals(listOf("id:copy 1", "id:copy 3", "id:copy 4", "id:copy 5"), made)
  }

  @Test fun aLockedCopyIsReadBackWithItsPassword() {
    val folder = Folder()
    val dir = chats(3)
    val saved =
      AutoBackup.save(
        folder,
        "locked",
        emptyList(),
        write = { out -> BackupLock.lock(out, "falcon-26".toCharArray()).use { ChatBackup.write(it, dir, dir) } },
        count = { ChatBackup.count(BackupLock.unlock(it, "falcon-26".toCharArray())) },
      )
    assertEquals(3, saved.chats)
    assertTrue(BackupLock.isLocked(folder.files.getValue("id:locked")))
  }
}
