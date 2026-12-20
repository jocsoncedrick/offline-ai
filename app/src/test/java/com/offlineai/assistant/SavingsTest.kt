package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class SavingsTest {
  @Test
  fun howLongToReachAGoal() {
    assertEquals(
      "14 months to save 20000 at 1500 a month (the last month only needs 500)",
      Calculator.evaluate("how long to save 20,000 at 1500 a month"),
    )
    assertEquals(
      "10 weeks to save 1000 at 100 a week",
      Calculator.evaluate("How many weeks to save 1000 AED at 100 AED per week?"),
    )
  }

  @Test
  fun howMuchEachMonth() {
    assertEquals(
      "2500 a month to save 20000 in 8 months",
      Calculator.evaluate("how much a month to save 20000 in 8 months"),
    )
    assertEquals(
      "333.34 a month to save 1000 in 3 months",
      Calculator.evaluate("how much per month to save 1000 in 3 months"),
    )
  }
}
