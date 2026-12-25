package com.offlineai.assistant

import com.offlineai.assistant.chat.TextDecoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextDecodingTest {
  private val text = "Meeting at 5 مرحبا"

  @Test
  fun windowsUnicodeFilesAreRead() {
    val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
    val be = byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)
    assertEquals(text, TextDecoding.decode(le))
    assertEquals(text, TextDecoding.decode(be))
    // No mark, plain English: still found by its zero bytes.
    assertEquals("Shopping list", TextDecoding.decode("Shopping list".toByteArray(Charsets.UTF_16LE)))
  }

  @Test
  fun utf8MarkIsDroppedAndBinaryIsRefused() {
    val withMark = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray()
    assertEquals(text, TextDecoding.decode(withMark))
    assertEquals(text, TextDecoding.decode(text.toByteArray()))
    val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 0x49, 0x48)
    assertNull(TextDecoding.decode(png))
  }

  @Test
  fun fileCutHalfWayThroughALetterStillReads() {
    val le = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "abc".toByteArray(Charsets.UTF_16LE)
    assertEquals("ab", TextDecoding.decode(le.copyOf(le.size - 1)))
  }

  @Test
  fun olderWindowsFilesAreRead() {
    val arabic = "قائمة المشتريات: خبز، حليب، 2 كيلو تفاح\nTotal 45"
    assertEquals(arabic, TextDecoding.decode(arabic.toByteArray(charset("windows-1256"))))
    val western = "Café Résumé, 5 € each"
    assertEquals(western, TextDecoding.decode(western.toByteArray(charset("windows-1252"))))
    // Good UTF-8 stays UTF-8, also when the size limit cut its last letter in half.
    val utf8 = "قائمة المشتريات".toByteArray()
    assertEquals("قائمة المشتريات", TextDecoding.decode(utf8))
    assertEquals("قائمة المشتريا\uFFFD", TextDecoding.decode(utf8.copyOf(utf8.size - 1)))
  }
}
