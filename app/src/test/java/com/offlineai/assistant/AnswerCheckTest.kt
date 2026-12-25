package com.offlineai.assistant

import com.offlineai.assistant.llm.AnswerCheck
import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Test

/** The answers here are ones the small model really gave, and other ways people write the same thing. */
class AnswerCheckTest {
  private fun agrees(result: String, vararg answers: String) =
    answers.forEach { assertEquals("$result | $it", false, AnswerCheck.differs(result, it)) }

  private fun differs(result: String, vararg answers: String) =
    answers.forEach { assertEquals("$result | $it", true, AnswerCheck.differs(result, it)) }

  @Test fun aWrongTimeIsNoticed() {
    val arrive = "7:24 pm"
    differs(arrive, "6:40 pm", "You arrive at 6:40 pm.", "You will get there at 7:24 am.", "ستصل الساعة ٦:٤٠ مساءً")
    agrees(arrive, "7:24 pm", "Around 7:24 PM", "You arrive at 19:24.", "7:24", "7:24 p.m.", "ستصل الساعة ٧:٢٤ مساءً", "In the evening.")
    agrees("1:00 pm (3 pm - 2 hours)", "Leave at 1 pm.", "Leave by 1:00 pm for your 3 pm flight.", "13:00")
    differs("1:00 pm (3 pm - 2 hours)", "Leave at 2 pm.")
    agrees("12:00 pm", "At noon.")
    differs("06:55 the next day by the clock where it left (the local time where it lands may differ)", "It lands at 5:55 am.")
  }

  @Test fun aTimeSomewhereElseIsTheSecondOne() {
    val london = "15:45 in Dubai is 11:45 in London (same day, GMT)"
    agrees(london, "It is 11:45 am in London.", "3:45 pm in Dubai is 11:45 in London.")
    differs(london, "When it is 3:45 pm in Dubai it is 12:45 pm in London.")
  }

  @Test fun everyTimeInAListCounts() {
    val doses = "9:00 am, 3:00 pm, 9:00 pm and 3:00 am, then 9:00 am again (every 6 hours, 4 times a day)"
    agrees(doses, "9 am, 3 pm, 9 pm and 3 am.")
    differs(doses, "9 am, 3 pm, 8 pm and 2 am.")
    val sun = "In London on Sunday 21 Jun 2026: sunrise 04:43, sunset 21:21 (16 h 38 min of daylight)"
    agrees(sun, "Sunrise is at 4:43 am and sunset at 9:21 pm.", "The sun sets at 9:21 pm.")
    differs(sun, "The sun sets at 9:41 pm.")
  }

  @Test fun aWrongLengthOfTimeIsNoticed() {
    val worked = "9 hours 25 minutes"
    agrees(worked, "You worked 9 hours and 25 minutes.", "9h 25m", "565 minutes", "9.42 hours", "٩ ساعات و٢٥ دقيقة", "nine hours and 25 minutes")
    differs(worked, "You worked 9 hours and 15 minutes.", "nine hours")
    agrees("1 hour 10 minutes (140 km at 120 km/h)", "An hour and 10 minutes.", "70 minutes", "ساعة و10 دقائق", "1.17 hours")
    differs("1 hour 10 minutes (140 km at 120 km/h)", "1 hour 20 minutes", "ساعة و20 دقيقة")
    agrees("265 minutes (4 hours 25 minutes)", "4 hours and 25 minutes", "265 minutes")
    agrees("10 weeks and 4 days (74 days)", "10 weeks and 4 days", "74 days")
    differs("10 weeks and 4 days (74 days)", "10 weeks and 6 days")
  }

  @Test fun aWrongDateOrDayIsNoticed() {
    val date = "2027-03-25 (Thursday)"
    agrees(date, "25 March 2027", "It is Thursday, March 25.", "2027-03-25", "25/03/2027", "الخميس ٢٥ مارس ٢٠٢٧", "90 days from 25 December is 25 March.")
    differs(date, "26 March 2027", "It is Friday, 25 March 2027.", "90 days from 25 December is 24 March.", "الجمعة ٢٥ مارس ٢٠٢٧")
    val day = "Wednesday 2030-03-20 (1181 days from today)"
    agrees(day, "Wednesday", "20 March 2030 is a Wednesday.", "يصادف يوم الأربعاء 20 مارس 2030.")
    differs(day, "20 March 2030 is a Thursday.", "يوم الخميس")
  }

