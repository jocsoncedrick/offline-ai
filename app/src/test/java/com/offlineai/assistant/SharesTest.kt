package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SharesTest {
  private fun c(q: String) = Calculator.evaluate(q)

  @Test
  fun ratioSplits() {
    assertEquals("900 and 1500 (2400 in the ratio 3:5)", c("split 2400 in the ratio 3:5"))
    assertEquals("2000, 3000 and 5000 (10000 in the ratio 2:3:5)", c("divide 10000 in the ratio 2:3:5"))
    assertEquals("600 and 300 (900 in the ratio 2:1)", c("share 900 between Ali and Sara in the ratio 2:1"))
  }

  @Test
  fun thingsSharedOut() {
    assertEquals("2 each, 2 left over (12 slices between 5)", c("12 slices between 5 people, how many each"))
    assertEquals("7 each, 2 left over (30 sweets between 4)", c("30 sweets among 4 kids, how many left over"))
  }

  @Test
  fun moneyIsNotSharedOutAsWholeThings() {
    val r = runCatching { c("100 AED for 3 friends, how much each") }.getOrNull()
    assertTrue(r == null || !r.contains("left over"))
  }

  @Test
  fun runningPace() {
    assertEquals("5:12 per km (11.54 km/h)", c("I ran 10 km in 52 minutes, what's my pace per km"))
    assertEquals("21:40 per mile (2.77 mph)", c("walked 3 miles in 1 hour 5 minutes, pace per mile"))
  }

  @Test
  fun monthlyOrYearly() {
    assertEquals(
      "paying yearly is cheaper by 500 a year (250 a month is 3000 a year, against 2500)",
      c("Gym is 250 a month or 2500 a year, which is cheaper"),
    )
    assertEquals(
      "paying monthly is cheaper by 60 a year (120 a month is 1440 a year, against 1500)",
      c("monthly 120 or yearly 1500, which should I pick"),
    )
  }

  @Test
  fun heightInFeetAndInches() {
    assertEquals("5 ft 10.9 in (180 cm)", c("180 cm, how tall is that in feet and inches"))
    assertEquals("4 ft 11.8 in (152 cm)", c("152 cm in feet and inches"))
  }
}
