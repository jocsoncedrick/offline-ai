package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.Clocks
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClocksTest {
  // Sunday 20 December 2026, 17:30 in Dubai.
  private val now = Instant.parse("2026-12-20T13:30:00Z")

  @Test
  fun timeNowInACityOrCountry() {
    assertEquals("13:30 Sunday 20 Dec in London (GMT)", Clocks.evaluate("time in London", now))
    assertEquals("21:30 Sunday 20 Dec in Manila (GMT+8)", Clocks.evaluate("What is the time in Manila?", now))
    assertEquals("19:00 Sunday 20 Dec in India (GMT+5:30)", Clocks.evaluate("time in india", now))
    assertEquals("08:30 Sunday 20 Dec in New York (GMT-5)", Clocks.evaluate("time now in new york", now))
    assertEquals("13:30 Sunday 20 Dec in London (GMT)", Clocks.evaluate("what time is it in London right now?", now))
    assertNull(Clocks.evaluate("time in Narnia", now))
  }

  @Test
  fun aTimeInOneCityInAnother() {
    assertEquals("15:00 in Dubai is 19:00 in Manila (same day, GMT+8)", Clocks.evaluate("3 pm Dubai to Manila", now))
    assertEquals("23:00 in Dubai is 03:00 in Manila (next day, GMT+8)", Clocks.evaluate("11pm dubai to manila", now))
    assertEquals(
      "09:30 in New York is 18:30 in Abu Dhabi (same day, GMT+4)",
      Clocks.evaluate("9:30 am New York to Abu Dhabi", now),
    )
    assertEquals("01:00 in UAE is 21:00 in UK (day before, GMT)", Clocks.evaluate("1 am uae in uk", now))
  }

  @Test
  fun calculatorAnswersWorldTimes() {
    assertTrue(Calculator.evaluate("time in London").endsWith(" in London (GMT)"))
    assertEquals("12 + 3".let { Calculator.evaluate(it) }, "15")
  }
}
