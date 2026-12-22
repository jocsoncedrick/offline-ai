package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DurationsTest {
  private fun calc(s: String) = Calculator.evaluate(s)

  @Test
  fun timeBetweenClockTimes() {
    assertEquals("8 hours 25 minutes (8.42 hours)", calc("hours between 9:15 am and 5:40 pm"))
    assertEquals("265 minutes (4 hours 25 minutes)", calc("how many minutes from 9:45 am to 2:10 pm"))
    assertEquals("40 minutes", calc("how many minutes from 9:45 am to 10:25 am"))
    assertEquals("8 hours 30 minutes (8.5 hours), running past midnight", calc("time from 22:00 to 06:30"))
    assertEquals("3 hours 45 minutes (3.75 hours)", calc("how long is it from 8:30am to 12:15pm"))
    assertEquals("8 hours", calc("from 9 am to 5 pm"))
  }

  @Test
  fun lengthsOfTimeAddUp() {
    assertEquals("4 hours 15 minutes (4.25 hours)", calc("2 hours 45 minutes + 1 hour 30 minutes"))
    assertEquals("3 hours 55 minutes (3.92 hours)", calc("2h 45m + 1h 30m - 20 min"))
    assertEquals("45 minutes", calc("1.5 hours - 45 minutes"))
  }

  @Test
  fun aClockTimePlusALength() {
    assertEquals("1:05 pm", calc("9:15 am plus 3 hours 50 minutes"))
    assertEquals("1:05 pm", calc("what time will it be 3 hours 50 minutes after 9:15 am"))
    assertEquals("01:30 the next day", calc("23:30 + 2 hours"))
    assertEquals("11:40 pm the day before", calc("12:10 am - 30 minutes"))
  }

  @Test
  fun plainNumbersAreNotClockTimes() {
    assertNull(WorkedOut.find("Can we meet between 9 and 5?"))
    assertEquals("8 hours 25 minutes (8.42 hours)", WorkedOut.find("How many hours between 9:15 am and 5:40 pm?")!!.result)
  }
}
