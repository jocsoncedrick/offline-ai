package com.offlineai.assistant

import com.offlineai.assistant.chat.WordText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordTextTest {
  private fun docx(body: String, extra: Map<String, String> = emptyMap()): ByteArrayInputStream {
    val xml =
      """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
        "<w:body>$body</w:body></w:document>"
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
      for ((name, text) in extra + ("word/document.xml" to xml)) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray())
        zip.closeEntry()
      }
    }
    return ByteArrayInputStream(bytes.toByteArray())
  }

  private fun p(vararg runs: String) = "<w:p>" + runs.joinToString("") { "<w:r><w:t xml:space=\"preserve\">$it</w:t></w:r>" } + "</w:p>"

  @Test fun readsParagraphsInOrder() {
    val file = docx(p("Dear ", "landlord,") + p() + p() + p() + p("The heater &amp; boiler stopped."), mapOf("[Content_Types].xml" to "<Types/>"))
    assertEquals("Dear landlord,\n\nThe heater & boiler stopped.", WordText.extract(file, 1000))
  }

  @Test fun readsTablesAsRows() {
    val table =
      "<w:tbl>" +
        "<w:tr><w:tc>${p("Item")}</w:tc><w:tc>${p("Price")}</w:tc></w:tr>" +
        "<w:tr><w:tc>${p("Rent")}</w:tc><w:tc>${p("5,000 AED")}</w:tc></w:tr>" +
        "</w:tbl>"
    assertEquals("Before\nItem | Price\nRent | 5,000 AED\nAfter", WordText.extract(docx(p("Before") + table + p("After")), 1000))
  }

  @Test fun tabsAndBreaks() {
    val body = "<w:p><w:r><w:t>a</w:t><w:tab/><w:t>b</w:t><w:br/><w:t>c</w:t></w:r></w:p>"
    assertEquals("a\tb\nc", WordText.extract(docx(body), 1000))
  }

  @Test fun stopsAtTheLimit() {
    val body = (1..500).joinToString("") { p("Line number $it") }
    assertEquals(40, WordText.extract(docx(body), 40)!!.length)
  }

  @Test fun notAWordFile() {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { zip ->
      zip.putNextEntry(ZipEntry("other.txt"))
      zip.write("hello".toByteArray())
      zip.closeEntry()
    }
    assertNull(WordText.extract(ByteArrayInputStream(bytes.toByteArray()), 1000))
    assertNull(WordText.extract(ByteArrayInputStream("plain text".toByteArray()), 1000))
  }
}
