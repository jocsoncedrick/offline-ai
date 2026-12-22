package com.offlineai.assistant

import com.offlineai.assistant.llm.Dates
import com.offlineai.assistant.llm.WorkedOut
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LeapYearTest {
  private val today = LocalDate.of(2026, 12, 22)

  @Test
  fun leapYears() {
    assertEquals("Yes, 2028 is a leap year: February has 29 days and the year 366", Dates.evaluate("is 2028 a leap year?", today))
    assertEquals("No, 1900 is not a leap year: February has 28 days and the year 365", Dates.evaluate("is 1900 a leap year", today))
    assertTrue(Dates.evaluate("is this year a leap year", today)!!.startsWith("No, 2026"))
  }

  @Test
  fun daysInAMonth() {
    assertEquals("29 days in February 2028", Dates.evaluate("how many days in february 2028", today))
    assertEquals("28 days in February 2027", Dates.evaluate("how many days are there in february?", today))
    assertEquals("31 days in December 2026", Dates.evaluate("how many days in this month", today))
  }

  @Test
  fun askedAsAQuestion() {
    assertTrue(WorkedOut.find("Is 2028 a leap year?")!!.result.startsWith("Yes"))
    assertTrue(WorkedOut.find("How many days are in February?")!!.result.contains(" days in February "))
  }
}
