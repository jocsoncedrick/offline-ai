package com.offlineai.assistant.chat

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Turns a table from an answer into a CSV or Excel (.xlsx) file, entirely on the phone. */
object SpreadsheetExport {
  private val NUMBER = Regex("-?(0|[1-9]\\d{0,14})(\\.\\d{1,10})?")
  /** A number written with thousands commas, such as "1,250" or "-12,000.50". */
  private val GROUPED = Regex("-?[1-9]\\d{0,2}(,\\d{3}){1,4}(\\.\\d{1,10})?")

  /** The cell as a plain number for Excel ("1,250" becomes "1250"), or null if it is not one. */
  fun numberValue(cell: String): String? =
    when {
      NUMBER.matches(cell) -> cell
      GROUPED.matches(cell) -> cell.replace(",", "")
      else -> null
    }

  private fun clean(cell: String): String =
    cell.replace("**", "").replace("`", "").replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]"), "").trim()

  private fun rows(header: List<String>, body: List<List<String>>): List<List<String>> =
    (listOf(header) + body).map { r -> r.map { clean(it) } }

  /** A CSV file, with a byte order mark so Excel reads accents and other scripts correctly. */
  fun csv(header: List<String>, body: List<List<String>>): ByteArray {
    val text =
      rows(header, body).joinToString("\r\n") { row ->
        row.joinToString(",") { cell ->
          // A cell starting with = + @ would run as a formula in a spreadsheet: keep it text.
          val safe = if (cell.isNotEmpty() && cell[0] in "=+-@\t" && !NUMBER.matches(cell)) "'$cell" else cell
          if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
          } else {
            safe
          }
        }
      }
    return byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + (text + "\r\n").toByteArray(Charsets.UTF_8)
  }

  /** An Excel workbook with one sheet; numbers (also "1,250") are real numbers, the rest is text. */
  fun xlsx(header: List<String>, body: List<List<String>>): ByteArray {
    val sheet = StringBuilder()
    sheet.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
    sheet.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")
    rows(header, body).forEachIndexed { r, row ->
      sheet.append("<row r=\"").append(r + 1).append("\">")
      row.forEachIndexed { c, cell ->
        val ref = column(c) + (r + 1)
        val number = if (r > 0) numberValue(cell) else null
        if (number != null) {
          sheet.append("<c r=\"").append(ref).append("\"><v>").append(number).append("</v></c>")
        } else if (cell.isNotEmpty()) {
          sheet.append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
          sheet.append(escape(cell)).append("</t></is></c>")
        }
      }
      sheet.append("</row>")
    }
    sheet.append("</sheetData></worksheet>")

    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      fun add(name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
      val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
      add(
        "[Content_Types].xml",
        head +
          "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
          "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
          "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
          "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
          "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
          "</Types>",
      )
      add(
        "_rels/.rels",
        head +
          "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
          "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
          "</Relationships>",
      )
      add(
        "xl/workbook.xml",
        head +
          "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
          "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
          "<sheets><sheet name=\"Sheet1\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
      )
      add(
        "xl/_rels/workbook.xml.rels",
        head +
          "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
          "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
          "</Relationships>",
      )
      add("xl/worksheets/sheet1.xml", sheet.toString())
    }
    return out.toByteArray()
  }

  /** 0 → A, 25 → Z, 26 → AA. */
  fun column(index: Int): String {
    var n = index
    val sb = StringBuilder()
    do {
      sb.insert(0, 'A' + n % 26)
      n = n / 26 - 1
    } while (n >= 0)
    return sb.toString()
  }

  private fun escape(s: String) =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
