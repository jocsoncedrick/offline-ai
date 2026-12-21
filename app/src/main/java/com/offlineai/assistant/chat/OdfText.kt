package com.offlineai.assistant.chat

import com.offlineai.assistant.readUpTo
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Reads the words of an OpenDocument file on the phone: text (.odt), spreadsheet (.ods) or
 * presentation (.odp), as saved by LibreOffice, Google Docs downloads and Collabora. Each is a
 * zip archive whose words are in content.xml. Paragraphs and headings come through as lines,
 * table rows as cells joined by " | ", sheets under "Sheet: name" and slides under "Slide N".
 */
object OdfText {
  /** The most XML that is read, so a damaged or hostile file can't fill memory. */
  const val MAX_XML_BYTES = 30_000_000

  /** The file as text, or null when it has no content.xml (not an OpenDocument file). */
  fun extract(input: InputStream, maxChars: Int): String? {
    var content: ByteArray? = null
    ZipInputStream(input).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        if (entry.name == "content.xml") {
          content = zip.readUpTo(MAX_XML_BYTES)
          break
        }
      }
    }
    val xml = content ?: return null
    return lines(xml, maxChars).joinToString("\n").trim().take(maxChars)
  }

  private fun lines(xml: ByteArray, maxChars: Int): List<String> {
    val out = mutableListOf<String>()
    var size = 0
    val paragraph = StringBuilder()
    val cells = mutableListOf<String>()
    var paragraphDepth = 0
    var cellDepth = 0
    var slide = 0
    var isSpreadsheet = false

    fun add(line: String) {
      val clean = line.replace(Regex("[ \\t]+"), " ").trim()
      if (clean.isEmpty() || size >= maxChars) return
      out.add(clean)
      size += clean.length + 1
    }

    val handler =
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          when (local) {
            "spreadsheet" -> isSpreadsheet = true
            "table" ->
              if (isSpreadsheet) attrs?.getValue(TABLE_NS, "name")?.let { add("Sheet: $it") }
            "page" -> if (uri == DRAW_NS) add("Slide ${++slide}")
            "table-row" -> cells.clear()
            "table-cell" -> {
              if (cellDepth == 0) paragraph.setLength(0)
              cellDepth++
            }
            "p", "h" -> {
              if (paragraphDepth > 0 || cellDepth > 0) paragraph.append(' ') else paragraph.setLength(0)
              paragraphDepth++
            }
            "s" -> paragraph.append(' ')
            "tab" -> paragraph.append(' ')
            "line-break" -> paragraph.append(' ')
          }
        }

        override fun endElement(uri: String?, local: String?, qName: String?) {
          when (local) {
            "p", "h" -> {
              paragraphDepth--
              if (paragraphDepth == 0 && cellDepth == 0) add(paragraph.toString())
            }
            "table-cell" -> {
              cellDepth--
              if (cellDepth == 0) cells.add(paragraph.toString().replace(Regex("\\s+"), " ").trim())
            }
            "table-row" -> {
              // Spreadsheets end rows with many empty cells: drop them.
              while (cells.isNotEmpty() && cells.last().isEmpty()) cells.removeAt(cells.size - 1)
              if (cells.isNotEmpty()) add(cells.joinToString(" | "))
              cells.clear()
            }
          }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
          if (paragraphDepth > 0) paragraph.append(ch, start, length)
        }
      }
    val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
    // A document never needs a DTD; refusing one keeps outside files from being read.
    runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    factory.newSAXParser().parse(InputSource(ByteArrayInputStream(xml)), handler)
    return out
  }

  private const val TABLE_NS = "urn:oasis:names:tc:opendocument:xmlns:table:1.0"
  private const val DRAW_NS = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
}