  @Test fun figuresAfterTheirDescriptionAreChecked() {
    val gratuity = "Gratuity for 4 years 3 months on a basic salary of 9000.00 AED a month: 26775.00 AED (21 days a year)"
    agrees(gratuity, "Your gratuity is 26,775 AED on a basic salary of 9,000 AED.")
    differs(gratuity, "Your gratuity is 25,775 AED on a basic salary of 9,000 AED.")
    val saved = "10000.00 to start at 5% a year for 5 years, compounded monthly: 12833.59 (10000.00 paid in, 2833.59 interest)"
    agrees(saved, "10,000 grows to 12,833.59.", "About 12,834.")
    differs(saved, "10,000 grows to 12,762.82.")
    val fuel = "Fuel for 250 km at 8 L/100km: 20 litres, costing 59.00 at 2.95 per litre"
    agrees(fuel, "20 litres, costing 59 AED.")
    differs(fuel, "20 litres, costing 49 AED.")
    agrees("up 15% (from 9000 to 10350, 1350 more)", "A 15% raise.")
    differs("up 15% (from 9000 to 10350, 1350 more)", "A 13% raise.")
    agrees("London is 4 hours behind Dubai now", "London is four hours behind.", "4 hours")
    differs("London is 4 hours behind Dubai now", "London is 3 hours behind.")
  }

  @Test fun everyShareCounts() {
    val shares = "900 and 1500 (2400 in the ratio 3:5)"
    agrees(shares, "900 AED and 1,500 AED.")
    differs(shares, "900 AED and 1,600 AED.")
  }

  @Test fun amountsInWordsAreChecked() {
    val words = "Two thousand seven hundred fifty dirhams and twenty-five fils only"
    agrees(words, "Two thousand seven hundred and fifty dirhams and twenty five fils only.", "ألفان وسبعمئة وخمسون درهمًا")
    differs(words, "Two thousand five hundred seventy dirhams and twenty-five fils only.")
  }

  @Test fun otherWaysToWriteAFigureAreFine() {
    agrees("8.0467 km", "About 8 km.", "8.05 km", "8.0467 km")
    differs("8.0467 km", "About 8.5 km.", "9 km")
    agrees("3/4 (0.75)", "3/4 of an hour", "0.75", "three quarters")
    agrees("2 each, 2 left over (12 slices between 5)", "Each of the 5 gets two slices, with two left.", "Two each.")
    agrees("36 this year (2026), so 35 or 36 today, depending on whether the birthday has passed", "You are 35 or 36.", "36")
    agrees("5 ft 10.9 in (180 cm)", "5 ft 10.9 in", "5'11\"", "5 feet 11 inches", "5 feet and 10.9 inches")
    differs("5 ft 10.9 in (180 cm)", "5 feet 8 inches")
    agrees("5:12 per km (11.54 km/h)", "5:12 per km", "5 minutes 12 seconds per km")
    differs("5:12 per km (11.54 km/h)", "5.2 minutes per km, or 5:20")
    agrees("paying yearly is cheaper by 500 a year (250 a month is 3000 a year, against 2500)", "Yearly is cheaper.")
    agrees("Yes, 2028 is a leap year: February has 29 days and the year 366", "Yes, it is.")
    agrees("no change (both are 7)", "It stayed the same.")
  }

  @Test fun theHoursInAWorkingWeekAreChecked() {
    val sum = WorkedOut.find("I work 9 to 6 with a 1 hour lunch, 5 days a week, how many hours a week?")!!
    assertEquals(true, WorkedOut.differs(sum, "7 hours per day times 5 days a week equals 35 hours a week.\n\n35"))
    assertEquals(false, WorkedOut.differs(sum, "40 hours a week."))
    val drive = WorkedOut.find("If I leave Dubai at 6 pm and drive 140 km at 100 km/h, when do I arrive?")!!
    assertEquals(true, WorkedOut.differs(drive, "6:40 pm"))
    assertEquals(false, WorkedOut.differs(drive, "7:24 pm"))
  }
}
