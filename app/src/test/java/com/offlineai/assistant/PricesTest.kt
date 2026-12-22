package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PricesTest {
  private fun calc(s: String) = Calculator.evaluate(s)

  @Test fun comparesByTheKilo() {
    assertEquals(
      "Cheapest: 2 kg for 15.75, 7.88 per kg; 1.5 kg for 12.50: 8.33 per kg (5.8% more)",
      calc("compare 1.5 kg for 12.50 and 2 kg for 15.75"),
    )
  }

  @Test fun gramsAndKilosCompare() {
    assertEquals(
      "Cheapest: 1 kg for 9, 9.00 per kg; 500 g for 4.95: 9.90 per kg (10% more)",
      calc("which is cheaper: 500 g for 4.95 or 1 kg for 9?"),
    )
  }

  @Test fun litresPiecesAndPriceFirst() {
    assertEquals(
      "Cheapest: AED 7.50 for 1.5 l, 5.00 per litre; 500 ml for 2.75: 5.50 per litre (10% more)",
      calc("compare 500 ml for 2.75 vs AED 7.50 for 1.5 l"),
    )
    assertTrue(calc("compare 12 rolls for 18.95, 32 rolls for 45").startsWith("Cheapest: 32 rolls for 45, 1.41 per piece"))
    assertEquals(
      "Cheapest: 10 eggs for 1.20, 0.120 per piece; 6 eggs for 0.75: 0.125 per piece (4.2% more)",
      calc("compare 6 eggs for 0.75 and 10 eggs for 1.20"),
    )
  }

  @Test fun arabicDigitsWork() {
    assertTrue(calc("compare ٢ kg for ١٥ and 1 kg for 8").startsWith("Cheapest: 2 kg for 15, 7.50 per kg"))
  }

  @Test(expected = Calculator.CalcException::class)
  fun differentKindsAreRefused() {
    calc("compare 1 kg for 10 and 1 l for 8")
  }

  @Test fun ordinarySumsAreUntouched() {
    assertEquals("4", calc("2 + 2"))
  }
}
