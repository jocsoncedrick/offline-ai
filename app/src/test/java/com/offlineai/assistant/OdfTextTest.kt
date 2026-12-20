package com.offlineai.assistant

import com.offlineai.assistant.chat.OdfText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OdfTextTest {
  private val ns =
    "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" " +
      "xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" " +
      "xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" " +
      "xmlns:draw=\"urn:oasis:names:tc:opendocument:xmlns:drawing:1.0\""

  private fun zip(files: Map<String, String>): ByteArrayInputStream {
    val bytes = ByteArrayOutputStream()
    ZipOutputStream(bytes).use { z ->
      for ((name, body) in files) {
        z.putNextEntry(ZipEntry(name))
        z.write(body.toByteArray())
        z.closeEntry()
      }
    }
    return ByteArrayInputStream(bytes.toByteArray())
  }

  private fun read(body: String) =
    OdfText.extract(
      zip(mapOf("mimetype" to "x", "content.xml" to "<office:document-content $ns><office:body>$body</office:body></office:document-content>")),
      10_000,
    )

  @Test
  fun textDocumentKeepsHeadingsParagraphsAndTables() {
    val text =
      read(
        "<office:text><text:h>Trip plan</text:h><text:p>Fly on<text:s/>Friday,<text:line-break/>back Sunday.</text:p>" +
          "<text:p/><table:table table:name=\"T1\"><table:table-row><table:table-cell><text:p>Hotel</text:p></table:table-cell>" +
          "<table:table-cell><text:p>AED 900</text:p></table:table-cell></table:table-row></table:table></office:text>"
      )
    assertEquals("Trip plan\nFly on Friday, back Sunday.\nHotel | AED 900", text)
  }

  @Test
  fun spreadsheetNamesSheetsAndDropsEmptyCells() {
    val text =
      read(
        "<office:spreadsheet><table:table table:name=\"Budget\"><table:table-row>" +
          "<table:table-cell><text:p>Rent</text:p></table:table-cell><table:table-cell><text:p>5000</text:p></table:table-cell>" +
          "<table:table-cell/><table:table-cell/></table:table-row><table:table-row><table:table-cell/></table:table-row>" +
          "</table:table></office:spreadsheet>"
      )
    assertEquals("Sheet: Budget\nRent | 5000", text)
  }

  @Test
  fun presentationNumbersSlidesAndOtherFilesAreNotRead() {
    val text =
      read(
        "<office:presentation><draw:page><draw:frame><draw:text-box><text:p>Welcome</text:p></draw:text-box></draw:frame></draw:page>" +
          "<draw:page><draw:frame><draw:text-box><text:p>Next steps</text:p></draw:text-box></draw:frame></draw:page></office:presentation>"
      )
    assertEquals("Slide 1\nWelcome\nSlide 2\nNext steps", text)
    assertNull(OdfText.extract(zip(mapOf("word/document.xml" to "<w/>")), 100))
  }
}
