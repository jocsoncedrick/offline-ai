package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class BillTest {
  @Test
  fun splitsABillEvenly() {
    assertEquals("112.50 each for 4", Calculator.evaluate("split 450 between 4"))
    assertEquals(
      "165 AED each for 3 (450 AED + 10% tip of 45 AED = 495 AED)",
      Calculator.evaluate("450 AED split 3 ways with 10% tip"),
    )
  }

  @Test
  fun saysWhenSharesDoNotAddUp() {
    assertEquals(
      "33.33 each for 3; one person pays 33.34 so it adds up",
      Calculator.evaluate("split 100 between 3 people"),
    )
  }

  @Test
  fun tipAloneAndPlainDivisionStillWork() {
    assertEquals("57 AED tip, 437 AED in all", Calculator.evaluate("15% tip on 380 AED"))
    assertEquals("112.5", Calculator.evaluate("450 / 4"))
  }
}
