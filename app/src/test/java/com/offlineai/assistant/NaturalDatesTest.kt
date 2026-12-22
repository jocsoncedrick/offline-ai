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
  fun otherTextIsLeftAlone() {
    assertEquals("Can 5 people come in May?", NaturalDates.toIso("Can 5 people come in May?", today))
    assertEquals("31 February 2027", NaturalDates.toIso("31 February 2027", today))
    assertEquals("I marched 20 km", NaturalDates.toIso("I marched 20 km", today))
  }
}
