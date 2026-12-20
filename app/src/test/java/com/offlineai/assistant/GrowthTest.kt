package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.Growth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthTest {
  @Test
  fun aSumLeftToGrow() {
    // 50,000 x 1.06^10 = 89,542.38.
    assertEquals(
      "50000.00 AED to start at 6% a year for 10 years, compounded yearly: 89542.38 AED " +
        "(50000.00 AED paid in, 39542.38 AED interest)",
      Growth.evaluate("How much will 50000 AED grow to at 6% for 10 years?"),
    )
    // Monthly compounding: 10,000 x (1 + 0.05/12)^60 = 12,833.59.
    assertTrue(Growth.evaluate("10000 invested at 5% for 5 years compounded monthly")!!.contains(": 12833.59 ("))
  }

  @Test
  fun moneyAddedEachMonth() {
    // 1,000 x ((1 + 0.05/12)^120 - 1) / (0.05/12) = 155,282.28.
    assertEquals(
      "1000.00 a month at 5% a year for 10 years, compounded monthly: 155282.28 " +
        "(120000.00 paid in, 35282.28 interest)",
      Growth.evaluate("saving 1000 a month at 5% for 10 years"),
    )
    // 18 months is 18 payments.
    assertTrue(Growth.evaluate("save 500 a month at 0% for 18 months")!!.contains(": 9000.00 (9000.00 paid in, 0.00 interest)"))
  }

  @Test
  fun aStartAndMonthlyDeposits() {
    // 10,000 x (1 + 0.04/12)^60 = 12,209.97, plus 500 a month = 33,149.49: 45,359.46 in all.
    val text = Growth.evaluate("start with 10000 and add 500 a month at 4% for 5 years")!!
    assertTrue(text, text.startsWith("10000.00 to start and 500.00 a month at 4% a year for 5 years, compounded monthly: 45359.46 (40000.00 paid in"))
  }

  @Test
  fun yearlyAndWeeklyDeposits() {
    // 6,000 a year at 7% for 3 years: 6,000 x (1.07^3 - 1) / 0.07 = 19,289.40.
    assertTrue(Growth.evaluate("investing 6000 a year at 7% for 3 years")!!.contains(": 19289.40 (18000.00 paid in"))
    assertTrue(Growth.evaluate("saving 100 a week at 3% for 1 year")!!.contains("(5200.00 paid in"))
  }

  @Test
  fun otherQuestionsAreLeftAlone() {
    assertNull(Growth.evaluate("monthly payment on 100000 at 4% for 5 years"))
    assertNull(Growth.evaluate("how long to save 20000 at 1500 a month"))
    assertNull(Growth.evaluate("20% off 300"))
    assertNull(Growth.evaluate("what is 5% of 200"))
  }

  @Test
  fun calculatorUsesIt() {
    assertTrue(Calculator.evaluate("saving 1000 a month at 5% for 10 years").contains("155282.28"))
  }
}
