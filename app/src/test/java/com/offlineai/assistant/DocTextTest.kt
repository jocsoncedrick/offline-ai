package com.offlineai.assistant

import com.offlineai.assistant.chat.DocText
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocTextTest {
  private fun file(name: String) =
    requireNotNull(javaClass.classLoader!!.getResourceAsStream("files/$name")) { "missing $name" }

  @Test
  fun readsAWord97FileWithATable() {
    // Saved as "Word 97-2003" by LibreOffice: Unicode text, an accent, Arabic and a table.
    val text = file("tenancy.doc").use { DocText.extract(it, 10_000) }
    assertEquals(
      "Tenancy notes\n" +
        "Rent is AED 85,000 a year, paid in 4 cheques.\n" +
        "Café near the Metro – Al Barsha. مرحبا بكم\n" +
        "Item | Cost\n" +
        "Deposit | 4,250\n" +
        "Agency fee |\n" +
        "Last line after the table.",
      text,
    )
  }

  @Test
  fun readsOneBytePerLetterText() {
    // Word itself keeps plain English text as one byte per letter.
    val text = file("plain.doc").use { DocText.extract(it, 1_000_000) }!!
    assertTrue(text.startsWith("Paragraph 0 with some words to make the file bigger.\nParagraph 1 "))
    assertTrue(text.endsWith("Paragraph 399 with some words to make the file bigger."))
    assertEquals(55, file("plain.doc").use { DocText.extract(it, 55) }!!.length)
  }

  @Test
  fun notAWordFile() {
    assertNull(DocText.extract(ByteArrayInputStream("{\\rtf1 Hello}".toByteArray()), 100))
    assertNull(DocText.extract(ByteArrayInputStream(ByteArray(0)), 100))
    // The right signature but nothing behind it.
    val fake = ByteArray(2048).also {
      byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())
        .copyInto(it)
    }
    assertNull(DocText.extract(ByteArrayInputStream(fake), 100))
  }

  @Test
  fun fieldsShowTheirResultAndSpecialMarksBecomeText() {
    assertEquals(
      "Page 3 of the report",
      DocText.clean("Page \u0013 PAGE \u00143\u0015 of the\u00A0report\r"),
    )
    assertEquals("well-known", DocText.clean("well\u001Eknown\u001F\r"))
    assertEquals("One\nTwo", DocText.clean("One\u000BTwo\r"))
  }

  @Test
  fun tablesWithEmptyCellsKeepTheirColumns() {
    // Two columns; the second row's first cell is empty.
    val raw = "Name\u0007Phone\u0007\u0007\u0007050 123\u0007\u0007After\r"
    assertEquals("Name | Phone\n| 050 123\nAfter", DocText.clean(raw))
  }
}
