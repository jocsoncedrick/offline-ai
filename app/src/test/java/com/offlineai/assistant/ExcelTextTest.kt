package com.offlineai.assistant

import com.offlineai.assistant.chat.ExcelText
import com.offlineai.assistant.chat.SpreadsheetExport
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExcelTextTest {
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

  private val ns = "xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\""

  @Test fun readsTheAppsOwnExcelFiles() {
    val file = SpreadsheetExport.xlsx(listOf("Item", "Price"), listOf(listOf("Tea", "3.5"), listOf("Cake", "12")))
    assertEquals("Item | Price\nTea | 3.5\nCake | 12", ExcelText.extract(ByteArrayInputStream(file), 10_000))
  }

  @Test fun readsSharedTextGapsAndSeveralSheets() {
    val file =
      zip(
        "xl/workbook.xml" to "<workbook $ns><sheets><sheet name=\"Rent\"/><sheet name=\"Bills\"/></sheets></workbook>",
        "xl/sharedStrings.xml" to
          "<sst $ns><si><t>Month</t></si><si><r><t>Am</t></r><r><t>ount</t></r></si><si><t>Jan</t></si></sst>",
        "xl/worksheets/sheet1.xml" to
          "<worksheet $ns><sheetData>" +
            "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"C1\" t=\"s\"><v>1</v></c></row>" +
            "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>2</v></c><c r=\"C2\"><v>5000</v></c><c r=\"D2\" t=\"b\"><v>1</v></c></row>" +
            "</sheetData></worksheet>",
        "xl/worksheets/sheet2.xml" to
          "<worksheet $ns><sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Water</t></is></c></row></sheetData></worksheet>",
      )
    assertEquals(
      "Sheet: Rent\nMonth |  | Amount\nJan |  | 5000 | TRUE\n\nSheet: Bills\nWater",
      ExcelText.extract(ByteArrayInputStream(file), 10_000),
    )
  }

  @Test fun stopsAtTheLimitAndRefusesOtherFiles() {
    val rows = (1..500).map { listOf("Row $it", "$it") }
    val text = ExcelText.extract(ByteArrayInputStream(SpreadsheetExport.xlsx(listOf("A", "B"), rows)), 200)!!
    assertEquals(200, text.length)
    assertNull(ExcelText.extract(ByteArrayInputStream(zip("word/document.xml" to "<x/>")), 100))
  }
}
