package com.offlineai.assistant.chat

import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Reads the text of a Word file (.docx) on the phone. A .docx file is a zip archive whose
 * text is in word/document.xml; only that part is read. Old .doc files are read by [DocText].
 */
object WordText {
  private const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

  /** The most of the document's XML that is read, so a damaged or hostile file can't fill memory. */
  const val MAX_XML_BYTES = 30_000_000L

  /** Thrown when the text is long enough, to stop reading early. */
  private class Enough : RuntimeException()

  /**
   * The document's text, with one line per paragraph and table cells separated by " | ".
   * Returns null if the file is not a Word document.
   */
  fun extract(input: InputStream, maxChars: Int): String? {
    ZipInputStream(input).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: return null
        if (entry.name == "word/document.xml") return parse(Limited(zip, MAX_XML_BYTES), maxChars)
      }
    }
  }

  private fun parse(xml: InputStream, maxChars: Int): String {
    val out = StringBuilder()
    val handler =
      object : DefaultHandler() {
        private var inText = false
        private var cellDepth = 0

        private fun add(s: String) {
          out.append(s)
          if (out.length >= maxChars) throw Enough()
        }

        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          if (uri != WORD_NS) return
          when (local) {
            "t" -> inText = true
            "tab" -> add("\t")
            "br", "cr" -> add(if (cellDepth > 0) " " else "\n")
            "tc" -> cellDepth++
          }
        }

        override fun endElement(uri: String?, local: String?, qName: String?) {
          if (uri != WORD_NS) return
          when (local) {
            "t" -> inText = false
            "p" -> add(if (cellDepth > 0) " " else "\n")
            "tc" -> {
              cellDepth--
              trimEndSpaces()
              add(" | ")
            }
            "tr" -> {
              if (out.endsWith(" | ")) out.setLength(out.length - 3)
              add("\n")
            }
          }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
          if (inText) add(String(ch, start, length))
        }

        private fun trimEndSpaces() {
          while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
        }
      }
    val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
    // A Word document never needs a DTD; refusing one keeps outside files from being read.
    runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    try {
      factory.newSAXParser().parse(InputSource(xml), handler)
    } catch (e: Enough) {
      // Long enough: the rest is not needed.
    }
    return tidy(out.toString()).take(maxChars)
  }

  /** Removes empty lines in runs and spaces at line ends. */
  fun tidy(text: String): String =
    text
      .lines()
      .joinToString("\n") { it.trimEnd() }
      .replace(Regex("\\n{3,}"), "\n\n")
      .trim()

  /** Stops reading after [limit] bytes. */
  private class Limited(private val inner: InputStream, private var limit: Long) : InputStream() {
    override fun read(): Int {
      if (limit <= 0) return -1
      val b = inner.read()
      if (b >= 0) limit--
      return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
      if (limit <= 0) return -1
      val n = inner.read(b, off, minOf(len.toLong(), limit).toInt())
      if (n > 0) limit -= n
      return n
    }

    // The zip stream is closed by its owner.
    override fun close() {}
  }
}
