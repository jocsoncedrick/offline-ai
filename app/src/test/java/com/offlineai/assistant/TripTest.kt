package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripTest {
  private fun calc(s: String) = Calculator.evaluate(s)

  @Test fun litresAndCost() {
    assertEquals(
      "Fuel for 250 km at 8 L/100km: 20 litres, costing 59.00 at 2.95 per litre",
      calc("fuel cost for 250 km at 8 l/100km and 2.95 per litre"),
    )
  }

  @Test fun kmPerLitreAndReturnTrip() {
    assertEquals(
      "Fuel for 240 km there and back at 8.3 L/100km: 20 litres, costing 57.00 at 2.85 per litre",
      calc("petrol cost for a return trip of 120 km at 12 km/l, AED 2.85 a litre"),
    )
  }

  @Test fun milesAndMpgWithoutPrice() {
    assertEquals("Fuel for 161 km at 7.8 L/100km: 12.6 litres", calc("fuel needed for 100 miles at 30 mpg"))
  }

  @Test fun otherSumsAreLeftAlone() {
    assertNull(Trip.evaluate("10 mi to km"))
    assertNull(Trip.evaluate("fuel use 8 l/100km to km/l"))
    assertNull(Trip.evaluate("how long is the drive for 250 km at 100 km/h"))
  }
}
