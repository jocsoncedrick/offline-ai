package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.Gratuity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GratuityTest {
  private val today = LocalDate.of(2026, 12, 20)

  private fun g(text: String) = Gratuity.evaluate(text, today)

  @Test
  fun firstFiveYearsAre21DaysAYear() {
    // 7,000 / 30 x 21 x 2 = 9,800, the figure Gulf News gives for this case.
    assertTrue(g("gratuity on 7000 AED basic for 2 years")!!.contains(": 9800.00 AED (21 days a year, at 233.33 AED a day"))
    // 10,000 / 30 x 21 x 3 = 21,000.
    assertTrue(g("gratuity for 3 years on basic salary 10,000")!!.contains(": 21000.00 (21 days a year"))
  }

  @Test
  fun partYearsCount() {
    // 3 years 6 months: 10,000 / 30 x 21 x 3.5 = 24,500.
    val text = g("end of service for 3 years 6 months basic 10000 dhs")!!
    assertTrue(text, text.startsWith("Gratuity for 3 years 6 months on a basic salary of 10000.00 AED a month: 24500.00 AED"))
  }

  @Test
  fun after5Years30DaysAYear() {
    // 5 x 21 + 3 x 30 = 195 days of 333.33 = 65,000.
    val text = g("gratuity on 10000 basic for 8 years")!!
    assertTrue(text, text.contains(": 65000.00 (21 days a year for the first 5 years, 30 days a year after that"))
  }

  @Test
  fun cappedAtTwoYearsOfBasic() {
    // 105 + 25 x 30 = 855 days of 333.33 = 285,000, capped at 24 x 10,000.
    val text = g("gratuity on 10000 basic for 30 years")!!
    assertTrue(text, text.contains(": 240000.00 (") && text.contains("capped at 2 years' basic salary"))
  }

  @Test
  fun lessThanAYearGetsNothing() {
    val text = g("gratuity for 11 months on 9000 aed basic")!!
    assertTrue(text, text.startsWith("No gratuity for 11 months on a basic salary of 9000.00 AED a month"))
  }

  @Test
  fun fromDatesAndSinceADate() {
    // 2021-01-01 to 2025-12-31 is 5 full years, leap day and all: 21 x 5 x 400 = 42,000.
    val between = g("gratuity on basic 12000 from 2021-01-01 to 2025-12-31")!!
    assertTrue(between, between.startsWith("Gratuity for 5 years (2021-01-01 to 2025-12-31) on a basic salary of 12000.00 a month: 42000.00 ("))
    val since = g("gratuity on basic 12000 since 2024-12-21")!!
    assertTrue(since, since.startsWith("Gratuity for 2 years (2024-12-21 to 2026-12-20)"))
  }

  @Test
  fun partOfAYearFromDates() {
    // 2020-06-01 to 2026-11-30 is 6 years and 183 days: 105 + (1 + 183/365) x 30 days of 200.
    val text = g("gratuity on basic 6000 from 2020-06-01 to 2026-11-30")!!
    assertTrue(text, text.startsWith("Gratuity for 6 years 6 months (2020-06-01 to 2026-11-30) on a basic salary of 6000.00 a month: 30008.22 ("))
  }

  @Test
  fun unpaidLeaveIsLeftOut() {
    val text = g("gratuity on 10000 basic for 1 year with 30 unpaid days")!!
    assertTrue(text, text.startsWith("No gratuity for 1 year less 30 unpaid days"))
  }

  @Test
  fun otherQuestionsAreLeftAlone() {
    assertNull(g("monthly payment on 100000 at 4% for 5 years"))
    assertNull(g("gratuity"))
    assertNull(g("what is gratuity on 10000"))
  }

  @Test
  fun calculatorUsesIt() {
    assertTrue(Calculator.evaluate("gratuity on 7000 AED basic for 2 years").contains("9800.00 AED"))
  }
}
