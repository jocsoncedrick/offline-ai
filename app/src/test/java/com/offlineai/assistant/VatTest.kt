package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class VatTest {
  @Test
  fun addsUaeVatByDefault() {
    assertEquals("210 (200 + 5% VAT of 10)", Calculator.evaluate("200 with VAT"))
    assertEquals("1050 AED (1000 AED + 5% VAT of 50 AED)", Calculator.evaluate("AED 1,000 + VAT"))
    assertEquals("115 (100 + 15% VAT of 15)", Calculator.evaluate("100 with 15% VAT"))
  }

  @Test
  fun takesVatOutOfAGrossAmount() {
    assertEquals("200 before VAT (the 5% VAT in 210 is 10)", Calculator.evaluate("210 including VAT"))
    assertEquals(
      "95.24 AED before VAT (the 5% VAT in 100 AED is 4.76 AED)",
      Calculator.evaluate("100 AED incl. VAT"),
    )
  }

  @Test
  fun vatAloneAndPlainSumsStillWork() {
    assertEquals("12.50 (5% VAT on 250)", Calculator.evaluate("VAT on 250"))
    assertEquals("210 (200 + 5% VAT of 10)", Calculator.evaluate("٢٠٠ with VAT"))
    assertEquals("5", Calculator.evaluate("2 + 3"))
  }
}
