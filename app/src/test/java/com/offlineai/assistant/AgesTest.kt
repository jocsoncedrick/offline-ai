package com.offlineai.assistant

import com.offlineai.assistant.llm.Ages
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgesTest {
  private val today = LocalDate.of(2026, 12, 20)

  @Test
  fun ageFromABirthDate() {
    assertEquals(
      "36 years, 7 months, 6 days today; next birthday in 145 days (Friday)",
      Ages.evaluate("age of someone born 1990-05-14", today),
    )
    assertEquals(
      "10 years on 2027-01-01; birthday that day",
      Ages.evaluate("how old is someone born on 2017-01-01 on 2027-01-01", today),
    )
  }

  @Test
  fun daysUntilAndSinceToday() {
    assertEquals(
      "50 days from today (2026-12-20) to Monday 2027-02-08 (7 weeks and 1 day)",
      Ages.evaluate("days until 2027-02-08", today),
    )
    assertEquals("5 days ago (2026-12-15 was a Tuesday)", Ages.evaluate("days until 2026-12-15", today))
    assertEquals(
      "353 days from 2026-01-01 to today (2026-12-20) (50 weeks and 3 days)",
      Ages.evaluate("days since 2026-01-01", today),
    )
  }

  @Test
  fun otherTextIsLeftAlone() {
    assertNull(Ages.evaluate("days between 2026-12-20 and 2027-03-25", today))
    assertNull(Ages.evaluate("2 + 2", today))
  }
}
