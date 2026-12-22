package com.offlineai.assistant

import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomsAndTimesTest {
  private fun worked(q: String) = WorkedOut.find(q)?.result

  @Test
  fun roomSizes() {
    assertEquals("20 m² (4 m × 5 m), about 215 sq ft", worked("what is the area of a room 4 m by 5 m"))
    assertEquals("14.4 m² (4.5 m × 3.2 m), about 155 sq ft", worked("how many square metres is 4.5 x 3.2 m"))
    assertEquals("3 m³ (2 × 1.5 × 1 m), which holds 3,000 litres", worked("what is the volume of a box 2 m by 1.5 m by 1 m"))
    assertEquals(
      "56 tiles (20 m² ÷ 0.36 m² each), or about 62 with 10% extra for cuts",
      worked("how many tiles of 60 x 60 cm do I need for a 4 m by 5 m room"),
    )
    assertNull(worked("what TV should I get for a 3 x 4 m room"))
  }

  @Test
  fun weeksAndAges() {
    assertEquals("Week 11 of 2027 (weeks start on Monday, as in ISO 8601)", worked("what week number is 20 March 2027"))
    assertTrue(worked("what week number is it")!!.startsWith("Week "))
    assertEquals("40 in 2030 after the birthday, 39 before it", worked("how old will I be in 2030 if I was born in 1990"))
  }

  @Test
  fun timeUntilAClockTime() {
    assertTrue(worked("how many minutes until 5:30 pm")!!.contains("from now"))
    assertNull(worked("how long until 5"))
  }

  @Test
  fun roomsAndWeeksAskedInArabic() {
    assertEquals("20 m² (4 m × 5 m), about 215 sq ft", worked("ما هي مساحة غرفة 4 في 5 متر؟"))
    assertEquals(
      "56 tiles (20 m² ÷ 0.36 m² each), or about 62 with 10% extra for cuts",
      worked("كم بلاطة 60 في 60 سم لغرفة 4 في 5 متر؟"),
    )
    assertTrue(worked("ما هو رقم الأسبوع الحالي؟")!!.startsWith("Week "))
  }
}
