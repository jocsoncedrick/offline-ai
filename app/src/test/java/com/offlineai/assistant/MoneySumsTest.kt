package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneySumsTest {
  @Test
  fun sumsWithOneCurrencyKeepIt() {
    assertEquals("187.50 AED", Calculator.evaluate("15% of 1250 AED"))
    assertEquals("187.50 AED", Calculator.evaluate("15% of AED 1250"))
    assertEquals("150.00 AED", Calculator.evaluate("5% of 3000 dirhams"))
    assertEquals("250.00 AED", Calculator.evaluate("200 AED + 50 AED"))
    assertEquals("500.00 AED", Calculator.evaluate("1500 dhs / 3"))
    assertEquals("135.00 USD", Calculator.evaluate("$45 * 3"))
  }

  @Test
  fun twoCurrenciesOrNoSumAreLeftAlone() {
    assertNull(WorkedOut.find("100 USD + 50 AED"))
    assertNull(WorkedOut.find("how much is 50 AED"))
    assertNull(WorkedOut.find("I paid 300 AED for 2 tickets"))
  }

  @Test
  fun aQuestionWithACurrencyIsWorkedOut() {
    assertEquals("187.50 AED", WorkedOut.find("What is 15% of 1250 AED?")?.result)
  }
}
