package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoreUnitsTest {
  private fun starts(expected: String, question: String) {
    val got = Calculator.evaluate(question)
    assertTrue("$question gave $got", got.startsWith(expected))
  }

  @Test
  fun goldWeights() {
    assertEquals("23.3276076 g", Calculator.evaluate("2 tola to g"))
    assertEquals("31.1034768 g", Calculator.evaluate("1 troy oz to g"))
    assertEquals("1 g", Calculator.evaluate("5 carats to g"))
  }

  @Test
  fun tyrePressure() {
    assertEquals("100 kpa", Calculator.evaluate("1 bar to kpa"))
    starts("2.068", "30 psi to bar")
    starts("14.69", "1 atm to psi")
  }

  @Test
  fun energyAndPower() {
    assertEquals("4.184 kj", Calculator.evaluate("1 kcal to kj"))
    assertEquals("3600 kj", Calculator.evaluate("1 kwh to kj"))
    assertEquals("2092 kJ", Calculator.evaluate("500 calories to kJ"))
    starts("1.341", "1 kw to hp")
    starts("111.8", "150 hp to kw")
  }

  @Test
  fun time() {
    assertEquals("1.5 hours", Calculator.evaluate("90 min to hours"))
    assertEquals("24 hours", Calculator.evaluate("1 day to hours"))
    assertEquals("7 days", Calculator.evaluate("1 week to days"))
  }

  @Test
  fun oldConversionsStillWork() {
    assertEquals("3 tsp", Calculator.evaluate("1 tbsp to tsp"))
    starts("86", "30 C to F")
  }
}
