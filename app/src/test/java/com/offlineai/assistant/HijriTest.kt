package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.Hijri
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HijriTest {
  private val note = " (Umm al-Qura calendar; where months follow the moon sighting it can be a day off)"
  private val today = LocalDate.of(2026, 12, 20)

  @Test
  fun gregorianToHijri() {
    assertEquals("11 Rajab 1448 AH, Sunday$note", Hijri.evaluate("today in hijri", today))
    assertEquals("11 Rajab 1448 AH, Sunday$note", Hijri.evaluate("What is the Hijri date today?", today))
    assertEquals("11 Rajab 1448 AH, Sunday$note", Hijri.evaluate("2026-12-20 to hijri", today))
    // A plain date is left to the date sums.
    assertNull(Hijri.evaluate("2026-12-20", today))
  }

  @Test
  fun hijriToGregorian() {
    assertEquals("2027-02-08, Monday$note", Hijri.evaluate("1 Ramadan 1448 to gregorian", today))
    assertEquals("2027-02-08, Monday$note", Hijri.evaluate("1 ramadhan 1448", today))
    assertEquals("2026-03-20, Friday$note", Hijri.evaluate("1447-10-01 hijri", today))
    assertNull(Hijri.evaluate("1 smarch 1448", today))
  }

  @Test
  fun calculatorAnswersHijriDatesAndStillDoesSums() {
    assertTrue(Calculator.evaluate("2026-12-20 to hijri").startsWith("11 Rajab 1448 AH"))
    assertEquals("2027-03-20 (Saturday)", Calculator.evaluate("2026-12-20 + 90 days"))
  }
}
