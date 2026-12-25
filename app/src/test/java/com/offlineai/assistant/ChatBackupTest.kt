package com.offlineai.assistant

import com.offlineai.assistant.chat.BackupLock
import com.offlineai.assistant.chat.Chat
import com.offlineai.assistant.chat.ChatBackup
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.Profile
import com.offlineai.assistant.chat.QuickOptions
import com.offlineai.assistant.chat.Template
import com.offlineai.assistant.chat.Templates
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBackupTest {
  private fun tempDir(): File = Files.createTempDirectory("backup").toFile()

  private fun chat(id: String, title: String, updated: Long) =
    Chat(id, title, 1, updated, listOf(ChatMessage("m", true, "Hello", 1)))

  private fun saveChat(dir: File, c: Chat) = File(dir, "${c.id}.json").writeText(c.toJson().toString())

  private fun readChat(dir: File, id: String) = Chat.fromJson(JSONObject(File(dir, "$id.json").readText()))

  @Test fun backupAndRestoreToAnEmptyPhone() {
    val chats = tempDir()
    val files = tempDir()
    saveChat(chats, chat("a-1", "Trip", 10))
    saveChat(chats, chat("b-2", "Rent", 20))
    File(chats, "notes.tmp").writeText("ignored")
    File(files, "p-1.jpg").writeBytes(byteArrayOf(1, 2, 3))
    File(files, "v-1.wav").writeBytes(byteArrayOf(4, 5))
    val out = ByteArrayOutputStream()
    assertEquals(2, ChatBackup.write(out, chats, files))

    val newChats = tempDir()
    val newFiles = tempDir()
    val result = ChatBackup.read(ByteArrayInputStream(out.toByteArray()), newChats, newFiles)
    assertEquals(ChatBackup.Result(added = 2, updated = 0, skipped = 0), result)
    assertEquals("Trip", readChat(newChats, "a-1").title)
    assertTrue(File(newFiles, "p-1.jpg").readBytes().contentEquals(byteArrayOf(1, 2, 3)))
    assertTrue(File(newFiles, "v-1.wav").readBytes().contentEquals(byteArrayOf(4, 5)))
    assertFalse(File(newChats, "notes.tmp").exists())
  }

  @Test fun theProfileAndPinsComeBackToo() {
    val chats = tempDir()
    saveChat(chats, chat("a-1", "Trip", 10))
    val profile = Profile(name = "Sam", notes = "Allergic to nuts", tone = QuickOptions.TONE_FRIENDLY)
    val out = ByteArrayOutputStream()
    ChatBackup.write(out, chats, tempDir(), "[]", profile.toJson(), setOf("a-1"))
    val result = ChatBackup.read(ByteArrayInputStream(out.toByteArray()), tempDir(), tempDir())!!
    assertEquals(profile, Profile.fromJson(result.profile))
    assertEquals(setOf("a-1"), result.pinned)
    assertNull("Nothing filled in, nothing saved", Profile().toJson())
    assertNull(Profile.fromJson("not a profile"))
  }

  @Test fun countingReadsTheWholeBackup() {
    val chats = tempDir()
    val files = tempDir()
    saveChat(chats, chat("a-1", "Trip", 10))
    saveChat(chats, chat("b-2", "Rent", 20))
    File(files, "p-1.jpg").writeBytes(ByteArray(5000) { (it * 7).toByte() })
    val out = ByteArrayOutputStream()
    ChatBackup.write(out, chats, files, "[]", Profile(name = "Sam").toJson(), setOf("a-1"))
    val bytes = out.toByteArray()
    assertEquals(2, ChatBackup.count(ByteArrayInputStream(bytes)))
    assertNull(ChatBackup.count(ByteArrayInputStream("not a zip".toByteArray())))
    val cut = bytes.copyOf(bytes.size / 2)
    assertThrows(java.io.IOException::class.java) { ChatBackup.count(ByteArrayInputStream(cut)) }
  }

  @Test fun keepsTheNewerCopy() {
    val chats = tempDir()
    val files = tempDir()
    saveChat(chats, chat("a", "Old trip", 10))
    saveChat(chats, chat("b", "New rent", 50))
    val backupChats = tempDir()
    saveChat(backupChats, chat("a", "Newer trip", 30))
    saveChat(backupChats, chat("b", "Older rent", 40))
    val out = ByteArrayOutputStream()
    ChatBackup.write(out, backupChats, tempDir())

    val result = ChatBackup.read(ByteArrayInputStream(out.toByteArray()), chats, files)
    assertEquals(ChatBackup.Result(added = 0, updated = 1, skipped = 1), result)
    assertEquals("Newer trip", readChat(chats, "a").title)
    assertEquals("New rent", readChat(chats, "b").title)
  }

  @Test fun ignoresOtherFilesAndUnsafeNames() {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
      fun put(name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray())
        zip.closeEntry()
      }
      put("offline-ai-backup.txt", "Offline AI chat backup, version 1\n")
      put("chats/../../evil.json", chat("x", "Evil", 1).toJson().toString())
      put("chats/other.json", chat("not-other", "Mismatch", 1).toJson().toString())
      put("chats/broken.json", "{not json")
      put("attachments/../evil.txt", "x")
      put("attachments/ok.txt", "file text")
    }
    val root = tempDir()
    val chats = File(root, "chats")
    val files = File(root, "files")
    val result = ChatBackup.read(ByteArrayInputStream(bytes.toByteArray()), chats, files)
    assertEquals(ChatBackup.Result(added = 0, updated = 0, skipped = 3), result)
    assertEquals(emptyList<String>(), chats.list()!!.toList())
    assertEquals(listOf("ok.txt"), files.list()!!.toList())
    assertFalse(File(root, "evil.txt").exists())
  }

  @Test fun refusesFilesThatAreNotBackups() {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
      zip.putNextEntry(ZipEntry("chats/a.json"))
      zip.write(chat("a", "T", 1).toJson().toString().toByteArray())
      zip.closeEntry()
    }
    val chats = tempDir()
    assertNull(ChatBackup.read(ByteArrayInputStream(bytes.toByteArray()), chats, tempDir()))
    assertEquals(0, chats.list()!!.size)
    assertNull(ChatBackup.read(ByteArrayInputStream("hello".toByteArray()), chats, tempDir()))
  }

  @Test fun templatesTravelWithTheBackup() {
    val chats = tempDir()
    saveChat(chats, chat("a", "Trip", 10))
    val json = Templates.toJson(listOf(Template("t1", "Weekly report", "Write my weekly report")))
    val out = ByteArrayOutputStream()
    ChatBackup.write(out, chats, tempDir(), json)
    val result = ChatBackup.read(ByteArrayInputStream(out.toByteArray()), tempDir(), tempDir())
    assertEquals("Write my weekly report", Templates.fromJson(result?.templates).single().text)

    val noTemplates = ByteArrayOutputStream()
    ChatBackup.write(noTemplates, chats, tempDir(), "[]")
    assertNull(ChatBackup.read(ByteArrayInputStream(noTemplates.toByteArray()), tempDir(), tempDir())?.templates)
  }

  @Test fun aLockedBackupRestoresWithItsPassword() {
    val chats = tempDir()
    saveChat(chats, chat("a", "Trip to Oman", 10))
    val out = ByteArrayOutputStream()
    BackupLock.lock(out, "falcon-2026".toCharArray()).use { ChatBackup.write(it, chats, tempDir()) }
    val locked = out.toByteArray()
    assertTrue(BackupLock.isLocked(locked))
    // Without unlocking, it isn't a backup the app can read.
    assertNull(ChatBackup.read(ByteArrayInputStream(locked), tempDir(), tempDir()))

    val newChats = tempDir()
    val result =
      BackupLock.unlock(ByteArrayInputStream(locked), "falcon-2026".toCharArray()).use {
        ChatBackup.read(it, newChats, tempDir())
      }
    assertEquals(1, result?.added)
    assertEquals("Trip to Oman", readChat(newChats, "a").title)
  }
}
