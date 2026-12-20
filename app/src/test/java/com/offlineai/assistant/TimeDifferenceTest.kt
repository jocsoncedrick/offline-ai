package com.offlineai.assistant

import com.offlineai.assistant.llm.Clocks
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeDifferenceTest {
  private val winter = Instant.parse("2026-12-20T13:30:00Z")
  private val summer = Instant.parse("2027-07-01T09:00:00Z")

  @Test
  fun hoursAheadOrBehind() {
    assertEquals("Manila is 4 hours ahead of Dubai now", Clocks.evaluate("time difference between Dubai and Manila", winter))
    assertEquals("London is 4 hours behind Dubai now", Clocks.evaluate("time difference between Dubai and London", winter))
    assertEquals("London is 3 hours behind Dubai now", Clocks.evaluate("what is the time difference between dubai and london?", summer))
  }

  @Test
  fun halfHoursAndTheSameTime() {
    assertEquals("India is 1 hour 30 minutes ahead of UAE now", Clocks.evaluate("time difference between UAE and India", winter))
    assertEquals("Abu Dhabi and Dubai have the same time now",
      Clocks.evaluate("time difference between Abu Dhabi and Dubai", winter))
  }
}
