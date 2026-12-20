package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class KitchenUnitsTest {
  @Test
  fun spoonsAndCups() {
    assertEquals("3 tsp", Calculator.evaluate("1 tbsp to tsp"))
    assertEquals("16 tbsp", Calculator.evaluate("1 cup to tbsp"))
    assertEquals("14.78676478125 ml", Calculator.evaluate("1 tablespoon to ml"))
  }

  @Test
  fun fluidOuncesPintsAndStone() {
    assertEquals("8 fl oz", Calculator.evaluate("1 cup to fl oz"))
    assertEquals("2 pints", Calculator.evaluate("1 quart to pints"))
    assertEquals("12.70058636 kg", Calculator.evaluate("2 stone to kg"))
  }
}
