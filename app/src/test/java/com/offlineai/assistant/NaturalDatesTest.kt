package com.offlineai.assistant

import com.offlineai.assistant.llm.NaturalDates
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class NaturalDatesTest {
  private val today = LocalDate.of(2026, 12, 22)

  @Test
  fun datesInWordsBecomeIso() {
    assertEquals("until 2027-03-20", NaturalDates.toIso("until 20 March 2027", today))
    assertEquals("until 2027-03-20", NaturalDates.toIso("until March 20, 2027", today))
    assertEquals("on 2027-05-05", NaturalDates.toIso("on the 5th of May".replace("the ", ""), today))
    assertEquals("until 2027-03-20", NaturalDates.toIso("until Mar 20", today))
    assertEquals("on 2026-12-25", NaturalDates.toIso("on 25 Dec", today))
    assertEquals("حتى 2027-03-20", NaturalDates.toIso("حتى 20 مارس", today))
  }

  @Test
  fun aRangeWithNoYearsIsOneStretch() {
    assertEquals(
      "working days between 2026-12-21 and 2027-01-08",
      NaturalDates.toIso("working days between 21 December and 8 January", today),
    )
    assertEquals("between 2027-03-01 and 2027-03-15", NaturalDates.toIso("between 1 March and 15 March", today))
    assertEquals("from 2027-10-28 to 2028-01-03", NaturalDates.toIso("from Oct 28 to Jan 3", today))
    assertEquals("days until 2027-12-21", NaturalDates.toIso("days until 21 December", today))
  }

  @Test
  fun otherTextIsLeftAlone() {
    assertEquals("Can 5 people come in May?", NaturalDates.toIso("Can 5 people come in May?", today))
    assertEquals("31 February 2027", NaturalDates.toIso("31 February 2027", today))
    assertEquals("I marched 20 km", NaturalDates.toIso("I marched 20 km", today))
  }
}
