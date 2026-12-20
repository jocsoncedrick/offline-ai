package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import org.junit.Assert.assertEquals
import org.junit.Test

class WorkingDaysTest {
  private val note = "Monday to Friday; public holidays are not taken off"

  @Test
  fun countsWorkingDaysBetweenTwoDates() {
    assertEquals("5 working days, counting both dates ($note)",
      Calculator.evaluate("working days between 2026-12-21 and 2026-12-25"))
    assertEquals("10 working days, counting both dates ($note)",
      Calculator.evaluate("business days from 2027-01-01 to 2026-12-20"))
  }

  @Test
  fun addsAndTakesAwayWorkingDays() {
    assertEquals("2026-12-28 (Monday; $note)", Calculator.evaluate("2026-12-24 + 2 working days"))
    assertEquals("2026-12-18 (Friday; $note)", Calculator.evaluate("2026-12-21 - 1 working day"))
  }

  @Test
  fun plainDateSumsAreUnchanged() {
    assertEquals("95 days", Calculator.evaluate("days between 2026-12-20 and 2027-03-25"))
    assertEquals("2027-03-20 (Saturday)", Calculator.evaluate("2026-12-20 + 90 days"))
  }
}
