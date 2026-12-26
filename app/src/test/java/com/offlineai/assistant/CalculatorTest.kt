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

class CalculatorEdgeCaseTest {
  private fun calc(s: String) = Calculator.evaluate(s)

  @Test fun powerIsRightAssociative() {
    assertEquals("512", calc("2^3^2"))
    assertEquals("256", calc("pow(2, 8)"))
    assertEquals("1.4142135623731", calc("2^0.5"))
  }

  @Test fun percentVariants() {
    assertEquals("40", calc("50% of 80"))
    assertEquals("2", calc("10 % 3 + 1"))
    // A percent after + or - is a share of what comes before it, as on a phone calculator.
    assertEquals("80", calc("100 - 20%"))
    assertEquals("1230", calc("1500 - 18%"))
    assertEquals("920", calc("800 + 15%"))
    assertEquals("115.5", calc("100 + 10% + 5%"))
    assertEquals("230", calc("200 * (1 + 15%)"))
    assertEquals("25", calc("20 + 5"))
  }

  @Test fun commasInNumbersAndArguments() {
    assertEquals("250000", calc("1,000,000 / 4"))
    assertEquals("250", calc("max(1,250)"))
  }

  @Test fun rounding() {
    assertEquals("3", calc("round(2.5)"))
    assertEquals("1.01", calc("round(1.005, 2)"))
    assertEquals("-2", calc("floor(-1.5)"))
    assertEquals("2", calc("ceil(1.2)"))
    assertEquals("2.5", calc("abs(-2.50)"))
  }

  @Test fun factorials() {
    assertEquals("1", calc("0!"))
    assertEquals("120", calc("5!"))
  }

  @Test fun implicitMultiplication() {
    assertEquals("12", calc("(3)(4)"))
    assertEquals("0.3", calc("0.1*3"))
  }

  @Test fun otherFunctions() {
    assertEquals("3", calc("cbrt(27)"))
    assertEquals("0", calc("sin(0)"))
    assertEquals("1", calc("cos(0)"))
    assertEquals("1", calc("ln(e)"))
  }

  @Test fun moreErrors() {
    val bad =
      listOf("171!", "(-1)!", "2.5!", "0^-1", "10 % 0", "2 +* 3", "1 2", "ln(0)", "foo(1)", "x".repeat(501))
    for (expr in bad) {
      try {
        calc(expr)
        fail("Expected an error for: $expr")
      } catch (e: Calculator.CalcException) {
        // expected
      }
    }
  }

  @Test fun arabicAndPersianDigitsWork() {
    assertEquals("35", Calculator.evaluate("٢٥ + ١٠"))
    assertEquals("12.5", Calculator.evaluate("۲۵ ÷ ۲"))
    assertEquals("2.5", Calculator.evaluate("١٫٥ + ١"))
    assertEquals("1250", Calculator.evaluate("١٬٢٥٠"))
  }

  @Test fun unitConversions() {
    assertEquals("3.1069 mi", Calculator.evaluate("5 km to mi"))
    assertEquals("86 F", Calculator.evaluate("30 C to F"))
    assertEquals("100 °C", Calculator.evaluate("212 °F in °C"))
    assertEquals("22.2 C", Calculator.evaluate("72 F to C"))
    assertEquals("-40 F", Calculator.evaluate("-40 C to F"))
    assertEquals("310.2 K", Calculator.evaluate("98.6 F to K"))
    assertEquals("30.48 cm", Calculator.evaluate("12 in in cm"))
    assertEquals("5.5116 lb", Calculator.evaluate("2.5kg to lb"))
    assertEquals("100 km/h", Calculator.evaluate("(50 + 50) km/h to km/h"))
    assertEquals("2000 ml", Calculator.evaluate("2 litres in ml"))
    assertEquals("27 km/h", Calculator.evaluate("7.5 m/s to km/h"))
    try {
      Calculator.evaluate("5 km to kg")
      fail("Expected an error")
    } catch (e: Calculator.CalcException) {
      assertEquals("Can't convert km to kg", e.message)
    }
    // Not a conversion: still ordinary arithmetic or an error.
    assertEquals("4", Calculator.evaluate("2 + 2"))
  }

  @Test fun areaAndFileSizeConversions() {
    assertEquals("111.4836 m2", Calculator.evaluate("1,200 sqft to m2"))
    assertEquals("111.4836 m²", Calculator.evaluate("1200 square feet in square metres"))
    assertEquals("10.7639 sq ft", Calculator.evaluate("1 sq m to sq ft"))
    assertEquals("2.4711 acres", Calculator.evaluate("1 ha to acres"))
    assertEquals("1500 MB", Calculator.evaluate("1.5 GB to MB"))
    try {
      Calculator.evaluate("5 GB to m2")
      fail("Expected an error")
    } catch (e: Calculator.CalcException) {
      assertEquals("Can't convert gb to m2", e.message)
    }
  }

  @Test fun dateSums() {
    assertEquals("95 days", Calculator.evaluate("days between 2026-12-20 and 2027-03-25"))
    assertEquals("-1 day", Calculator.evaluate("Days from 2026-12-20 to 2026-12-19"))
    assertEquals("2027-03-20 (Saturday)", Calculator.evaluate("2026-12-20 + 90 days"))
    assertEquals("2026-12-06 (Sunday)", Calculator.evaluate("2026-12-20 - 2 weeks"))
    assertEquals("2027-02-28 (Sunday)", Calculator.evaluate("2027-01-31 + 1 month"))
    assertEquals("2028-02-29 (Tuesday)", Calculator.evaluate("2024-02-29 + 4 years"))
    try {
      Calculator.evaluate("2026-02-30 + 1 day")
      fail("Expected an error")
    } catch (e: Calculator.CalcException) {
      assertEquals("2026-02-30 is not a real date", e.message)
    }
    // A plain subtraction that only looks like a date is still arithmetic.
    assertEquals("1994", Calculator.evaluate("2026-12-20"))
    // A date in words on its own is a date, not a subtraction.
    assertEquals("2027-01-14 (Thursday)", Calculator.evaluate("14 January 2027"))
    assertEquals("2027-01-14 (Thursday)", Calculator.evaluate("January 14, 2027"))
  }
}
