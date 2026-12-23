package com.offlineai.assistant

import com.offlineai.assistant.llm.Calculator
import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class StatsTest {
  private fun calc(s: String) = Calculator.evaluate(s)

  @Test
  fun averagesAndTotalsOfAList() {
    assertEquals("84.33 (253 ÷ 3 numbers)", calc("average of 85, 90 and 78"))
    assertEquals("16.5 (66 ÷ 4 numbers)", calc("Average of 12, 15, 18 and 21"))
    assertEquals("15 (45 ÷ 3 numbers)", calc("average of 12,15,18"))
    assertEquals("465.5 (3 numbers added)", calc("total of 120, 45.50 and 300"))
    assertEquals("3500 (2 numbers added)", calc("sum of 1,500 and 2,000"))
  }

  @Test
  fun rootsPowersAndRounding() {
    assertEquals("12", calc("square root of 144"))
    assertEquals("3", calc("cube root of 27"))
    assertEquals("1.41", calc("square root of 2"))
    assertEquals("225", calc("15 squared"))
    assertEquals("3.14", calc("round 3.14159 to 2 decimals"))
  }

  @Test
  fun raisesAndCutsInWords() {
    assertEquals("13200 (12000 + 10% = 1200 more)", calc("increase 12000 by 10%"))
    assertEquals("68 (80 - 15% = 12 less)", calc("reduce 80 by 15%"))
    assertEquals("13200 AED (12000 AED + 10% = 1200 AED more)", calc("12000 AED with a 10% raise"))
    assertEquals("down 20% (from 250 to 200, 50 less)", calc("By what percent did the price go from 250 to 200"))
  }

  @Test
  fun theseAreWorkedOutFromAQuestion() {
    assertNotNull(WorkedOut.find("What is the average of 85, 90 and 78?"))
    assertNotNull(WorkedOut.find("How much is my salary after a 10% raise on 12000?"))
  }

  @Test
  fun theWholeFromAPercentAndFractionsAsPercents() {
    assertEquals("150 (20% of 150 is 30)", calc("30 is 20% of what"))
    assertEquals("150 (20% of 150 is 30)", calc("20% of what is 30"))
    assertEquals("300 (15% of 300 is 45)", calc("if 15% is 45, what is the total"))
    assertEquals("75%", calc("3/4 as a percent"))
  }

  @Test
  fun howManyOfOneUnitInAnother() {
    assertEquals("210 minutes", calc("how many minutes in 3.5 hours"))
    assertEquals("42 days", calc("how many days are in 6 weeks"))
  }
}
