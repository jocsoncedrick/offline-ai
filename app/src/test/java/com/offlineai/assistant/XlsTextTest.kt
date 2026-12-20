package com.offlineai.assistant

import com.offlineai.assistant.chat.XlsText
import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XlsTextTest {
  private fun file(name: String) =
    requireNotNull(javaClass.classLoader!!.getResourceAsStream("files/$name")) { "missing $name" }

  @Test
  fun readsSheetsCellsAndFormulaResults() {
    // Saved as "Excel 97-2003" by LibreOffice: text, numbers, TRUE/FALSE, Arabic, and formulas
    // (a sum, a text result and a division by zero), then a second sheet of 400 rows.
    val text = file("budget.xls").use { XlsText.extract(it, 1_000_000) }!!
    val lines = text.lines()
    assertEquals(
      listOf(
        "Sheet: Budget",
        "Item | Cost | Paid",
        "Rent | 85000 | TRUE |  | مرحبا",
        "Salik tolls | 12.5 | FALSE",
        "Café | -3.25",
        "Total | 85009.25 | high | #DIV/0!",
        "",
        "Sheet: Big list",
        "Name number 1 with a longer label | 1.5",
      ),
      lines.take(9),
    )
    // The shared text runs over several records; the last of it must still be right.
    assertEquals("Name number 400 with a longer label | 600", lines.last())
    assertEquals(408, lines.size)
  }

  @Test
  fun stopsAtTheLimit() {
    val text = file("budget.xls").use { XlsText.extract(it, 120) }!!
    assertEquals(120, text.length)
    assertTrue(text.startsWith("Sheet: Budget\nItem | Cost | Paid"))
  }

  @Test
  fun numbersReadLikeExcelShowsThem() {
    assertEquals("85000", XlsText.number(85000.0))
    assertEquals("0.1", XlsText.number(0.1))
    assertEquals("-3.25", XlsText.number(-3.25))
    assertEquals("0.000001", XlsText.number(1e-6))
  }

  @Test
  fun notAnExcelFile() {
    assertNull(XlsText.extract(ByteArrayInputStream("<html><table><tr><td>1</td></tr></table>".toByteArray()), 100))
    assertNull(file("tenancy.doc").use { XlsText.extract(it, 100) })
  }
}
