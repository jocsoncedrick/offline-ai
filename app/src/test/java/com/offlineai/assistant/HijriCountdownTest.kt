package com.offlineai.assistant

import com.offlineai.assistant.llm.Hijri
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HijriCountdownTest {
  private val today = LocalDate.of(2026, 12, 20)
  private val note = " (Umm al-Qura calendar; where months follow the moon sighting it can be a day off)"

  @Test
  fun daysUntilRamadanAndEid() {
    val ramadan = "50 days from today (2026-12-20) to 1 Ramadan 1448 AH, Monday 2027-02-08$note"
    assertEquals(ramadan, Hijri.evaluate("days until Ramadan", today))
    assertEquals(ramadan, Hijri.evaluate("how many days until 1 Ramadan 1448?", today))
    assertEquals(
      "79 days from today (2026-12-20) to 1 Shawwal 1448 AH, Tuesday 2027-03-09$note",
      Hijri.evaluate("days left until Eid al-Fitr", today),
    )
  }

  @Test
  fun aDayAlreadyPastThisYearMovesToNextYear() {
    // 1 Muharram 1448 was in June 2026, so the next one is in 1449.
    val answer = Hijri.evaluate("days until islamic new year", today)!!
    assertTrue(answer, answer.contains("1 Muharram 1449 AH"))
  }

  @Test
  fun unknownNamesAreLeftAlone() {
    assertNull(Hijri.evaluate("days until christmas", today))
  }
}
