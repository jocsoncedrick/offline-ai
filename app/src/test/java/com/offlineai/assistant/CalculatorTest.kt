package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CalculatorTest {
  private fun calc(s: String) = Calculator.evaluate(s)

  @Test fun basics() {
    assertEquals("4", calc("2+2"))
    assertEquals("14", calc("2 + 3 * 4"))
    assertEquals("20", calc("(2 + 3) * 4"))
    assertEquals("2.5", calc("10 / 4"))
    assertEquals("-3", calc("-3"))
    assertEquals("7", calc("10 - 3"))
  }

  @Test fun decimalsAreExact() {
    assertEquals("0.3", calc("0.1 + 0.2"))
    assertEquals("1234.56", calc("1,234.56"))
    assertEquals("3750", calc("1,250 * 3"))
    assertEquals("0.333333333333333", calc("1/3"))
  }

  @Test fun bigNumbers() {
    assertEquals("121932631112635269", calc("123456789 * 987654321"))
    assertEquals("1", calc("1/3*3"))
    assertEquals("1024", calc("2^10"))
    assertEquals("1024", calc("2**10"))
    assertEquals("0.5", calc("2^-1"))
    assertEquals("-4", calc("-2^2"))
  }

  @Test fun percentAndRemainder() {
    assertEquals("30", calc("15% of 200"))
    assertEquals("0.15", calc("15%"))
    assertEquals("1", calc("10 % 3"))
    assertEquals("230", calc("200 * (1 + 15%)"))
  }

  @Test fun functionsAndConstants() {
    assertEquals("4", calc("sqrt(16)"))
    assertEquals("1.4142135623731", calc("sqrt(2)"))
    assertEquals("120", calc("5!"))
    assertEquals("7", calc("max(3, 7, 5)"))
    assertEquals("3.14", calc("round(pi, 2)"))
    assertEquals("14", calc("2(3+4)"))
    assertEquals("5", calc("abs(-5)"))
    assertEquals("1000", calc("1e3"))
    assertEquals("3", calc("log(1000)"))
  }

  @Test fun unicodeOperators() {
    assertEquals("12", calc("3 × 4"))
    assertEquals("3", calc("12 ÷ 4"))
    assertEquals("5", calc("8 − 3"))
    assertEquals("6", calc("2 * 3 ="))
  }

  @Test fun promptsContainTheUsersText() {
    val email =
      com.offlineai.assistant.chat.Prompts.build(
        com.offlineai.assistant.chat.QuickAction.EMAIL,
        "meeting moved to Friday | 3pm",
        mapOf("tone" to "friendly", "length" to "long"),
      )
    assertTrue(email.contains("meeting moved to Friday | 3pm"))
    assertTrue(email.contains("warm and friendly"))
    assertTrue(email.contains("two to four short paragraphs"))
    val translate =
      com.offlineai.assistant.chat.Prompts.build(
        com.offlineai.assistant.chat.QuickAction.TRANSLATE,
        "Good morning",
        mapOf("language" to "Arabic"),
      )
    assertTrue(translate.contains("into Arabic"))
    assertEquals("Hello", com.offlineai.assistant.chat.Prompts.build(null, " Hello "))
  }

  @Test fun errorsAreReported() {
    for (bad in listOf("1/0", "2 +", "hello", "sqrt(-1)", "(2+3", "", "1..2")) {
      try {
        calc(bad)
        fail("Expected an error for: $bad")
      } catch (e: Calculator.CalcException) {
        // expected
      }
    }
  }
}
