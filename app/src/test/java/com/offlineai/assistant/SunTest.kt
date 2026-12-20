package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.Sun
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SunTest {
  // Sunday 20 December 2026, 17:30 in Dubai.
  private val now = Instant.parse("2026-12-20T13:30:00Z")
  private val dubai = ZoneId.of("Asia/Dubai")

  private fun ask(q: String) = Sun.evaluate(q, now, dubai)

  @Test
  fun sunriseAndSunsetInTheUae() {
    assertEquals(
      "Sunrise in Dubai on Sunday 20 Dec 2026: 06:59 (sunset 17:33, 10 h 34 min of daylight)",
      ask("sunrise in Dubai"),
    )
    assertEquals(
      "Sunset in Abu Dhabi on Monday 21 Dec 2026: 17:39 (sunrise 07:01, 10 h 37 min of daylight)",
      ask("When is sunset in Abu Dhabi tomorrow?"),
    )
    // With no city, the phone's own city.
    assertEquals(ask("sunset in dubai"), ask("sunset"))
  }

  @Test
  fun knownTimesElsewhere() {
    // Published times: London 04:43 and 21:21 on the longest day, New York 07:16 and 16:31
    // on the shortest, Sydney 05:40 and 20:05.
    assertEquals(
      "In London on Sunday 21 Jun 2026: sunrise 04:43, sunset 21:21 (16 h 38 min of daylight)",
      ask("sunrise and sunset in London on 2026-06-21"),
    )
    assertEquals(
      "Sunset in New York on Monday 21 Dec 2026: 16:31 (sunrise 07:16, 9 h 15 min of daylight)",
      ask("what time is sunset in new york on 2026-12-21?"),
    )
    assertTrue(ask("sunset in sydney on 2026-12-21")!!.contains(": 20:05 (sunrise 05:40"))
  }

  @Test
  fun qiblaDirection() {
    assertTrue(ask("qibla from Dubai")!!.startsWith("Qibla from Dubai: 258.2 degrees from true north"))
    assertTrue(ask("qibla direction in London")!!.startsWith("Qibla from London: 119 degrees"))
    assertTrue(ask("which way is qibla from new york?")!!.startsWith("Qibla from New York: 58.5 degrees"))
    assertTrue(ask("qibla in kuala lumpur")!!.contains("292.5 degrees"))
    assertTrue(ask("qibla from manila")!!.contains("(west-northwest)"))
    assertEquals(ask("qibla from dubai"), ask("qibla"))
    assertEquals("The Kaaba is in Mecca itself", ask("qibla in mecca"))
  }

  @Test
  fun notForUnknownPlacesOrOtherQuestions() {
    assertNull(ask("sunrise in Narnia"))
    assertNull(ask("12 + 3"))
    assertNull(Sun.evaluate("sunrise", now, ZoneId.of("America/Sao_Paulo")))
  }

  @Test
  fun calculatorAnswersThem() {
    assertTrue(Calculator.evaluate("qibla from London").startsWith("Qibla from London: 119 degrees"))
    assertTrue(Calculator.evaluate("sunrise in Dubai on 2026-12-20").contains(": 06:59 (sunset 17:33"))
  }
}
