package com.offlineai.assistant

import com.offlineai.assistant.chat.EbookText
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class EbookTextTest {
  private fun zip(vararg files: Pair<String, String>): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { z ->
      for ((name, text) in files) {
        z.putNextEntry(ZipEntry(name))
        z.write(text.toByteArray())
        z.closeEntry()
      }
    }
    return out.toByteArray()
  }

  private val container =
    "META-INF/container.xml" to
      "<container xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles>" +
        "<rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/>" +
        "</rootfiles></container>"

  private val opf =
    "OEBPS/content.opf" to
      "<package xmlns=\"http://www.idpf.org/2007/opf\"><manifest>" +
        "<item id=\"c2\" href=\"Text/Chapter%202.xhtml\" media-type=\"application/xhtml+xml\"/>" +
        "<item id=\"c1\" href=\"Text/ch1.xhtml\" media-type=\"application/xhtml+xml\"/>" +
        "<item id=\"cover\" href=\"cover.xhtml\" media-type=\"application/xhtml+xml\"/>" +
        "</manifest><spine><itemref idref=\"cover\" linear=\"no\"/><itemref idref=\"c1\"/>" +
        "<itemref idref=\"c2\"/></spine></package>"

  private fun chapter(body: String) =
    "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>The Desert Book</title></head><body>$body</body></html>"

  @Test fun readsChaptersInReadingOrder() {
    val book =
      zip(
        container,
        opf,
        "OEBPS/cover.xhtml" to chapter("<p>Cover</p>"),
        "OEBPS/Text/Chapter 2.xhtml" to chapter("<h2>Two</h2><p>The oasis.</p>"),
        "OEBPS/Text/ch1.xhtml" to chapter("<h2>One</h2><p>The dunes &amp; the wind.</p>"),
      )
    assertEquals("One\nThe dunes & the wind.\n\nTwo\nThe oasis.", EbookText.extract(ByteArrayInputStream(book), 10_000))
  }

  @Test fun lockedBooksAndOtherFilesAreRefused() {
    val locked =
      zip(
        container,
        opf,
        "META-INF/encryption.xml" to "<encryption><CipherReference URI=\"OEBPS/Text/ch1.xhtml\"/></encryption>",
        "OEBPS/Text/ch1.xhtml" to "scrambled",
      )
    try {
      EbookText.extract(ByteArrayInputStream(locked), 10_000)
      fail("Expected the book to be locked")
    } catch (e: EbookText.Locked) {}
    assertNull(EbookText.extract(ByteArrayInputStream(zip("word/document.xml" to "<x/>")), 100))
  }

  @Test fun pathsAreWorkedOut() {
    assertEquals("OEBPS/Text/a b.xhtml", EbookText.resolve("OEBPS/", "Text/a%20b.xhtml#top"))
    assertEquals("Images/x.xhtml", EbookText.resolve("OEBPS/Text/", "../../Images/x.xhtml"))
    assertEquals("ch1.xhtml", EbookText.resolve("", "ch1.xhtml"))
  }
}
