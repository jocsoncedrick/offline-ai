package com.offlineai.assistant

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
  @get:Rule val notifications: org.junit.rules.TestRule = allowNotifications()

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

  // Files the app saves, read back on the phone: the writers and readers both run on Android itself.

  @Test fun savesAWordFileAndReadsItBack() {
    val out = ByteArrayOutputStream()
    com.offlineai.assistant.chat.ChatWord.write("Trip plan\n\nYou:\nWhat should I pack?\n\nOff-Grid AI:\nSunscreen & water.\nكيف الجو في دبي؟", out)
    val text = textOf(read("Trip plan.docx", out.toByteArray()))
    assertTrue(text, text.contains("Sunscreen & water."))
    assertTrue(text, text.contains("كيف الجو في دبي؟"))
  }

  @Test fun savesAnExcelFileAndReadsItBack() {
    val bytes = com.offlineai.assistant.chat.SpreadsheetExport.xlsx(listOf("Item", "Cost"), listOf(listOf("Rent", "4,500"), listOf("Salik", "40")))
    val text = textOf(read("Costs.xlsx", bytes))
    assertTrue(text, text.contains("Rent"))
    assertTrue(text, text.contains("4500") || text.contains("4,500"))
  }

  @Test fun savesAPdfAndReadsItBack() {
    val out = ByteArrayOutputStream()
    val pages = com.offlineai.assistant.chat.ChatPdf.write("Meeting notes\n\nThe launch moves to Thursday.", out)
    assertTrue(pages >= 1)
    val text = textOf(read("Meeting notes.pdf", out.toByteArray()))
    assertTrue(text, text.contains("launch moves to Thursday"))
  }

  /** A PDF whose pages are only pictures, like one from a scanner app. */
  private fun scannedPdf(pageCount: Int): ByteArray {
    val doc = android.graphics.pdf.PdfDocument()
    repeat(pageCount) { i ->
      val picture = android.graphics.Bitmap.createBitmap(595, 842, android.graphics.Bitmap.Config.ARGB_8888)
      val paper = android.graphics.Canvas(picture)
      paper.drawColor(android.graphics.Color.WHITE)
      val ink = android.graphics.Paint().apply { color = android.graphics.Color.BLACK; textSize = 40f }
      paper.drawText("Invoice ${i + 1}  AED 1,250", 60f, 120f, ink)
      paper.drawRect(60f, 200f, 535f, 260f, ink)
      val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, i + 1).create())
      page.canvas.drawBitmap(picture, 0f, 0f, null)
      doc.finishPage(page)
      picture.recycle()
    }
    val out = ByteArrayOutputStream()
    doc.writeTo(out)
    doc.close()
    return out.toByteArray()
  }

  @Test fun aScannedPdfArrivesAsAPictureOfItsFirstPage() {
    val r = read("Scanned invoice.pdf", scannedPdf(1))
    assertTrue(r.toString(), r is AttachResult.Added)
    val added = r as AttachResult.Added
    assertTrue(added.attachment.isImage)
    assertTrue(added.note.orEmpty(), added.note.orEmpty().contains("scan"))
    val bytes = app.attachments.imageBytes(added.attachment)!!
    val picture = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    assertEquals(1024, maxOf(picture.width, picture.height))
    // The black box drawn on the page shows up dark, and the paper around it is white.
    val x = picture.width / 2
    val y = (230f / 842f * picture.height).toInt()
    assertTrue(android.graphics.Color.red(picture.getPixel(x, y)) < 80)
    assertTrue(android.graphics.Color.red(picture.getPixel(x, picture.height - 10)) > 200)
    app.attachments.delete(listOf(added.attachment))
  }

  @Test fun aLongerScanSaysOnlyTheFirstPageIsRead() {
    val r = read("Scanned contract.pdf", scannedPdf(3)) as AttachResult.Added
    assertTrue(r.attachment.isImage)
    assertTrue(r.note.orEmpty(), r.note.orEmpty().contains("3 pages"))
    app.attachments.delete(listOf(r.attachment))
  }

  @Test fun readsAContactCardWithOnlyAFamilyName() {
    val card = "BEGIN:VCARD\r\nVERSION:3.0\r\nN:Haddad;Sara;;;\r\nTEL:+971500000000\r\nEND:VCARD\r\n"
    val text = textOf(read("Sara.vcf", card.toByteArray()))
    assertTrue(text, text.contains("Contact: Sara Haddad"))
  }

  @Test fun readsACalendarInvite() {
    val ics =
      "BEGIN:VCALENDAR\r\nVERSION:2.0\r\nBEGIN:VEVENT\r\nSUMMARY:Team lunch\r\nDTSTART:20261222T090000Z\r\n" +
        "DTEND:20261222T100000Z\r\nLOCATION:Dubai Mall\r\nRRULE:FREQ=WEEKLY\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
    val text = textOf(read("lunch.ics", ics.toByteArray()))
    assertTrue(text, text.contains("Team lunch"))
    assertTrue(text, text.contains("Dubai Mall"))
  }

  @Test fun backupSavesAndRestoresChats() {
    val root = File(app.cacheDir, "backup-test").apply { deleteRecursively(); mkdirs() }
    val chats = File(root, "chats").apply { mkdirs() }
    val files = File(root, "files").apply { mkdirs() }
    val chat =
      com.offlineai.assistant.chat.Chat(
        "c-1", "Trip", 1, 2, listOf(com.offlineai.assistant.chat.ChatMessage("m", true, "Hello", 1))
      )
    File(chats, "c-1.json").writeText(chat.toJson().toString())
    val saved = ByteArrayOutputStream()
    assertEquals(1, com.offlineai.assistant.chat.ChatBackup.write(saved, chats, files))
    val restoredChats = File(root, "chats2").apply { mkdirs() }
    val result = com.offlineai.assistant.chat.ChatBackup.read(saved.toByteArray().inputStream(), restoredChats, File(root, "files2").apply { mkdirs() })
    assertEquals(1, result!!.added)
    root.deleteRecursively()
  }
}
