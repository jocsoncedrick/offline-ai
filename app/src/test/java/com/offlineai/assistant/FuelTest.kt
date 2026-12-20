package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FuelTest {
  @Test
  fun litresPer100kmAndKmPerLitreGoBothWays() {
    assertEquals("12.5 km/l", Calculator.evaluate("8 l/100km to km/l"))
    assertEquals("8 L/100km", Calculator.evaluate("12.5 km/l to litres per 100 km"))
  }

  @Test
  fun milesPerGallon() {
    val answer = Calculator.evaluate("30 mpg to l/100km")
    assertTrue(answer, answer.startsWith("7.84") && answer.endsWith(" l/100km"))
    assertTrue(Calculator.evaluate("10 km/l to mpg").startsWith("23.52"))
  }

  @Test
  fun otherConversionsAreUnchanged() {
    assertEquals("3.10685596118667 mi", Calculator.evaluate("5 km to mi"))
    assertEquals("12.5", Calculator.evaluate("100 / 8"))
  }
}
