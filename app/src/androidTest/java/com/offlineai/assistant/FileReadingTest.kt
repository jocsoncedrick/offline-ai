package com.offlineai.assistant

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.offlineai.assistant.answer.BackgroundAnswers
import com.offlineai.assistant.chat.AttachResult
import com.offlineai.assistant.chat.SharedFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Attaches files through the phone's own file sharing (content links with names), the way a file
 * picked in the Files app or shared from another app arrives, and reads them as the app does.
 */
@RunWith(AndroidJUnit4::class)
class FileReadingTest {
  @get:Rule val notifications: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

  private val app: OfflineAiApp
    get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as OfflineAiApp

  /** A file shared as a content link that carries its name, like one from the Files app. */
  private fun shared(name: String, bytes: ByteArray): Uri {
    val dir = File(app.cacheDir, "exports").apply { mkdirs() }
    val f = File(dir, name)
    f.writeBytes(bytes)
    return FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", f)
  }

  private fun read(name: String, bytes: ByteArray): AttachResult = runBlocking { app.attachments.addFile(shared(name, bytes)) }

  private fun textOf(r: AttachResult): String {
    assertTrue(r.toString(), r is AttachResult.Added)
    val att = (r as AttachResult.Added).attachment
    val text = app.attachments.text(att)!!
    app.attachments.delete(listOf(att))
    return text
  }

  private fun sevenZip(vararg files: Pair<String, ByteArray>): ByteArray {
    val f = File(app.cacheDir, "made.7z").apply { delete() }
    SevenZOutputFile(f).use { out ->
      for ((name, body) in files) {
        val entry = out.createArchiveEntry(File(name), name)
        entry.size = body.size.toLong()
        out.putArchiveEntry(entry)
        out.write(body)
        out.closeArchiveEntry()
      }
    }
    return f.readBytes()
  }

  private fun tarGz(vararg files: Pair<String, ByteArray>): ByteArray {
    val bytes = ByteArrayOutputStream()
    TarArchiveOutputStream(GZIPOutputStream(bytes)).use { out ->
      for ((name, body) in files) {
        val entry = TarArchiveEntry(name)
        entry.size = body.size.toLong()
        out.putArchiveEntry(entry)
        out.write(body)
        out.closeArchiveEntry()
      }
    }
    return bytes.toByteArray()
  }

  private fun zip(vararg files: Pair<String, ByteArray>): ByteArray {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { z ->
      for ((name, body) in files) {
        z.putNextEntry(ZipEntry(name))
        z.write(body)
        z.closeEntry()
      }
    }
    return bytes.toByteArray()
  }

  @Test fun readsASevenZipFile() {
    val text = textOf(read("Notes.7z", sevenZip("rent.txt" to "Rent is due on the 1st.".toByteArray(), "photo.jpg" to byteArrayOf(1, 2))))
    assertTrue(text, text.startsWith("File: rent.txt\nRent is due on the 1st."))
    assertTrue(text, text.contains("1 other file"))
  }

  @Test fun readsATarGzFile() {
    val text = textOf(read("logs.tar.gz", tarGz("app.log" to "Started at 09:00".toByteArray())))
    assertEquals("File: app.log\nStarted at 09:00", text)
  }

  @Test fun readsAWhatsAppZip() {
    val text = textOf(read("WhatsApp Chat with Sara.zip", zip("_chat.txt" to "[20/12/2026, 09:14] Sara: Dinner at 8?".toByteArray())))
    assertTrue(text, text.contains("Sara: Dinner at 8?"))
  }

  @Test fun readsASavedEmail() {
    val eml =
      "From: Sara <sara@example.com>\r\nTo: Mark <mark@example.com>\r\nSubject: Dinner plans\r\n" +
        "Date: Sun, 20 Dec 2026 09:14:00 +0400\r\nContent-Type: text/plain; charset=utf-8\r\n\r\nShall we meet at 8?\r\n"
    val text = textOf(read("Dinner.eml", eml.toByteArray()))
    assertTrue(text, text.contains("Dinner plans"))
    assertTrue(text, text.contains("Shall we meet at 8?"))
  }

  @Test fun readsArabicText() {
    val text = textOf(read("ملاحظات.txt", "موعد الطبيب يوم الأحد".toByteArray()))
    assertEquals("موعد الطبيب يوم الأحد", text)
  }

  @Test fun explainsARarFile() {
    val r = read("Photos.rar", byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00))
    assertTrue(r.toString(), r is AttachResult.Problem)
    assertTrue(r.toString(), (r as AttachResult.Problem).message.contains(".zip"))
  }

  @Test fun sharingSeveralFilesKeepsEachOnce() {
    val a = shared("a.txt", "one".toByteArray())
    val b = shared("b.txt", "two".toByteArray())
    val intent =
      Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "text/plain"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(a, b, a))
      }
    val files = SharedFile.fromIntent(intent) { app.contentResolver.getType(it) }
    assertEquals(listOf(a, b), files.map { it.uri })
    assertFalse(files.any { it.isImage })
  }

  @Test fun answerNotificationShowsWhileAnsweringAndGoesAfter() {
    // Android lets a notification service start only while the app is on screen, as when a question is sent.
    val scenario = ActivityScenario.launch(MainActivity::class.java)
    val answers = app.answers
    val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    InstrumentationRegistry.getInstrumentation().runOnMainSync { answers.started("test-chat") }
    var shown = false
    repeat(50) {
      if (!shown) {
        shown = manager.activeNotifications.any { it.id == BackgroundAnswers.WRITING_ID }
        if (!shown) Thread.sleep(100)
      }
    }
    assertTrue("the answering notification should show", shown)
    assertEquals("test-chat", answers.answeringChat.value)
    InstrumentationRegistry.getInstrumentation().runOnMainSync { answers.finished(null, "test-chat") }
    var gone = false
    repeat(50) {
      if (!gone) {
        gone = manager.activeNotifications.none { it.id == BackgroundAnswers.WRITING_ID }
        if (!gone) Thread.sleep(100)
      }
    }
    assertTrue("the answering notification should go when the answer ends", gone)
    assertEquals(0, answers.running.value)
    scenario.close()
  }
}
