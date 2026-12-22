package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class WordsTest {
  @Test
  fun writesDirhamsAndFilsForACheque() {
    assertEquals(
      "One thousand two hundred fifty dirhams and fifty fils only",
      Calculator.evaluate("1250.50 AED in words"),
    )
    assertEquals("One dirham only", Calculator.evaluate("AED 1 in words"))
    assertEquals(
      "Twenty-five thousand dirhams and one fils only",
      Calculator.evaluate("25,000.01 dirhams in words"),
    )
  }

  @Test
  fun writesOtherCurrencies() {
    assertEquals("Ninety-nine dollars and ninety-nine cents only", Calculator.evaluate("$99.99 in words"))
    assertEquals("Three million five hundred pesos only", Calculator.evaluate("3000500 PHP in words"))
    assertEquals("Forty pounds and one penny only", Calculator.evaluate("£40.01 in words"))
  }

  @Test
  fun writesPlainNumbers() {
    assertEquals("Seventy-five thousand", Calculator.evaluate("75000 in words"))
    assertEquals("Zero", Calculator.evaluate("0 in words"))
    assertEquals("Three point one four", Calculator.evaluate("3.14 in words"))
    assertEquals(
      "One billion two hundred thirty-four million five hundred sixty-seven thousand eight hundred ninety",
      Calculator.evaluate("1,234,567,890 in words"),
    )
  }

  @Test
  fun ordinarySumsStillWork() {
    assertEquals("12", Calculator.evaluate("7 + 5"))
  }

  @Test fun lessThanOneDirhamNamesOnlyTheFils() {
    assertEquals("Fifty fils only", Calculator.evaluate("0.50 AED in words"))
    assertEquals("One penny only", Calculator.evaluate("£0.01 in words"))
    assertEquals("Zero dirhams only", Calculator.evaluate("0 AED in words"))
  }
}
