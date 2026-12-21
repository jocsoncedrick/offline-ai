package com.offlineai.assistant

import com.offlineai.assistant.chat.ArchiveText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveTextTest {
  private fun sevenZip(vararg files: Pair<String, ByteArray>): ByteArray {
    val channel = SeekableInMemoryByteChannel()
    SevenZOutputFile(channel).use { out ->
      for ((name, body) in files) {
        val entry = out.createArchiveEntry(java.io.File(name), name)
        entry.size = body.size.toLong()
        out.putArchiveEntry(entry)
        out.write(body)
        out.closeArchiveEntry()
      }
      out.finish()
    }
    return channel.array().copyOf(channel.size().toInt())
  }

  private fun tar(vararg files: Pair<String, ByteArray>): ByteArray {
    val bytes = ByteArrayOutputStream()
    TarArchiveOutputStream(bytes).use { out ->
      out.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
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

  private fun gzip(body: ByteArray): ByteArray {
    val bytes = ByteArrayOutputStream()
    GZIPOutputStream(bytes).use { it.write(body) }
    return bytes.toByteArray()
  }

  @Test
  fun sevenZipGivesItsTextFilesAndCountsTheRest() {
    val bytes =
      sevenZip(
        "notes/rent.txt" to "Rent is due on the 1st.".toByteArray(),
        "photo.jpg" to byteArrayOf(1, 2, 3),
        "list.csv" to "item,price\nmilk,6".toByteArray(),
      )
    val text = ArchiveText.extract7z(SeekableInMemoryByteChannel(bytes), 10_000)
    assertEquals(
      "File: notes/rent.txt\nRent is due on the 1st.\n\nFile: list.csv\nitem,price\nmilk,6\n\n" +
        "(1 other file in the archive, such as pictures, could not be read.)",
      text,
    )
  }

  @Test
  fun sevenZipWithNoTextGivesNull() {
    val bytes = sevenZip("photo.jpg" to byteArrayOf(1, 2, 3))
    assertNull(ArchiveText.extract7z(SeekableInMemoryByteChannel(bytes), 10_000))
  }

  @Test
  fun arabicTextInsideSevenZipIsKept() {
    val bytes = sevenZip("ملاحظة.txt" to "موعد الطبيب يوم الأحد".toByteArray())
    assertEquals(
      "File: ملاحظة.txt\nموعد الطبيب يوم الأحد",
      ArchiveText.extract7z(SeekableInMemoryByteChannel(bytes), 10_000),
    )
  }

  @Test
  fun tarGzGivesItsTextFiles() {
    val packed = gzip(tar("./logs/app.log" to "Started at 09:00".toByteArray(), "./.hidden" to "x".toByteArray()))
    assertEquals(
      "File: logs/app.log\nStarted at 09:00",
      ArchiveText.extractGzip(ByteArrayInputStream(packed), "logs.tar.gz", 10_000),
    )
  }

  @Test
  fun plainTarGivesItsTextFiles() {
    val packed = tar("a.md" to "# Plan".toByteArray())
    assertEquals("File: a.md\n# Plan", ArchiveText.extractTar(ByteArrayInputStream(packed), 10_000))
  }

  @Test
  fun gzipOfOneTextFileIsReadUnderItsOwnName() {
    val packed = gzip("line one\nline two".toByteArray())
    assertEquals(
      "File: server.log\nline one\nline two",
      ArchiveText.extractGzip(ByteArrayInputStream(packed), "server.log.gz", 10_000),
    )
  }

  @Test
  fun theTextStopsAtTheLimit() {
    val bytes = sevenZip("big.txt" to "a".repeat(5_000).toByteArray())
    assertEquals(100, ArchiveText.extract7z(SeekableInMemoryByteChannel(bytes), 100)!!.length)
  }

  @Test
  fun handlesTheRightNames() {
    for (n in listOf("a.7z", "a.tar", "a.tar.gz", "a.tgz", "notes.txt.gz")) assertTrue(n, ArchiveText.handles(n))
    for (n in listOf("a.zip", "a.rar", "a.txt")) assertFalse(n, ArchiveText.handles(n))
  }
}
