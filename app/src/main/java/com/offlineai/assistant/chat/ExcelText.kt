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
 * Reads the cells of an Excel file (.xlsx) on the phone, so the AI can work with a table. An
 * .xlsx file is a zip archive: the sheets are in xl/worksheets/, repeated text in
 * xl/sharedStrings.xml and the sheet names in xl/workbook.xml. Formulas are not worked out;
 * the value Excel saved with them is used. Old .xls files are read by [XlsText].
 */
object ExcelText {
  /** The most XML that is read in all, so a damaged or hostile file can't fill memory. */
  const val MAX_XML_BYTES = 30_000_000

  private val SHEET_FILE = Regex("xl/worksheets/sheet(\\d+)\\.xml")
  private val CELL_REF = Regex("([A-Z]+)(\\d+)")

  /** Thrown when the text is long enough, to stop reading early. */
  private class Enough : RuntimeException()

  /**
   * The workbook as text: each sheet under its name, one line per row, cells separated by
   * " | ". Returns null if the file is not an Excel workbook.
   */
  fun extract(input: InputStream, maxChars: Int): String? {
    val parts = mutableMapOf<String, ByteArray>()
    var total = 0
    ZipInputStream(input).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: break
        val name = entry.name
        if (name == "xl/sharedStrings.xml" || name == "xl/workbook.xml" || SHEET_FILE.matches(name)) {
          val bytes = zip.readUpTo(MAX_XML_BYTES - total)
          total += bytes.size
          parts[name] = bytes
          if (total >= MAX_XML_BYTES) break
        }
      }
    }
    val sheets =
      parts.keys
        .mapNotNull { k -> SHEET_FILE.matchEntire(k)?.groupValues?.get(1)?.toInt()?.let { it to k } }
        .sortedBy { it.first }
    if (sheets.isEmpty()) return null
    val shared = parts["xl/sharedStrings.xml"]?.let { sharedStrings(it) } ?: emptyList()
    val names = parts["xl/workbook.xml"]?.let { sheetNames(it) } ?: emptyList()

    val out = StringBuilder()
    try {
      for ((index, sheet) in sheets.withIndex()) {
        val rows = rows(parts.getValue(sheet.second), shared)
        if (rows.isEmpty()) continue
        if (sheets.size > 1) {
          if (out.isNotEmpty()) out.append('\n')
          out.append("Sheet: ").append(names.getOrNull(index) ?: "Sheet ${sheet.first}").append('\n')
        }
        for (row in rows) {
          out.append(row.joinToString(" | ")).append('\n')
          if (out.length >= maxChars) throw Enough()
        }
      }
    } catch (e: Enough) {
      // Long enough: the rest is not needed.
    }
    return out.toString().trim().take(maxChars)
  }

  /** 'A' is column 0, 'Z' 25, 'AA' 26. */
  internal fun columnIndex(letters: String): Int =
    letters.fold(0) { n, c -> n * 26 + (c - 'A' + 1) } - 1

  private fun sharedStrings(xml: ByteArray): List<String> {
    val list = mutableListOf<String>()
    val current = StringBuilder()
    var inText = false
    var phonetic = 0
    parse(
      xml,
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          when (local) {
            "si" -> current.setLength(0)
            "rPh" -> phonetic++
            "t" -> inText = phonetic == 0
          }
        }

        override fun endElement(uri: String?, local: String?, qName: String?) {
          when (local) {
            "si" -> list.add(current.toString())
            "rPh" -> phonetic--
            "t" -> inText = false
          }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
          if (inText) current.append(ch, start, length)
        }
      },
    )
    return list
  }

  private fun sheetNames(xml: ByteArray): List<String> {
    val names = mutableListOf<String>()
    parse(
      xml,
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          if (local == "sheet") names.add(attrs?.getValue("name") ?: "Sheet ${names.size + 1}")
        }
      },
    )
    return names
  }

  /** The sheet's rows, each as its cells in column order with gaps filled and empty ends cut. */
  private fun rows(xml: ByteArray, shared: List<String>): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = sortedMapOf<Int, String>()
    var column = 0
    var type: String? = null
    val value = StringBuilder()
    var reading = false
    parse(
      xml,
      object : DefaultHandler() {
        override fun startElement(uri: String?, local: String?, qName: String?, attrs: Attributes?) {
          when (local) {
            "row" -> row = sortedMapOf()
            "c" -> {
              val ref = attrs?.getValue("r")
              column = ref?.let { CELL_REF.matchEntire(it)?.groupValues?.get(1) }?.let { columnIndex(it) }
                ?: (row.keys.maxOrNull()?.plus(1) ?: 0)
              type = attrs?.getValue("t")
              value.setLength(0)
            }
            "v", "t" -> reading = true
          }
        }

        override fun endElement(uri: String?, local: String?, qName: String?) {
          when (local) {
            "v", "t" -> reading = false
            "c" -> {
              val raw = value.toString()
              val text =
                when (type) {
                  "s" -> raw.trim().toIntOrNull()?.let { shared.getOrNull(it) } ?: ""
                  "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                  else -> raw
                }
              val clean = text.replace(Regex("\\s+"), " ").trim()
              if (clean.isNotEmpty() && column in 0..16_383) row[column] = clean
            }
            "row" -> {
              if (row.isNotEmpty()) {
                val last = row.lastKey()
                rows.add((0..last).map { row[it] ?: "" })
              }
            }
          }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
          if (reading) value.append(ch, start, length)
        }
      },
    )
    return rows
  }

  private fun parse(xml: ByteArray, handler: DefaultHandler) {
    val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
    // A workbook never needs a DTD; refusing one keeps outside files from being read.
    runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
    runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
    factory.newSAXParser().parse(InputSource(ByteArrayInputStream(xml)), handler)
  }
}
