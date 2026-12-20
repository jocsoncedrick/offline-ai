package com.offlineai.assistant

import com.offlineai.assistant.chat.SpreadsheetExport
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpreadsheetExportTest {
  private val header = listOf("Item", "Price")
  private val rows = listOf(listOf("**Tea**, hot", "3.5"), listOf("=SUM(A1)", "12"), listOf("A & B", ""))

  @Test fun csvQuotesCommasAndKeepsFormulasAsText() {
    val bytes = SpreadsheetExport.csv(header, rows)
    assertEquals(0xEF.toByte(), bytes[0])
    val text = bytes.copyOfRange(3, bytes.size).toString(Charsets.UTF_8)
    assertEquals("Item,Price\r\n\"Tea, hot\",3.5\r\n'=SUM(A1),12\r\nA & B,\r\n", text)
  }

  @Test fun xlsxIsAZipWithNumbersAndText() {
    val files = mutableMapOf<String, String>()
    ZipInputStream(ByteArrayInputStream(SpreadsheetExport.xlsx(header, rows))).use { zip ->
      while (true) {
        val e = zip.nextEntry ?: break
        files[e.name] = zip.readBytes().toString(Charsets.UTF_8)
      }
    }
    assertTrue(files.keys.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/worksheets/sheet1.xml")))
    val sheet = files.getValue("xl/worksheets/sheet1.xml")
    assertTrue(sheet, sheet.contains("<c r=\"A1\" t=\"inlineStr\"><is><t xml:space=\"preserve\">Item</t></is></c>"))
    assertTrue(sheet, sheet.contains("<c r=\"B2\"><v>3.5</v></c>"))
    assertTrue(sheet, sheet.contains(">A &amp; B<"))
    assertTrue(sheet, sheet.contains(">Tea, hot<"))
  }

  @Test fun columnLetters() {
    assertEquals("A", SpreadsheetExport.column(0))
    assertEquals("Z", SpreadsheetExport.column(25))
    assertEquals("AA", SpreadsheetExport.column(26))
    assertEquals("AB", SpreadsheetExport.column(27))
  }

  @Test fun numbersWithThousandsCommasBecomeNumbers() {
    assertEquals("1250", SpreadsheetExport.numberValue("1,250"))
    assertEquals("-12000.5", SpreadsheetExport.numberValue("-12,000.5"))
    assertEquals("3.5", SpreadsheetExport.numberValue("3.5"))
    assertEquals(null, SpreadsheetExport.numberValue("1,25"))
    assertEquals(null, SpreadsheetExport.numberValue("12,34,567"))
    assertEquals(null, SpreadsheetExport.numberValue("Tea, hot"))
  }
}
