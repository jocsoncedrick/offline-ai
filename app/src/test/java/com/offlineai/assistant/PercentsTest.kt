package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class PercentsTest {
  @Test
  fun shareOfAWhole() {
    assertEquals("25% (45 of 180)", Calculator.evaluate("45 as a percent of 180"))
    assertEquals("25% (45 of 180)", Calculator.evaluate("what percent of 180 is 45?"))
    assertEquals("33.33% (1 of 3)", Calculator.evaluate("1 is what percentage of 3"))
  }

  @Test
  fun changeBetweenTwoNumbers() {
    assertEquals("up 25% (from 80 to 100, 20 more)", Calculator.evaluate("percent change from 80 to 100"))
    assertEquals(
      "down 12.5% (from 4000 to 3500, 500 less)",
      Calculator.evaluate("change from 4,000 to 3,500"),
    )
    assertEquals("no change (both are 7)", Calculator.evaluate("increase from 7 to 7"))
  }

  @Test
  fun ordinaryPercentSumsAreUnchanged() {
    assertEquals("15", Calculator.evaluate("10% of 150"))
  }
}
