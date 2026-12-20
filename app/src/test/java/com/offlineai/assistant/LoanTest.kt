package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class LoanTest {
  @Test
  fun monthlyPaymentOnAFixedRateLoan() {
    assertEquals(
      "1841.65 a month for 60 months (110499.00 in all, 10499.00 interest)",
      Calculator.evaluate("monthly payment on 100,000 at 4% for 5 years"),
    )
    assertEquals(
      "1788.48 AED a month for 48 months (85847.04 AED in all, 5847.04 AED interest)",
      Calculator.evaluate("80000 AED loan at 3.5% over 48 months"),
    )
  }

  @Test
  fun interestFreeLoan() {
    assertEquals(
      "1000.00 a month for 12 months (12000.00 in all, 0.00 interest)",
      Calculator.evaluate("loan of 12000 at 0% for 1 year"),
    )
  }

  @Test
  fun otherPercentSumsAreLeftAlone() {
    assertEquals("15", Calculator.evaluate("10% of 150"))
  }
}
