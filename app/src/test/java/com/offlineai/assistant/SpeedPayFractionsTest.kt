package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedPayFractionsTest {
  private fun worked(q: String) = WorkedOut.find(q)?.result

  @Test
  fun distanceSpeedAndTime() {
    assertEquals("1 hour 10 minutes (140 km at 120 km/h)", worked("how long does it take to drive 140 km at 120 km/h"))
    assertEquals("120 km/h (300 km in 2 hours 30 minutes)", worked("what speed do I need to cover 300 km in 2.5 hours"))
    assertEquals("240 km (3 hours at 80 km/h)", worked("how far can I drive in 3 hours at 80 km/h"))
    assertEquals("60 mph (150 miles in 2 hours 30 minutes)", worked("what is my average speed if I drove 150 miles in 2 hours 30 minutes"))
    assertNull(worked("I drove 140 km at 120 km/h and got a ticket what should I do"))
    assertNull(worked("how long can I drive at 120 km/h before the 80 km zone"))
  }

  @Test
  fun payFromAnHourlyRate() {
    assertEquals("7,920 AED (45 × 8 hours × 22 days)", worked("if I earn 45 AED an hour and work 8 hours a day for 22 days how much do I earn"))
    assertEquals("2,880 AED (18 × 160 hours)", worked("what is 18 AED per hour times 160 hours"))
    assertEquals("7,200 AED (45 × 8 hours × 5 days × 4 weeks)", worked("I earn 45 AED an hour, 8 hours a day, 5 days a week for 4 weeks"))
    assertEquals("96,000 AED a year (8,000 × 12 months)", worked("my salary is 8000 AED a month, how much a year"))
    assertNull(worked("my salary is 8000 AED a month and I pay 3000 rent, how much can I save in a year"))
    assertNull(worked("I earn 45 AED an hour for 160 hours and spend 500 on transport, how much is left"))
    // A percent is someone else's sum, not a yearly salary.
    assertNull(worked("what is 12% of 3500 per month for a year")?.takeIf { it.contains("a year (") })
  }

  @Test
  fun listsPowersAndFactorials() {
    assertEquals("5 (the middle of 5 numbers in order)", worked("what is the median of 4, 9, 2, 7, 5"))
    assertEquals("7 (9 − 2)", worked("what is the range of 4, 9, 2, 7, 5"))
    assertEquals("3 (comes up 3 times)", worked("what is the mode of 3, 5, 3, 8, 5, 3"))
    assertEquals("1024", worked("what is 2 to the power of 10"))
    assertEquals("3628800", worked("what is the factorial of 10"))
  }

  @Test
  fun fractionsStayExact() {
    assertEquals("7/12 (0.5833)", worked("what is 1/3 + 1/4"))
    assertEquals("1/2 (0.5)", worked("what is 3/4 x 2/3"))
    assertEquals("-1/4 (-0.25)", worked("what is 1/2 - 3/4"))
    assertEquals("2", worked("what is 7/4 + 1/4"))
    assertEquals("5/4 = 1 1/4 (1.25)", Calculator.evaluate("1/2 + 3/4"))
  }

  @Test
  fun partsOfAYear() {
    assertEquals("52 weeks and 1 day (52 weeks and 2 days in a leap year)", worked("how many weeks in a year"))
    assertEquals("365 days (366 in a leap year)", worked("how many days in a year"))
  }

  @Test
  fun theSameAskedInArabic() {
    assertEquals("1 hour 10 minutes (140 km at 120 km/h)", worked("كم يستغرق قطع 140 كم بسرعة 120 كم/س؟"))
    assertEquals("120 km/h (300 km in 2 hours 30 minutes)", worked("ما السرعة المطلوبة لقطع 300 كم في 2.5 ساعة؟"))
    assertEquals("52 weeks and 1 day (52 weeks and 2 days in a leap year)", worked("كم أسبوع في السنة؟"))
    assertEquals("5 (the middle of 5 numbers in order)", worked("ما هو الوسيط لـ 4 و 9 و 2 و 7 و 5؟"))
    assertEquals("7,920 AED (45 × 8 hours × 22 days)", worked("أكسب 45 درهم في الساعة 8 ساعات يوميا لمدة 22 يوم، كم أكسب؟"))
  }
}
