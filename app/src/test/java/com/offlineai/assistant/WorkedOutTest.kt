package com.offlineai.assistant

import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkedOutTest {
  private fun result(q: String): String = WorkedOut.find(q)?.result ?: error("nothing found in: $q")

  @Test
  fun everydayQuestionsAreWorkedOut() {
    assertTrue(result("How much is 350 AED plus VAT?").startsWith("367.50 AED"))
    assertTrue(result("Which is cheaper: 1.5 kg of rice for 12.50 or 5 kg for 39?").startsWith("Cheapest: 5 kg for 39"))
    assertTrue(result("What is my gratuity? Basic salary 9000 AED, I worked 4 years and 3 months.").contains("26775.00 AED"))
    assertTrue(
      result("Split a 480 AED dinner bill between 6 people with a 10% tip.").startsWith("88 AED each for 6")
    )
    assertTrue(
      result("What is the monthly payment on a 120000 AED car loan at 3.5% for 5 years?").startsWith("2183.01 AED a month")
    )
    assertTrue(
      result("How much will petrol cost for a 250 km drive? My car uses 8 litres per 100 km and petrol is 2.95 a litre.")
        .contains("costing 59.00")
    )
    assertEquals(
      "Two thousand seven hundred fifty dirhams and twenty-five fils only",
      result("Write 2750.25 AED in words for a cheque."),
    )
    assertEquals("391", result("what is 23*17?"))
    assertEquals("34.5", result("What's 15% of 230?"))
    assertEquals("65", result("What is 100 - 35?"))
    assertTrue(result("Convert 5 miles to km please").endsWith("km"))
    assertTrue(result("How old am I if I was born on 1990-05-14?").contains("years"))
    assertTrue(result("How old am I if I was born on 14 May 1990?").contains("years"))
    assertTrue(result("How many days until 20 March 2030?").contains("2030-03-20"))
    assertEquals("73 days", result("How many days between 1 January 2027 and 15 March 2027?"))
    // The way the model itself tends to write it.
    assertTrue(result("days until 2030-03-20 from today 2026-12-22").contains("2030-03-20"))
    assertTrue(result("What is 20% off 350 AED?").startsWith("280.00 AED"))
    assertTrue(result("350 AED with 25% off").startsWith("262.50 AED"))
  }

  @Test
  fun dayOfTheWeekIsWorkedOut() {
    assertTrue(result("What day of the week is 2030-03-20?").startsWith("Wednesday 2030-03-20"))
    assertTrue(result("Which day will 1 January 2031 be?").startsWith("Wednesday 2031-01-01"))
    assertTrue(result("what day was 1 January 2000").startsWith("Saturday 2000-01-01"))
    assertTrue(result("day of the week for 2030-12-25").startsWith("Wednesday 2030-12-25"))
    assertTrue(result("أي يوم يصادف 20 مارس 2030؟").startsWith("Wednesday 2030-03-20"))
    assertTrue(result("ما هو يوم 1 يناير 2031").startsWith("Wednesday 2031-01-01"))
  }

  @Test
  fun datesCountedFromTodayAreWorkedOut() {
    val today = java.time.LocalDate.now()
    assertTrue(result("What date is 90 days from today?").startsWith(today.plusDays(90).toString()))
    assertTrue(result("what was the date 30 days ago").startsWith(today.minusDays(30).toString()))
    assertTrue(result("When is 2 weeks after 10 January 2031?").startsWith("2031-01-24"))
    assertTrue(result("ما هو التاريخ بعد 90 يوم من اليوم؟").startsWith(today.plusDays(90).toString()))
    assertTrue(result("ما التاريخ قبل 30 يوما؟").startsWith(today.minusDays(30).toString()))
  }

  @Test
  fun anAgeFromTheBirthYearIsGiven() {
    val year = java.time.LocalDate.now().year
    assertTrue(result("How old is someone born in 1990?").startsWith("${year - 1990} this year"))
    assertTrue(result("how old will I be if I was born in 2000").startsWith("${year - 2000} this year"))
  }

  @Test
  fun timesAndIslamicDatesNeedNoNumbers() {
    assertTrue(result("What time is it in London?").contains("in London"))
    assertTrue(result("How many days until Ramadan?").contains("Ramadan"))
    assertTrue(result("What is today's date in Hijri?").contains("AH"))
    assertTrue(result("كم يوم باقي على رمضان؟").contains("Ramadan"))
    assertTrue(result("ما هو التاريخ الهجري اليوم؟").contains("AH"))
    assertEquals(null, WorkedOut.find("How many days until my visa expires?"))
    assertEquals(null, WorkedOut.find("What time is the meeting?"))
    assertEquals(null, WorkedOut.find("Tell me a joke"))
  }

  @Test
  fun aHeightInFeetAndInchesIsOneLength() {
    assertTrue(result("5 feet 8 inches in cm").startsWith("172.72 cm"))
    assertTrue(result("How tall is 5'8\" in cm?").startsWith("172.72 cm"))
    // Never only the end of an amount: "8 inches in cm" would be a wrong answer.
    assertNull(WorkedOut.find("What is 3 kg 200 g in pounds?")?.takeIf { it.expression.startsWith("200") })
  }

  @Test
  fun numbersThatAreNotSumsAreLeftAlone() {
    assertNull(WorkedOut.find("I have 3 kids and 2 cats, what should I cook tonight?"))
    assertNull(WorkedOut.find("Tell me about the 2022 World Cup final"))
    assertNull(WorkedOut.find("Call me at 050-123-4567"))
    assertNull(WorkedOut.find("Is 2024-2025 a leap year?"))
    assertNull(WorkedOut.find("Write a short poem about the sea"))
    assertNull(WorkedOut.find("Can 5 people come in May?"))
  }

  @Test
  fun theNoteAsksForTheExactResult() {
    val note = WorkedOut.note(WorkedOut.find("How much is 350 AED plus VAT?")!!)
    assertTrue(note.contains("367.50 AED"))
    assertTrue(note.contains("give that exact figure first"))
    val tip = WorkedOut.note(WorkedOut.find("What's 18% tip on 260 split between 4?")!!)
    assertTrue(tip.contains("the answer is 76.70 each for 4:"))
    assertTrue(WorkedOut.note(WorkedOut.find("A pizza costs 45 and I have 200, how many can I buy?")!!).contains("\"200 / 45\""))
    assertTrue(WorkedOut.note(WorkedOut.find("أي يوم يصادف 20 مارس 2030؟")!!).contains("answer in Arabic"))
    assertTrue(!note.contains("Arabic"))
  }

  @Test
  fun arabicQuestionsAreWorkedOutToo() {
    assertTrue(
      result("كم تكلفة البنزين لرحلة 300 كم إذا كانت السيارة تستهلك 7 لتر لكل 100 كم وسعر اللتر 2.85 درهم؟")
        .contains("costing 59.85")
    )
    assertTrue(result("كم سعر 350 درهم مع ضريبة القيمة المضافة؟").startsWith("367.50 AED"))
    assertEquals("34.5", result("كم ١٥% من ٢٣٠؟"))
    assertEquals("كم سعر 350 درهم مع ضريبة القيمة المضافة", WorkedOut.find("كم سعر 350 درهم مع ضريبة القيمة المضافة؟")!!.expression)
    assertTrue(result("كم القسط الشهري لقرض 120000 درهم بفائدة 3.5% لمدة 5 سنوات؟").startsWith("2183.01 AED a month"))
    assertTrue(result("كم مكافأة نهاية الخدمة؟ راتبي الأساسي 9000 درهم وعملت 4 سنوات و3 أشهر").contains("26775.00 AED"))
    assertTrue(result("كم يوم حتى 20 مارس 2030؟").contains("2030-03-20"))
    assertNull(WorkedOut.find("كم عمرك؟"))
    assertNull(WorkedOut.find("أريد السفر 300 كم غدا"))
  }

  @Test
  fun theNewSumsAreWorkedOutInArabicToo() {
    assertTrue(result("ما هو متوسط 85 و 90 و 78؟").startsWith("84.33"))
    assertTrue(result("كم مجموع 120 و 45.5 و 300؟").startsWith("465.5"))
    assertEquals("12", result("ما هو الجذر التربيعي لـ 144؟"))
    assertTrue(result("30 هي 20% من كم؟").startsWith("150"))
    assertTrue(result("كم ساعة من 9:15 صباحا إلى 5:40 مساء؟").startsWith("8 hours 25 minutes"))
    assertTrue(result("كم راتبي بعد زيادة 10% على 12000؟").startsWith("13200"))
    assertEquals("210 minutes", result("كم دقيقة في 3.5 ساعات؟"))
    assertTrue(result("خصم 20% على 350 درهم").startsWith("280.00 AED"))
    // A distance in metres is not an evening time.
    assertNull(WorkedOut.find("كم ساعة لمشي 100 م؟")?.takeIf { it.result.contains("pm") })
  }

  @Test
  fun howManyOfOneUnitInOneOfAnotherNeedsNoDigits() {
    assertEquals("86400 seconds", result("how many seconds in a day?"))
    assertTrue(result("How many grams in a pound?").startsWith("453.59"))
    assertNull(WorkedOut.find("how many people in a family"))
    assertNull(WorkedOut.find("how many miles in a kilogram"))
  }

  @Test
  fun leapYearsAndPercentsOfMoneyInArabic() {
    assertTrue(result("هل 2028 سنة كبيسة؟").startsWith("Yes, 2028"))
    assertEquals("29 days in February 2028", result("كم يوم في فبراير 2028؟"))
    assertEquals("187.50 AED", result("كم 15% من 1250 درهم؟"))
    assertEquals("100", result("ما هي 20% من 500؟"))
  }

  @Test
  fun anXBetweenNumbersMultiplies() {
    assertEquals("68", result("What is 7 x 8 + 12?"))
    assertEquals("68", result("What is 7 × 8 + 12?"))
    assertEquals("144", result("whats 12 x 12"))
    assertEquals("750.00 AED", result("How much is 3 x 250 AED?"))
    // Never the end of a sum on its own.
    assertNull(WorkedOut.find("What is 7 x 8 + 12?")?.takeIf { it.result == "20" })
  }

  @Test
  fun everydayWordingForTimesChangesAndSavings() {
    assertTrue(result("What time is it in London when it's 3pm in Dubai?").let { it.startsWith("15:00 in Dubai is 1") && it.contains(" in London") })
    assertTrue(result("If it's 9:30 am in Dubai, what time is it in Manila?").startsWith("09:30 in Dubai is 13:30 in Manila"))
    assertTrue(result("My rent went from 60000 to 66000, how much percent is that?").startsWith("up 10%"))
    assertTrue(result("The price went from 250 to 200, by what percent?").startsWith("down 20%"))
    assertTrue(result("If I save 1500 a month, how long until I have 20000?").startsWith("14 months"))
    assertNull(WorkedOut.find("I went from 80 kg to 75 kg"))
  }

  @Test
  fun millionsHalvesAndHowManyIs() {
    assertEquals("30000", result("What is 2.5% of 1.2 million?"))
    assertEquals("1500", result("My salary is 15k, what is 10% of 15k?"))
    assertEquals("187.5", result("What is half of 375?"))
    assertEquals("2500", result("What's double 1250?"))
    assertEquals("250", result("a quarter of 1000"))
    assertTrue(result("How many liters is 5 gallons?").startsWith("18.9271"))
    assertEquals("30000", result("كم 2% من 1.5 مليون؟"))
    assertNull(WorkedOut.find("The 50k run is on Saturday"))
  }

  @Test
  fun halvesTimesSavingsAndChangesInArabic() {
    assertEquals("187.5", result("كم نصف 375؟"))
    assertEquals("2500", result("كم ضعف 1250؟"))
    assertTrue(result("كم الساعة في لندن؟").contains("لندن"))
    assertTrue(result("كم الساعة في مانيلا عندما تكون 9:30 صباحا في دبي؟").startsWith("09:30 in دبي is 13:30 in مانيلا"))
    assertTrue(result("إذا وفرت 1500 درهم في الشهر، كم شهر حتى أجمع 20000؟").startsWith("14 months"))
    assertTrue(result("ارتفع الإيجار من 60000 إلى 66000، كم النسبة؟").startsWith("up 10%"))
  }

  @Test
  fun namedDaysBecomeDates() {
    val day = java.time.LocalDate.of(2026, 12, 22)
    assertEquals("how many days until 2026-12-25", WorkedOut.namedDays("how many days until Christmas", day))
    assertEquals("how many days until 2027-01-01", WorkedOut.namedDays("how many days until New Year", day))
    assertEquals("days until 2027-12-02", WorkedOut.namedDays("days until UAE National Day", day))
    assertEquals("How many days until 15 March?", WorkedOut.namedDays("How many days until my birthday on 15 March?", day))
    assertEquals("How many days until 2026-12-31?", WorkedOut.namedDays("How many days left in the year?", day))
    assertEquals(
      "How many working days between 2026-12-22 and 31 January?",
      WorkedOut.namedDays("How many working days until 31 January?", day),
    )
    assertEquals("what day is 2026-12-22?", WorkedOut.namedDays("What day is it today?", day))
    // Never calendar days for working days.
    assertTrue(result("How many working days until 31 January?").contains("working days"))
    assertEquals("86 Fahrenheit", result("Convert 30 degrees Celsius to Fahrenheit"))
  }

  @Test
  fun namedDaysInArabic() {
    assertTrue(result("كم يوم حتى رأس السنة؟").contains("-01-01"))
    assertTrue(result("كم يوم باقي على الكريسماس؟").contains("-12-25"))
    assertTrue(result("كم يوم عمل حتى 31 يناير؟").contains("working days"))
    assertTrue(result("ما هو تاريخ اليوم؟").endsWith("(today)"))
  }

  @Test
  fun everydayWordingsForHoursAveragesAndWordSigns() {
    assertEquals("6 hours 45 minutes (6.75 hours), running past midnight", WorkedOut.find("I sleep at 11:30 pm and wake up at 6:15 am, how long did I sleep?")?.result)
    assertEquals("55 minutes", WorkedOut.find("I left home at 7:10 am and arrived at 8:05 am, how long was the drive?")?.result)
    assertTrue(WorkedOut.find("My kids are 4, 7 and 10, what's their average age?")!!.result.startsWith("7 "))
    assertTrue(WorkedOut.find("What is the average age of 4, 7 and 10")!!.result.startsWith("7 "))
    assertTrue(WorkedOut.find("I paid 120, 80 and 45 for groceries this week, what's the total?")!!.result.startsWith("245"))
    assertEquals(null, WorkedOut.find("From 2019, 2020 and 2021 sales, what is the total revenue?"))
    assertTrue(WorkedOut.find("What is 1/3 plus 1/4?")!!.result.startsWith("7/12"))
    assertEquals("12.5", WorkedOut.find("What is 100 divided by 8?")?.result)
    assertEquals("175", WorkedOut.find("What is 250 minus 75?")?.result)
  }

  @Test
  fun everydayWordingsInArabic() {
    assertEquals("6 hours 45 minutes (6.75 hours), running past midnight", WorkedOut.find("أنام الساعة 11:30 مساء وأستيقظ الساعة 6:15 صباحا، كم ساعة أنام؟")?.result)
    assertEquals("8 hours 45 minutes (8.75 hours)", WorkedOut.find("أبدأ العمل الساعة 8:45 صباحا وأنتهي الساعة 5:30 مساء، كم ساعة أعمل؟")?.result)
    assertTrue(WorkedOut.find("أعمار أولادي 4 و 7 و 10، ما متوسط أعمارهم؟")!!.result.startsWith("7 "))
    assertEquals("12.5", WorkedOut.find("كم 100 مقسوم على 8؟")?.result)
    assertEquals("175", WorkedOut.find("كم 250 ناقص 75؟")?.result)
  }

  @Test
  fun weekdaysAndWeeksAheadBecomeDates() {
    val tue = java.time.LocalDate.of(2026, 12, 22)
    assertEquals("what day is 2026-12-25?", WorkedOut.namedDays("What date is next Friday?", tue))
    assertEquals("How many days until 2026-12-25?", WorkedOut.namedDays("How many days until Friday?", tue))
    assertEquals("what day is 2026-12-29?", WorkedOut.namedDays("What date is next Tuesday?", tue))
    assertEquals("what day is 2026-12-22?", WorkedOut.namedDays("What date is this Tuesday?", tue))
    assertEquals("21 days from today?", WorkedOut.namedDays("What date will it be in 3 weeks?", tue))
    assertEquals("what day is 2026-12-25?", WorkedOut.namedDays("What day is Christmas?", tue))
    // Not a question about dates: left as it is.
    assertEquals("My meeting is on Friday at 3 pm", WorkedOut.namedDays("My meeting is on Friday at 3 pm", tue))
    assertTrue(WorkedOut.find("ما تاريخ الجمعة القادمة؟")!!.result.startsWith("Friday"))
    assertTrue(WorkedOut.find("ما التاريخ بعد 3 أسابيع؟")!!.result.startsWith(java.time.LocalDate.now().plusDays(21).toString()))
  }

  @Test
  fun shoppingListsSplitsWithANounAndTrailingWords() {
    assertEquals("507", WorkedOut.find("I bought 3 shirts at 89 each and 2 pants at 120 each, what's the total?")?.result)
    assertEquals("72", WorkedOut.find("How much for 4 coffees at 18 AED each?")?.result)
    assertTrue(WorkedOut.find("Split 1250 rent between 3 people")!!.result.startsWith("416.67 each for 3"))
    assertEquals("356 F", WorkedOut.find("Convert 180 C to F for my oven")?.result)
    assertEquals(null, WorkedOut.find("I have 2 kids at school each day, how many trips?"))
    assertEquals("507", WorkedOut.find("اشتريت 3 قمصان بـ 89 درهم للواحد و 2 بنطلون بـ 120 درهم للواحد، كم المجموع؟")?.result)
    assertEquals("72", WorkedOut.find("كم سعر 4 قهوة بـ 18 درهم للواحد؟")?.result)
  }

  @Test
  fun percentWordingsAndOfIt() {
    // "45 of 180" alone was once read as 45 times 180.
    assertEquals(null, WorkedOut.find("3 of 5"))
    assertTrue(WorkedOut.find("What percent is 45 of 180?")!!.result.startsWith("25%"))
    assertTrue(WorkedOut.find("What % of 180 is 45?")!!.result.startsWith("25%"))
    assertTrue(WorkedOut.find("I scored 45 out of 60, what percentage is that?")!!.result.startsWith("75%"))
    assertTrue(WorkedOut.find("45 out of 60 as a percentage")!!.result.startsWith("75%"))
    assertEquals("750", WorkedOut.find("My salary is 15000, how much is 5% of it?")?.result)
    assertEquals("750", WorkedOut.find("My salary is 15,000 AED, what is 5% of that?")?.result)
    assertEquals("397.8", WorkedOut.find("What is 17% of 2340, rounded?")?.result)
    assertTrue(WorkedOut.find("كم نسبة 45 من 180؟")!!.result.startsWith("25%"))
    assertTrue(WorkedOut.find("حصلت على 45 من 60، كم النسبة المئوية؟")!!.result.startsWith("75%"))
    assertEquals("750", WorkedOut.find("راتبي 15000 درهم، كم 5% منه؟")?.result)
  }

  @Test
  fun weeksMonthsBetweenMixedTimesScreensAndDiscounts() {
    assertEquals("10 weeks and 4 days (74 days)", result("How many weeks between 2027-01-10 and 2027-03-25?"))
    assertEquals("7 months and 26 days (238 days)", result("How many months between 2026-12-20 and 2027-08-15?"))
    assertEquals("36 years, 7 months and 8 days (13371 days)", result("How many years between 1990-05-14 and 2026-12-22?"))
    // "1 day and 7 hours in hours" once kept only the last part and gave 7 hours.
    assertEquals("31 hours", result("1 day and 7 hours in hours"))
    assertEquals("53 hours", result("How many hours in 2 days and 5 hours?"))
    assertEquals("200 minutes", result("3 hours and 20 minutes in minutes"))
    // A time sum stays a time sum.
    assertTrue(result("2 hours 45 minutes + 1 hour 30 minutes").startsWith("4 hours 15 minutes"))
    assertEquals("139.7 cm", result("55 inch TV in cm"))
    assertTrue(result("240 minus 20% discount").startsWith("192.00"))
    assertTrue(result("399 with 25% off").startsWith("299.25"))
  }

  @Test
  fun tipSplitsWorkingDaysInAMonthWeekdaysDecimalsAndDollars() {
    // The tip was once dropped: 65 each instead of 76.70.
    assertTrue(result("What's 18% tip on 260 split between 4?").startsWith("76.70 each for 4"))
    assertTrue(result("How many working days in January 2027?").startsWith("21 working days in January 2027"))
    assertTrue(result("What day of the week was I born on 1992-07-15?").startsWith("Wednesday 1992-07-15"))
    assertTrue(result("What day was I born on July 15, 1992?").startsWith("Wednesday 1992-07-15"))
    assertEquals("0.375", result("What is 3/8 as a decimal?"))
    assertTrue(result("How much is 2500 USD in AED?").startsWith("9181.25 AED"))
    assertTrue(result("Convert 1000 AED to dollars").startsWith("272.29 USD"))
    // Floating currencies are left to the model.
    assertNull(WorkedOut.find("100 EUR to AED"))
  }

  @Test
  fun newWordingsInArabic() {
    assertTrue(result("كم أسبوع بين 2027-01-10 و 2027-03-25؟").startsWith("10 weeks and 4 days"))
    assertTrue(result("كم شهر بين 2026-12-20 و 2027-08-15؟").startsWith("7 months and 26 days"))
    assertEquals("53 hours", result("كم ساعة في يومين و5 ساعات؟"))
    assertTrue(result("كم دولار 1000 درهم؟").startsWith("272.29 USD"))
    assertTrue(result("كم درهم 2500 دولار؟").startsWith("9181.25 AED"))
    assertTrue(result("كم يوم عمل في يناير 2027؟").startsWith("21 working days"))
    assertTrue(result("بقشيش 15% على 380 مقسم على 5").startsWith("87.40 each for 5"))
    assertEquals("0.375", result("3/8 كرقم عشري"))
    assertEquals("139.7 cm", result("تلفزيون 55 بوصة كم سم؟"))
  }

  @Test
  fun perItemAffordDailyLeaveByAndNumberChecks() {
    assertEquals("150", result("I paid 450 for 3 tickets, how much per ticket?"))
    assertTrue(result("A pizza costs 45 and I have 200, how many can I buy?").startsWith("4, with 20 left over"))
    assertTrue(result("I have 500 and a ticket is 65, how many tickets can I get?").startsWith("7, with 45 left over"))
    assertEquals("49", result("I sleep 7 hours a night, how many hours a week?"))
    assertEquals("1095", result("I drink 3 coffees a day, how many a year?"))
    assertEquals("1:00 pm", result("My flight is at 3 pm, I need 2 hours at the airport, when do I leave?"))
    assertEquals("8:45 am", result("The meeting is at 9:30 am and it takes 45 minutes to drive, when should I leave?"))
    assertEquals("Yes, 97 is a prime number", result("Is 97 a prime number?"))
    assertTrue(result("Is 91 prime?").startsWith("No, 91 is not a prime number"))
    assertTrue(result("GCD of 48 and 180").startsWith("12"))
    assertTrue(result("LCM of 4 and 6").startsWith("12"))
    assertEquals("9 factors: 1, 2, 3, 4, 6, 9, 12, 18, 36", result("Factors of 36"))
    assertNull(WorkedOut.find("I have 3 kids aged 5, 8 and 12, what should I cook?"))
  }

  @Test
  fun perItemAffordDailyAndLeaveByInArabic() {
    assertEquals("150", result("دفعت 450 درهم على 3 تذاكر، كم سعر التذكرة؟"))
    assertTrue(result("معي 200 درهم وسعر البيتزا 45، كم بيتزا أستطيع أن أشتري؟").startsWith("4, with 20 left over"))
    assertEquals("49", result("أنام 7 ساعات في الليلة، كم ساعة في الأسبوع؟"))
    assertEquals("1:00 pm", result("رحلتي الساعة 3 مساء وأحتاج ساعتين في المطار، متى أخرج؟"))
    assertEquals("8:45 am", result("موعدي الساعة 9:30 صباحا ويستغرق الطريق 45 دقيقة، متى أغادر؟"))
  }

  @Test
  fun percentWordReverseVatVerbsShapesAndSpeed() {
    // "7 percent of 1,250,000" was once answered "0%".
    assertEquals("87500", result("What's 7 percent of 1,250,000?"))
    // "Reverse VAT on 1050" was once the VAT added on top (52.50).
    assertTrue(result("Reverse VAT on 1050").startsWith("1000 before VAT"))
    assertTrue(result("1050 minus VAT").startsWith("1000 before VAT"))
    assertEquals("170", result("Subtract 30 from 200"))
    assertEquals("245", result("What is 15 squared plus 20?"))
    assertTrue(result("Divide 1000 by 7").startsWith("142.857"))
    assertTrue(result("Area of a circle with radius 5").startsWith("78.539"))
    assertTrue(result("Circumference of a circle with diameter 10").startsWith("31.415"))
    assertEquals("28", result("Perimeter of a 10 by 4 rectangle"))
    assertTrue(result("Speed if I drove 300 km in 2.5 hours").startsWith("120 km/h"))
    assertTrue(result("What was my average speed for 300 km in 2.5 hours?").startsWith("120 km/h"))
    assertTrue(result("How many days old am I if I was born on 1995-03-10?").contains("days from 1995-03-10 to today"))
  }

  @Test
  fun moneyAndEverydayWordings() {
    // The discount was once dropped: 157.50 instead of 126.
    assertTrue(result("How much is 20% off 150 plus VAT?").startsWith("126"))
    assertEquals("42000", result("I earn 12000 a month and spend 8500, how much do I save a year?"))
    assertTrue(result("My car does 12 km per liter and petrol is 2.85, how much for 300 km?").contains("71.25"))
    assertEquals("14", result("I need 2 eggs per cake, how many eggs for 7 cakes?"))
    assertEquals("2", result("If 3 workers take 6 days, how long for 9 workers?"))
    assertTrue(result("Bought a phone for 3200 and sold it for 2700, what's the loss percent?").startsWith("down 15.63%"))
    assertTrue(result("A shirt was 150, now 120, what's the discount?").startsWith("down 20%"))
    assertEquals("240000", result("I walk 8000 steps a day, how many in a month?"))
    assertEquals("4000", result("Salary 9500, rent 4000, food 1500, what's left?"))
  }

  @Test
  fun decimalsPercentsDailyTotalsAndWorkingDaysWithNoYear() {
    assertTrue(result("0.15 as a percent").startsWith("15%"))
    assertEquals("0.15", result("what is 15% as a decimal"))
    assertEquals("60", result("I drink 2 liters a day for 30 days, how much in total"))
    assertEquals("2250", result("The hotel is 450 per night for 5 nights, total?"))
    // A day and a week don't multiply: that is left to the model.
    assertEquals(null, WorkedOut.find("450 a day for 3 weeks"))
    assertTrue(result("how many working days in February").contains("working days in February"))
    assertTrue(result("working days in mar").contains("working days in March"))
  }

  @Test
  fun decimalsPercentsAndDailyTotalsInArabic() {
    assertEquals("60", result("أشرب 2 لتر يوميا لمدة 30 يوم، كم المجموع؟"))
    assertEquals("2250", result("الفندق 450 درهم في الليلة لمدة 5 ليال، كم المجموع؟"))
    assertTrue(result("كم 0.15 كنسبة مئوية؟").startsWith("15%"))
  }

  @Test
  fun decimalsAsFractions() {
    assertEquals("5/8 (0.625)", result("convert 0.625 to a fraction"))
    assertEquals("3/2 = 1 1/2 (1.5)", result("1.5 as a fraction"))
    assertEquals("1/5 (0.2)", result("0.2 ككسر"))
  }

  @Test
  fun aLengthOfTimeTimesACount() {
    assertEquals("45 minutes", result("Each task takes 15 minutes, how long for 3 tasks?"))
    assertEquals("4 hours 30 minutes (4.5 hours)", result("6 lessons of 45 minutes each, how many hours in total?"))
    assertEquals("6 hours", result("A meeting lasts 1.5 hours, how much time for 4 meetings?"))
    assertEquals("1 hour 40 minutes (1.67 hours)", result("It takes 20 minutes per load and I have 5 loads, how long altogether?"))
    assertEquals("45 minutes", result("كل مهمة تستغرق 15 دقيقة، كم من الوقت لـ 3 مهام؟"))
    assertEquals("6 hours 40 minutes (6.67 hours)", result("كل حلقة مدتها 50 دقيقة، كم أحتاج من الوقت لـ 8 حلقات؟"))
  }

  @Test
  fun overweightLuggage() {
    assertEquals("4", result("My bag is 27 kg and the limit is 23 kg, how much over am I?"))
    assertEquals("60", result("My suitcase weighs 31 kg, the allowance is 30 kg and excess is 60 AED per kg, how much will I pay?"))
    assertEquals("3.5", result("The baggage limit is 23 kg and my bag is 26.5 kg, how much extra?"))
    assertEquals(null, WorkedOut.find("My bag is 20 kg and the limit is 23 kg, how much over?"))
    assertEquals("4", result("وزن شنطتي 27 كيلو والحد المسموح 23 كيلو، كم الزيادة؟"))
    assertEquals("60", result("حقيبتي 31 كيلو والمسموح 30 كيلو والزيادة 60 درهم لكل كيلو، كم أدفع؟"))
  }

  @Test
  fun recipesFuelStorageAndNamedPercents() {
    assertEquals("450", result("A recipe for 4 people needs 300 g of rice, how much for 6 people?"))
    assertEquals("375", result("The cake for 8 servings uses 250 g sugar, how much for 12 servings?"))
    assertEquals("28", result("The car uses 8 litres per 100 km, how much fuel for 350 km?"))
    assertEquals("27.3", result("My car does 6.5 l/100 km, how many litres for a 420 km trip?"))
    assertEquals("81", result("My phone has 128 GB and 47 GB is used, how much is free?"))
    assertEquals(null, WorkedOut.find("I have 1 TB and 380 GB used, how much is left?"))
    assertTrue(result("My salary is 12000 AED and rent is 4500, what percent of my salary is rent?").startsWith("37.5%"))
    assertTrue(result("My budget is 3000 and food is 900, what percentage of my budget goes on food?").startsWith("30%"))
  }

  @Test
  fun changesTotalsOriginalPricesRatesAndExchange() {
    assertEquals("120000", result("I pay 2500 AED a month for my car loan for 4 years, how much in total?"))
    assertTrue(result("My electricity bill went from 420 to 510, what is the percentage increase?").startsWith("up 21.43%"))
    assertTrue(result("My weight dropped from 92 kg to 84 kg, what percentage decrease?").startsWith("down 8.7%"))
    assertEquals("1500", result("The price is 1200 after 20% discount, what was the original price?"))
    assertEquals("400", result("I paid 340 after a 15% discount, what was the full price?"))
    assertEquals("35", result("If 3 kg of apples cost 21 AED, how much do 5 kg cost?"))
    assertEquals("31.5", result("2 litres cost 9 AED, how much for 7 litres?"))
    assertEquals("40", result("I need to read 320 pages in 8 days, how many pages a day?"))
    assertEquals("917.5", result("1 USD is 3.67 AED, how much is 250 USD?"))
    assertEquals("2460", result("If 1 euro is 4.1 AED how much is 600 euro?"))
  }

  @Test
  fun recipesRatesAndKiloPricesInArabic() {
    assertEquals("450", result("وصفة لـ 4 أشخاص تحتاج 300 غرام أرز، كم أحتاج لـ 6 أشخاص؟"))
    assertEquals("917.5", result("الدولار الواحد = 3.67 درهم، كم 250 دولار؟"))
    assertEquals("2460", result("اليورو يساوي 4.1 درهم، كم 600 يورو؟"))
    assertEquals("35", result("3 كيلو تفاح بـ 21 درهم، كم سعر 5 كيلو؟"))
    assertTrue(result("كم دولار في 500 درهم").startsWith("136.15 USD"))
  }

  @Test
  fun aDailyHabitWithAPriceInstalmentsGroupsMeetingsAndBattery() {
    assertEquals("1080", result("I drink 3 coffees a day at 12 AED each, how much a month?"))
    assertEquals("49", result("I sleep 7 hours a night, how many hours a week?"))
    assertEquals("583.17", result("The TV is 3499 AED, if I pay in 6 instalments how much each month?"))
    assertEquals("246.58", result("My rent is 7500 a month, how much is that per day?"))
    assertTrue(result("There are 28 students and 4 groups, how many in each group?").startsWith("7"))
    assertTrue(result("I have 3 meetings of 45 minutes and 2 of 30 minutes, how long in total?").startsWith("3 hours 15 minutes"))
    assertTrue(result("My battery is at 35% and drops 10% an hour, how long until it is empty?").startsWith("3 hours 30 minutes"))
    assertEquals("2032", result("I was born in 1992, when do I turn 40?"))
    assertEquals("3499 / 6 = 583.17", shown("The TV is 3499 AED, if I pay in 6 instalments how much each month?"))
  }

  @Test
  fun downPaymentsSpeedScoresWeeklyTotalsAndDaysFromToday() {
    assertEquals("17000", result("A car costs 85000 and I pay 20% down, how much is the down payment?"))
    assertTrue(result("If a train goes 300 km in 2.5 hours, what's its speed?").startsWith("120 km/h"))
    assertTrue(result("I got 42 out of 50 in the test, what is my score in percent?").startsWith("84%"))
    assertEquals("2600", result("If I save 50 AED a week, how much in a year?"))
    assertTrue(result("The shirt was 150 now it's 105, what's the discount?").contains("30%"))
    assertTrue(WorkedOut.find("How many days between today and 15 February?")!!.expression.lowercase().startsWith("how many days until"))
  }

  @Test
  fun instalmentsHabitsRentSavingDownPaymentAndSpeedInArabic() {
    assertEquals("583.17", result("سعر التلفزيون 3499 درهم، إذا دفعت على 6 أقساط كم القسط الشهري؟"))
    assertEquals("1080", result("أشرب 3 قهوة في اليوم بسعر 12 درهم، كم في الشهر؟"))
    assertEquals("246.58", result("إيجاري 7500 في الشهر، كم في اليوم؟"))
    assertEquals("2600", result("أوفر 50 درهم في الأسبوع، كم في السنة؟"))
    assertEquals("17000", result("سعر السيارة 85000 والدفعة الأولى 20%، كم الدفعة الأولى؟"))
    assertTrue(result("قطار يقطع 300 كيلو في 2.5 ساعة، كم سرعته؟").startsWith("120 km/h"))
  }

  private fun shown(q: String): String = WorkedOut.shown(WorkedOut.find(q) ?: error("nothing found in: $q"))

  @Test
  fun theLineUnderTheAnswerIsTidy() {
    assertEquals("625/1000 = 5/8 (0.625)", shown("convert 0.625 to a fraction"))
    assertEquals("45 minutes", shown("Each task takes 15 minutes, how long for 3 tasks?"))
    assertEquals("200 / 45 = 4, with 20 left over (4 × 45 = 180)", shown("I have 200 AED, tickets are 45 each, how many can I buy?"))
    // A whole question in Arabic shows only the result.
    assertEquals("4", shown("وزن شنطتي 27 كيلو والحد المسموح 23 كيلو، كم الزيادة؟"))
  }

  @Test
  fun timesEveryFewHoursAndScreenSizes() {
    assertEquals(
      "7:00 am, 3:00 pm and 11:00 pm, then 7:00 am again (every 8 hours, 3 times a day)",
      result("I need to take a pill every 8 hours starting at 7 am, what times?"),
    )
    assertTrue(result("From 8 am every 5 hours").startsWith("8:00 am, 1:00 pm, 6:00 pm, 11:00 pm and 4:00 am"))
    assertTrue(result("Every 6 hours from 22:00").startsWith("22:00, 04:00, 10:00 and 16:00"))
    assertTrue(result("How wide is a 55 inch TV?").startsWith("121.8 cm wide and 68.5 cm high"))
    assertTrue(result("What size is a 43 inch monitor?").startsWith("95.2 cm wide"))
    // A screen size in cm is still the diagonal, and a TV that is only mentioned is left alone.
    assertEquals("139.7 cm", result("55 inch TV in cm"))
    assertEquals(null, WorkedOut.find("I bought a 75 inch TV for 4500"))
    assertTrue(result("كم عرض تلفزيون 55 بوصة؟").startsWith("121.8 cm wide"))
    assertTrue(result("آخذ الدواء كل 8 ساعات من الساعة 7 صباحاً، ما هي الأوقات؟").startsWith("7:00 am, 3:00 pm and 11:00 pm"))
  }

  @Test
  fun landingTimesPricesPerUnitAndDownloads() {
    val landing = result("A flight leaves at 2:45 pm and takes 7 hours 20 minutes, what time does it land?")
    assertTrue(landing.startsWith("10:05 pm by the clock where it left"))
    assertEquals("11:50 pm", result("The movie starts at 9:15 pm and is 2 hours 35 minutes long, when does it finish?"))
    assertEquals("171", result("Electricity costs 0.38 per kWh, how much for 450 kWh?"))
    assertEquals("24", result("Parking is 4 AED an hour, how much for 6 hours?"))
    assertEquals("2600", result("The hotel is 650 a night, what's the cost of 4 nights?"))
    assertTrue(result("How long to download 4 GB at 50 Mbps?").startsWith("10 minutes 40 seconds"))
    // MB/s is megabytes a second; Mb/s is megabits.
    assertTrue(result("How long will it take to download a 700 MB file at 10 MB/s?").startsWith("1 minute 10 seconds"))
    assertTrue(result("How long to download 2 GB at 20 Mb/s?").startsWith("13 minutes 20 seconds"))
    assertTrue(result("الرحلة تقلع الساعة 2:45 مساءً وتستغرق 7 ساعات و20 دقيقة، متى تصل؟").startsWith("10:05 pm by the clock where it left"))
    assertEquals("2600", result("الفندق 650 درهم لليلة، كم تكلفة 4 ليالي؟"))
    assertTrue(result("كم يستغرق تنزيل 4 جيجا بسرعة 50 ميجابت؟").startsWith("10 minutes 40 seconds"))
  }

  @Test
  fun sharesDifferencesPackPricesAndPercentOnTop() {
    assertTrue(result("What's 1500 minus 18%?").startsWith("1230"))
    assertTrue(result("Add 15% to 800").startsWith("920"))
    assertTrue(result("What's the difference between 4500 and 3875?").startsWith("625"))
    assertTrue(result("If 3 people share 1250 AED rent equally, how much each?").startsWith("416.67 each for 3"))
    assertTrue(result("Water bill 180 split between 3 flatmates").startsWith("60 each for 3"))
    assertTrue(result("A pack of 24 bottles costs 18 AED, what is the price per bottle?").startsWith("0.75"))
    assertTrue(result("How much is 12 months of a 49 AED subscription?").startsWith("588"))
    assertTrue(result("I pay 39 a month for my gym, how much over 2 years?").startsWith("936"))
    assertTrue(result("What's 18% tip on 260 split between 4?").startsWith("76.70 each for 4"))
  }

  @Test
  fun percentagePointsPerItemTotalsAndPricesForAWholeKilo() {
    assertEquals("5 percentage points (from 20% to 25%)", result("What's the difference between 20% and 25%?"))
    assertTrue(result("3.5 m of fabric at 22 per metre, how much?").startsWith("77"))
    assertEquals("24 a kg (6 for 250 g)", result("How much is 1 kg of mangoes if 250 g costs 6 AED?"))
    assertTrue(result("I need 2.5 litres of paint per room and have 4 rooms, how many litres?").startsWith("10"))
  }

  @Test
  fun sharesAndPercentsInArabic() {
    assertTrue(result("كم 1500 ناقص 18%؟").startsWith("1230"))
    assertTrue(result("أضف 15% إلى 800").startsWith("920"))
    assertTrue(result("ما الفرق بين 4500 و 3875؟").startsWith("625"))
    assertTrue(result("ما الفرق بين 20% و 25%؟").startsWith("5 percentage points"))
    assertTrue(result("كم سعر الكيلو إذا كان 250 غرام بـ 6 دراهم؟").startsWith("24 a kg"))
    assertTrue(result("3 أشخاص يتقاسمون إيجار 1250 درهم، كم على كل واحد؟").startsWith("416.67 each for 3"))
    assertTrue(result("كم سعر الكيلو إذا كان 250 غرام بـ 6 دراهم؟").startsWith("24"))
    assertTrue(result("اشتراك 49 درهم لمدة 12 شهر، كم المجموع؟").startsWith("588"))
  }

  @Test
  fun discountsOnItemsMixedUnitPricesAndTimeLeft() {
    assertTrue(result("I bought 4 shirts at 79 each and got 10% off, total?").startsWith("284.4"))
    assertTrue(result("3 shirts at 89 each and 2 pants at 120 each with 15% discount, what's the total?").startsWith("430.95"))
    assertTrue(result("5 notebooks at 12 each plus VAT, total?").startsWith("63"))
    assertTrue(result("How much is 2 kg of rice at 8.50 per kg plus 3 litres of milk at 6 per litre?").startsWith("35"))
    assertTrue(result("My phone battery lasts 14 hours, I've used 5 hours 20 minutes, how long left?").startsWith("8 hours 40 minutes"))
    assertTrue(result("The movie is 2 hours 15 minutes and I've watched 50 minutes, how much is left?").startsWith("1 hour 25 minutes"))
  }

  @Test
  fun feesItemsWithoutEachArrivingEarlyCansAndCheques() {
    assertTrue(result("Car rental is 150 a day for 5 days plus 200 insurance, total?").startsWith("950"))
    assertTrue(result("Hotel is 420 a night for 3 nights plus 50 cleaning fee, how much?").startsWith("1310"))
    assertTrue(result("How much is 3 coffees at 18 and 2 cakes at 22?").startsWith("98"))
    assertEquals("11:45 pm the day before", result("My flight is at 2:45 am, I need to be there 3 hours early, when should I arrive?"))
    assertTrue(result("How many 330 ml cans make 2 litres?").startsWith("7"))
    assertTrue(result("A 2 bedroom flat costs 95000 a year paid in 4 cheques, how much is each cheque?").startsWith("23750"))
  }

  @Test
  fun answersThatLeaveOutTheWorkedOutFigureAreNoticed() {
    val kilo = WorkedOut.find("How much is 1 kg of mangoes if 250 g costs 6 AED?")!!
    assertTrue(WorkedOut.differs(kilo, "The calculate tool says: (250 / 1000) * 6 = 1.56 a kg"))
    assertTrue(!WorkedOut.differs(kilo, "1 kg of mangoes costs 24 AED."))
    assertTrue(!WorkedOut.differs(kilo, "1 kg of mangoes costs 24.00 AED."))
    val pack = WorkedOut.find("A pack of 24 bottles costs 18 AED, what is the price per bottle?")!!
    assertTrue(WorkedOut.differs(pack, "3 * 4 = 12.0 AED per bottle"))
    assertTrue(WorkedOut.differs(pack, "Each bottle is about 1 AED."))
    assertTrue(!WorkedOut.differs(pack, "Each bottle costs 0.75 AED."))
    val minus = WorkedOut.find("What is 1500 minus 18%?")!!
    assertTrue(!WorkedOut.differs(minus, "1500 minus 18% is 1,230."))
    assertTrue(WorkedOut.differs(minus, "1500 minus 18% is 1,482."))
    // Arabic digits count too.
    assertTrue(!WorkedOut.differs(minus, "الناتج ١٢٣٠"))
    // Nothing to compare with: an empty answer, or a time of day.
    assertTrue(!WorkedOut.differs(minus, ""))
  }

  @Test
  fun taxiFaresValueLostBatteryHourlyPaySharesAndSalaryPercents() {
    fun r(q: String) = WorkedOut.find(q)!!.result
    assertEquals("51.6", r("A taxi costs 12 AED plus 2.2 per km, how much for 18 km?"))
    assertTrue(r("If a car loses 15% of its value each year, what is a 90000 AED car worth after 3 years?").startsWith("55271.25"))
    assertTrue(r("My phone battery drops 12% an hour, how long will 80% last?").startsWith("6 hours 40 minutes"))
    assertEquals("378", r("What is 15% of 2400 plus 5% VAT?"))
    assertEquals("1687.5", r("I earn 45 AED an hour, how much for 37.5 hours a week?"))
    assertTrue(r("I paid 180 for 4 people, one person owes how much?").startsWith("45 each"))
    assertTrue(r("If my salary is 12000 and rent is 4500, what percent goes on rent?").startsWith("37.5%"))
    assertEquals("51.6", r("التاكسي 12 درهم زائد 2.2 درهم لكل كم، كم التكلفة لمسافة 18 كم؟"))
    assertTrue(r("سيارة تفقد 15% من قيمتها كل سنة، كم قيمة سيارة بـ 90000 درهم بعد 3 سنوات؟").startsWith("55271.25"))
    assertTrue(r("راتبي 12000 والإيجار 4500، كم نسبة الإيجار من الراتب؟").startsWith("37.5%"))
    assertTrue(r("دفعت 180 درهم عن 4 أشخاص، كم على كل شخص؟").startsWith("45"))
    // Savings that grow are still savings.
    assertTrue(r("50000 saved at 6% for 10 years, how much will it be worth?").contains("89542.38"))
  }

  @Test
  fun coffeesLunchBreaksFlightsRecipesTermsDiscountsLoansAndRaises() {
    fun r(q: String) = WorkedOut.find(q)!!.result
    assertEquals("1350", r("I drink 3 cups of coffee a day at 15 AED each, how much a month?"))
    assertEquals("13:35", r("I have 45 minutes for lunch starting at 12:50, when do I need to be back?"))
    assertTrue(r("A flight is 7 hours 40 minutes and leaves at 23:15, what time does it land?").startsWith("06:55 the next day"))
    assertEquals("1500", r("A recipe for 4 needs 600 g rice, how much for 10 people?"))
    assertEquals("5400", r("I pay 1800 AED school fees per term, 3 terms a year, how much a year?"))
    assertEquals("787.5", r("What is 30% off 1250 AED, and then another 10% off?"))
    assertEquals("40", r("I paid 480 AED for 12 months of Netflix, how much a month?"))
    assertEquals("1555.56", r("A loan of 50000 at 4% flat for 3 years, what is the monthly payment?"))
    assertEquals("25", r("If a car does 14 km per litre, how many litres for 350 km?"))
    assertTrue(r("What is 18% tip on a 320 AED bill split between 4?").startsWith("94.40 each"))
    assertTrue(r("My salary went from 9000 to 10350, what percent raise is that?").startsWith("up 15%"))
    // The same in Arabic.
    assertEquals("1350", r("أشرب 3 أكواب قهوة في اليوم بسعر 15 درهم، كم في الشهر؟"))
    assertEquals("13:35", r("عندي 45 دقيقة للغداء تبدأ الساعة 12:50، متى أرجع؟"))
    assertEquals("5400", r("أدفع 1800 درهم رسوم مدرسة لكل فصل، 3 فصول في السنة، كم في السنة؟"))
    assertEquals("787.5", r("خصم 30% على 1250 درهم ثم خصم إضافي 10%، كم السعر؟"))
    assertEquals("40", r("دفعت 480 درهم مقابل 12 شهر نتفليكس، كم في الشهر؟"))
    assertEquals("1555.56", r("قرض 50000 بفائدة ثابتة 4% لمدة 3 سنوات، كم القسط الشهري؟"))
    assertEquals("25", r("سيارة تمشي 14 كم لكل لتر، كم لتر أحتاج لـ 350 كم؟"))
    assertTrue(r("الفاتورة 320 درهم مع بقشيش 18% مقسمة على 4، كم على كل شخص؟").startsWith("94.40 each"))
    assertEquals("17:30", r("If I start work at 8:30 and work 9 hours, when do I finish?"))
    assertEquals("1307.78", r("My bill is 1,245.50 AED, how much with 5% VAT?"))
    assertEquals("50000", r("My car service is every 10000 km and I'm at 43500, when is the next one?"))
    assertEquals("34.5", r("I bought 3 kg apples at 7.5 AED a kg and 2 kg bananas at 6 AED a kg, total?"))
    assertEquals((34 + 2040 - java.time.LocalDate.now().year).toString(), r("I am 34, how old will I be in 2040?"))
    // An allowance in kg is not a second item: only the extra kg is charged.
    assertEquals("60", r("My suitcase weighs 31 kg, the allowance is 30 kg and excess is 60 AED per kg, how much do I pay?"))
    assertEquals("2", r("If a pizza has 8 slices and 3 people eat 2 each, how many are left?"))
    assertEquals("10800", r("I have 2 kids and spend 450 AED each a month on school transport, how much a year?"))
    assertEquals("2500", r("How much do I need to save each month to have 60000 in 2 years?"))
    assertEquals("0.5", r("I want to lose 6 kg in 12 weeks, how much per week?"))
    assertEquals("0.4", r("My electricity bill was 680 AED for 1700 kWh, what is the price per kWh?"))
    assertEquals("195", r("If I work 5 days a week, 9 hours a day, how many hours a month?"))
    assertEquals("8.33", r("I have 15000 AED and spend 1800 a month, how many months will it last?"))
    assertEquals("69457.5", r("If my rent goes up 5% each year from 60000, what will it be in 3 years?"))
    assertEquals("378", r("What is 15% of 2400 plus 5% VAT?"))
    assertEquals("9000", r("My salary is 18000, I spend 30% on rent and 20% on food, how much is left?"))
    assertTrue(r("A shirt was 199 and is now 149, what percent off is that?").startsWith("down 25.13%"))
    assertEquals("130.95", r("If I fill 45 litres at 2.91 AED, how much is it?"))
    assertEquals("36000", r("How much is a 3% commission on a 1.2 million sale?"))
    assertEquals("4", r("I need 2 litres of water a day, how many 500 ml bottles is that?"))
    assertEquals("15", r("If 6 workers build a wall in 10 days, how long for 4 workers?"))
    assertEquals("6807.35", r("How much is 25000 AED in USD at 3.6725?"))
    assertEquals("4.75", r("A 20 kg bag of rice costs 95 AED, how much is 1 kg?"))
    // The same sums asked in Arabic.
    assertEquals("9000", r("راتبي 18000، أصرف 30% على الإيجار و20% على الأكل، كم يبقى؟"))
    assertTrue(r("كان سعر القميص 199 والآن 149، كم نسبة الخصم؟").startsWith("down 25.13%"))
    assertEquals("36000", r("عمولة 3% على بيع بقيمة 1200000 درهم، كم العمولة؟"))
    assertEquals("4", r("أحتاج 2 لتر ماء في اليوم، كم قارورة 500 مل؟"))
    assertEquals("15", r("6 عمال يبنون جدار في 10 أيام، كم يوم يحتاج 4 عمال؟"))
    assertEquals("4.75", r("كيس أرز 20 كيلو بسعر 95 درهم، كم سعر الكيلو؟"))
    assertEquals("8.33", r("عندي 15000 درهم وأصرف 1800 في الشهر، كم شهر تكفيني؟"))
    assertEquals("2500", r("كم أوفر كل شهر عشان يكون عندي 60000 بعد سنتين؟"))
    // Minutes as a fraction of an hour, monthly pay by the hour, a share of pay saved, a recipe for more.
    assertEquals("3/4 (0.75)", r("How much is 45 minutes as a fraction of an hour?"))
    assertEquals("45.67", r("I earn 9500 a month, what is that per hour if I work 48 hours a week?"))
    assertEquals("21600", r("If I save 15% of 12000 every month, how much in a year?"))
    assertEquals("15300", r("I earn 8500 dirhams a month and save 15 percent. How much do I save in a year?"))
    assertEquals("625", r("A recipe needs 250 g flour for 4 people, how much for 10 people?"))
    assertEquals("5:00 pm", r("I have a meeting at 3:15 pm that lasts 1 hour 45 minutes, when does it end?"))
    assertEquals("8:50 am", r("Class at 8 am lasts 50 minutes, when is it over?"))
    assertEquals("5:00 pm", r("عندي اجتماع الساعة 3:15 مساءً ومدته ساعة و45 دقيقة، متى ينتهي؟"))
    assertEquals("45.67", r("راتبي 9500 في الشهر وأشتغل 48 ساعة في الأسبوع، كم أجري في الساعة؟"))
    assertEquals("21600", r("لو وفرت 15% من 12000 كل شهر، كم أوفر في السنة؟"))
    assertEquals("625", r("الوصفة تحتاج 250 غرام طحين لـ 4 أشخاص، كم أحتاج لـ 10 أشخاص؟"))
    assertEquals("3/4 (0.75)", r("45 دقيقة كم جزء من الساعة؟"))
    // A price with decimals per litre or kg, and a weekly fill scaled to a month or a year.
    assertEquals("142.5", r("50 litres at 2.85 a litre, how much?"))
    assertEquals("130.95", r("45 litres at 2.91, how much?"))
    assertEquals("617.5", r("I fill 50 litres at 2.85 a litre every week, how much a month?"))
    assertEquals("1924", r("I buy 2 kg of chicken at 18.50 a kg every week, how much a year?"))
    // A taxi's price per km before its starting charge, months to clear a debt, hours worked less a break.
    assertEquals("32.58", r("A taxi charges 1.97 per km plus 5 AED flag fall, 14 km?"))
    assertEquals("32.58", r("A taxi charges 5 AED flag fall plus 1.97 per km, how much for 14 km?"))
    assertEquals("51.4", r("Taxi is 1.97 a km plus a 12 AED starting fare, how much for 20 km?"))
    assertEquals("14", r("I owe 6000 and pay 450 a month, how many months to clear it?"))
    assertEquals("16", r("I have a loan of 24000 and pay 1500 a month, how many months until it's paid off?"))
    assertEquals("9 hours 25 minutes (9.42 hours)", r("I worked 7:45 am to 6:10 pm with a 1 hour break, how many hours?"))
    assertEquals("8 hours 15 minutes (8.25 hours)", r("I worked from 9 am to 6 pm with a 45 minute lunch break, how many hours did I work?"))
    assertEquals("7 hours 30 minutes (7.5 hours)", r("My shift is 10 pm to 6 am with a 30 minute break, how long did I work?"))
    assertEquals("9 hours 25 minutes (9.42 hours)", r("اشتغلت من 7:45 صباحاً إلى 6:10 مساءً مع استراحة ساعة، كم ساعة اشتغلت؟"))
    assertEquals("8 hours 15 minutes (8.25 hours)", r("دوامي من 9 صباحاً إلى 6 مساءً مع استراحة 45 دقيقة، كم ساعة أشتغل؟"))
    assertEquals("14", r("علي دين 6000 وأدفع 450 في الشهر، كم شهر حتى أخلص؟"))
    assertEquals("16", r("عندي قرض 24000 وأسدد 1500 كل شهر، كم شهر أحتاج؟"))
    assertEquals("32.58", r("التاكسي 1.97 درهم لكل كيلو زائد 5 درهم فتح العداد، كم لمسافة 14 كم؟"))
    // Several monthly bills added up (once read as the last bill alone), two pack sizes compared, sleep and instalments.
    assertEquals("864", r("Netflix 39 a month, Spotify 22 a month, iCloud 11 a month, total a year?"))
    assertEquals("539", r("My phone bill is 150 a month and internet 389 a month, how much in total?"))
    assertTrue(r("A 2 kg bag of rice is 18.50 and a 5 kg bag is 39.75, which is cheaper per kg?").startsWith("Cheapest: 5 kg for 39.75"))
    assertTrue(r("1 litre of milk for 6.50 or 2 litres for 11.75, which is better value?").startsWith("Cheapest: 2 litres for 11.75"))
    assertTrue(r("If I sleep at 11:30 pm and wake up at 6:15 am, how much sleep?").startsWith("6 hours 45 minutes"))
    assertTrue(r("I went to bed at 10:45 pm and woke up at 7 am, how many hours did I sleep?").startsWith("8 hours 15 minutes"))
    assertEquals("358.25", r("A phone costs 4299, I pay 12 monthly instalments, how much each?"))
    assertEquals("864", r("نتفليكس 39 في الشهر وسبوتيفاي 22 في الشهر وآي كلاود 11 في الشهر، كم المجموع في السنة؟"))
    assertTrue(r("كيس رز 2 كيلو بـ 18.50 وكيس 5 كيلو بـ 39.75، أيهما أرخص؟").startsWith("Cheapest: 5 kg for 39.75"))
    assertTrue(r("نمت الساعة 11:30 مساءً وصحيت الساعة 6:15 صباحاً، كم ساعة نمت؟").startsWith("6 hours 45 minutes"))
    // A bill then and now, a share of pay, extras for several people, every working day, toll gates, a target and daily driving.
    assertTrue(r("My electricity was 420 last month and 510 this month, how much did it go up?").startsWith("up 21.43%"))
    assertTrue(r("My bill went from 420 to 510, by how much?").startsWith("up 21.43%"))
    assertTrue(r("I earn 14000 a month and my rent is 6000, what percent of my salary is rent?").startsWith("42.86%"))
    assertTrue(r("My salary is 9000 and I spend 2700 on food, what percentage is that?").startsWith("30%"))
    assertEquals("3200", r("Flight is 1450 plus 150 baggage for 2 people, total?"))
    assertEquals("770", r("I spend 35 AED on lunch every working day, how much a month?"))
    assertEquals("528", r("Salik is 4 AED per gate, I pass 3 gates twice a day for 22 days, how much?"))
    assertEquals("4500", r("I have 3 kids, school fees are 18000 each a year, how much a month in total?"))
    assertEquals("358.25", r("My phone costs 4299, I pay 12 months with 0% interest, how much a month?"))
    assertEquals("7750", r("Gold is 310 AED a gram, how much for 25 grams?"))
    assertEquals("135", r("Water bill is 0.03 per gallon, I used 4500 gallons, how much?"))
    assertEquals("60", r("I need 3 tiles per square metre, room is 4 by 5 metres, how many tiles?"))
    assertTrue(r("Divide 750 AED between 4 friends equally").startsWith("187.50 each"))
    assertEquals("1200", r("The car loan is 72000 over 5 years, how much a month?"))
    assertTrue(r("VAT is 5%, the price is 840 including VAT, how much is the VAT?").contains("VAT in 840 is 40"))
    assertEquals("7750", r("الذهب 310 درهم للغرام، كم سعر 25 غرام؟"))
    assertTrue(r("قسم 750 درهم بين 4 أصدقاء بالتساوي").startsWith("187.50 each"))
    assertTrue(r("السعر 840 شامل الضريبة، كم الضريبة؟").contains("VAT in 840 is 40"))
    assertEquals("1200", r("قرض السيارة 72000 على 5 سنوات، كم أدفع في الشهر؟"))
    assertEquals("4500", r("عندي 3 أطفال، الرسوم 18000 لكل واحد في السنة، كم في الشهر؟"))
    assertEquals("9", r("I need 2.5 litres of paint for 10 square metres, how much for 36 square metres?"))
    assertEquals("7", r("A box has 24 bottles, I need 150 bottles, how many boxes?"))
    assertEquals("2", r("I drink 8 glasses of 250 ml a day, how many litres is that?"))
    assertTrue(r("My bill is 312, I want to leave a 10% tip, total?").contains("343.20"))
    assertEquals("45", r("My son is 7 and I am 34, how old will I be when he is 18?"))
    assertEquals("1.83", r("A 12 pack costs 22 AED, how much per can?"))
    assertTrue(r("I need to be at work at 8:30 and it takes 45 minutes, when should I leave?").startsWith("07:45"))
    assertEquals("65868", r("Rent 4500 a month plus DEWA 600 and internet 389, total a year?"))
    assertEquals("7", r("الكرتون فيه 24 قنينة، أحتاج 150 قنينة، كم كرتون؟"))
    assertEquals("2", r("أشرب 8 أكواب 250 مل في اليوم، كم لتر؟"))
    assertTrue(r("الفاتورة 312 وأبغى أترك بقشيش 10%، كم المجموع؟").contains("343.20"))
    assertEquals("45", r("ابني عمره 7 وأنا عمري 34، كم بيكون عمري لما يصير 18؟"))
    assertTrue(r("لازم أكون في الدوام الساعة 8:30 والطريق ياخذ 45 دقيقة، متى أطلع؟").startsWith("07:45"))
    assertEquals("65868", r("الإيجار 4500 في الشهر زائد ديوا 600 والإنترنت 389، كم المجموع في السنة؟"))
    assertTrue(r("My visa expires on 15 March 2099, how many days left?").contains("to Sunday 2099-03-15"))
    assertTrue(r("I was born on 3 June 1992, how old am I?").contains(" years, "))
    assertTrue(r("I started work on 1 September 2021, how long have I worked here?").contains("days from 2021-09-01 to today"))
    assertTrue(r("My baby was born on 10 October 2024, how many weeks old is she?").contains("weeks"))
    assertEquals("25.9", r("My weight is 82 kg and height 1.78 m, what is my BMI?"))
    assertEquals("25.9", r("I am 178 cm and 82 kg, what is my BMI?"))
    assertEquals("16", r("If I read 25 pages a day, how many days for a 380 page book?"))
    assertTrue(r("I have 2 hours 15 minutes and 1 hour 50 minutes, total?").startsWith("4 hours 5 minutes"))
    assertEquals("6:48 am", r("The bus comes every 12 minutes from 6 am, when is the 5th bus?"))
    assertEquals("23", r("How many months between January 2025 and December 2026?"))
    assertTrue(r("تنتهي إقامتي في 15 مارس 2099، كم يوم باقي؟").contains("2099-03-15"))
    assertTrue(r("أنا مولود في 3 يونيو 1992، كم عمري؟").contains(" years, "))
    assertTrue(r("بدأت العمل في 1 سبتمبر 2021، كم صار لي؟").contains("days from 2021-09-01 to today"))
    assertEquals("25.9", r("وزني 82 كيلو وطولي 178 سم، كم مؤشر كتلة الجسم؟"))
    assertEquals("16", r("أقرأ 25 صفحة في اليوم، كم يوم أحتاج لكتاب 380 صفحة؟"))
    assertEquals("6:48 am", r("الباص يجي كل 12 دقيقة من الساعة 6 الصبح، متى الباص الخامس؟"))
    assertEquals("11:30", r("My flight is at 14:30 and I need to be at the airport 3 hours before, when should I get there?"))
    assertEquals("8:45 am", r("The meeting starts at 9 am and I want to arrive 15 minutes early, what time?"))
    assertEquals("510", r("I have 3 kids and each needs 2 school uniforms at 85 AED each, how much in total?"))
    assertEquals("210 minutes", r("How many minutes are there in 3.5 hours?"))
    assertEquals("2", r("A pizza is cut into 8 slices and 5 people want 3 slices each, how many pizzas?"))
    assertTrue(r("25% off 480 AED, what is the price?")!!.startsWith("360"))
    assertEquals("37.5", r("كم سعر 3 كيلو بسعر 12.5 درهم للكيلو؟"))
    assertTrue(r("خصم 25% على 480 درهم كم السعر؟")!!.startsWith("360"))
    assertTrue(r("I want to tip 15% on a 260 AED bill split between 4 people, how much each?")!!.startsWith("74.75"))
    assertEquals("07:00", r("رحلتي الساعة 10:00 ولازم أكون في المطار قبل 3 ساعات، متى أوصل؟"))
    assertEquals("09:10", r("اجتماعي الساعة 9:30 وأبي أوصل قبل 20 دقيقة، متى أوصل؟"))
    assertEquals("270", r("عندي 3 أطفال كل واحد يحتاج 2 قميص بسعر 45 درهم، كم المجموع؟"))
    assertEquals("12", r("I have 450 AED and spend 35 a day, how many full days will it last?"))
    assertEquals("360", r("Water bill is 0.03 AED per litre, I use 400 litres a day, monthly cost?"))
    assertEquals("57600", r("If I save 20% of 12000 every month, how much in 2 years?"))
    assertEquals("8 hours", r("I worked from 8:45 am to 5:30 pm with a 45 minute lunch, how many hours?"))
    assertTrue(r("كم أسبوع في 180 يوم؟")!!.startsWith("25.7"))
    assertEquals("16250", r("الإيجار 65000 في السنة على 4 شيكات، كم الشيك؟"))
    assertEquals("20", r("أحتاج حبتين في اليوم لمدة 10 أيام، كم حبة؟"))
    assertTrue(r("My phone battery is at 35% and charges 1% per minute, how long to 100%?")!!.startsWith("1 hour 5 minutes"))
    assertEquals("40 celsius", r("If the temperature is 104 F, what is it in Celsius?"))
    assertEquals("180", r("My parking is 4 AED an hour, I park 9 hours a day 5 days a week, weekly cost?"))
    assertEquals("3600 seconds", r("كم ثانية في الساعة؟"))
    assertTrue(r("اشتريت سيارة بـ 85000 وبعتها بـ 62000، كم نسبة الخسارة؟")!!.startsWith("down 27.06%"))
    assertEquals("180", r("الموقف 4 دراهم في الساعة، أوقف 9 ساعات في اليوم 5 أيام في الأسبوع، كم في الأسبوع؟"))
    assertEquals("852", r("My monthly subscriptions are Netflix 45, Spotify 22 and iCloud 4, how much a year?"))
    assertEquals("617.5", r("I fill up 50 litres every week at 2.85 a litre, how much a month?"))
    assertEquals("1506", r("A 3 night hotel stay is 450 a night plus 10% service and 7 AED tourism fee per night, total?"))
    assertEquals("9336", r("My internet is 389 a month on a 2 year contract, total cost?"))
    assertEquals("9000", r("I earn 15000 a month and pay 5% pension, how much is the pension a year?"))
    assertTrue(r("How many hours until 6 pm if it is 1:20 pm now?")!!.startsWith("4 hours 40 minutes"))
    assertEquals("35", r("If a dozen eggs is 14 AED, how much for 30 eggs?"))
    assertEquals("5.56", r("My water tank is 1000 litres and I use 180 litres a day, how many days?"))
    assertTrue(r("كم ساعة باقي على الساعة 6 المساء إذا الساعة الحين 1:20؟")!!.startsWith("4 hours 40 minutes"))
    assertEquals("35", r("العلبة 12 بيضة بـ 14 درهم، كم سعر 30 بيضة؟"))
    assertEquals("583.17", r("A sofa costs 3499 with 0% over 6 months, what is the monthly payment?"))
    assertEquals("11150", r("What is my take home if my salary is 12000 and deductions are 850?"))
    assertEquals("6", r("I have 2 hours 30 minutes, how many 25 minute episodes can I watch?"))
    assertEquals("5.2", r("A bag of rice is 10 kg for 52 AED, price per kg?"))
    assertTrue(r("The mall closes at 10 pm and it is 7:45 pm, how long do I have?")!!.startsWith("2 hours 15 minutes"))
    assertEquals("3120", r("كم أصرف في السنة إذا أصرف 12 درهم على القهوة كل يوم عمل؟"))
    assertEquals("6", r("عندي ساعتين ونص، كم حلقة مدتها 25 دقيقة أقدر أشوف؟"))
    assertEquals("26", r("My class is 2 hours, 3 times a week, how many hours a month?"))
    assertEquals("8.7", r("A 40 minute class 3 times a week, how many hours a month?"))
    assertEquals("5000", r("A flight is 1250 AED per person, how much for 4 people?"))
    assertEquals("2166.67", r("My rent is 6500 a month and I split it with 2 friends, how much each?"))
    assertEquals("6", r("A 500 ml bottle costs 3 AED, what is the price per litre?"))
    assertEquals("0.75", r("خسرت 6 كيلو في 8 أسابيع، كم كيلو في الأسبوع؟"))
    assertEquals("56000", r("أمشي 8000 خطوة كل يوم، كم خطوة في الأسبوع؟"))
    assertEquals("45", r("A taxi starts at 12 AED and charges 2.2 per km, how much for 15 km?"))
    assertEquals("45", r("Taxi is 12 AED flag fall plus 2.2 AED per km, how much for 15 km?"))
    assertEquals("13", r("How long to read a 320 page book at 25 pages a day?"))
    assertEquals("5500", r("My salary is 9000 and rent is 3500, how much is left?"))
    assertEquals("5500", r("راتبي 9000 والإيجار 3500، كم يبقى لي؟"))
    assertEquals("350", r("My electricity bill is 480 in summer and 220 in winter, what is the average?"))
    assertEquals("2083.33", r("أبي أوفر 50000 في سنتين، كم شهريا؟"))
    assertEquals("1080", r("My water bill is 180 every 2 months, how much a year?"))
    assertEquals("1080", r("فاتورة الماء 180 كل شهرين، كم في السنة؟"))
    assertEquals("83200", r("I get paid every 2 weeks 3200, how much a year?"))
    assertEquals("293.16", r("How much is 20% off 349 and then 5% VAT?"))
    assertEquals("3", r("The meeting is 45 minutes, I have 4 of them a week, how many hours?"))
    assertEquals("758.33", r("I spend 35 AED on lunch 5 days a week, how much a month?"))
    assertEquals("758.33", r("أصرف 35 درهم على الغدا 5 أيام في الأسبوع، كم في الشهر؟"))
    assertEquals("200", r("A 6 month gym membership is 1200, how much a month?"))
    assertEquals("15", r("I owe 12000 at 0% and pay 800 a month, how many months?"))
    assertEquals("90", r("My kids need 4 notebooks each at 7.5 AED, I have 3 kids, total?"))
    assertEquals("1551", r("A hotel is 420 a night for 3 nights plus 150 cleaning fee and 10% tax, how much?"))
    assertEquals("1358.5", r("I fill my car with 55 litres twice a week at 2.85 a litre, how much a month?"))
    assertEquals("14000", r("My son's school is 42000 a year paid in 3 terms, how much per term?"))
    assertEquals("45", r("I pay 1.5% on a 3000 transfer, what is the fee?"))
    assertEquals("12", r("A box has 24 cans and I drink 2 a day, how many days will it last?"))
    assertEquals("12", r("عندي كرتون فيه 24 علبة وأشرب 2 كل يوم، كم يوم يكفي؟"))
    assertEquals("625", r("The cake needs 250 g of sugar for 8 slices, how much for 20 slices?"))
    assertEquals("6000", r("My salary is 15000 and I spend 40% on rent, how much is rent?"))
    assertEquals("6000", r("راتبي 15000 وأصرف 40% على الإيجار، كم الإيجار؟"))
    assertTrue(r("I save 600 a month, how long to save 9000?")!!.startsWith("15 months"))
    assertTrue(r("أوفر 600 كل شهر، كم شهر عشان أجمع 9000؟")!!.startsWith("15 months"))
    assertEquals("800", r("I owe 2400 to 3 friends equally, how much each?"))
    assertEquals("21", r("I have 45 minutes for lunch and it takes 12 minutes to walk each way, how long can I eat?"))
    assertEquals("40", r("I work 9 to 6 with a 1 hour lunch, 5 days a week, how many hours a week?"))
    assertEquals("135", r("A t-shirt is 45 AED, buy 3 get 1 free, how much for 4?"))
    assertEquals("228", r("My AC uses 2.5 kWh an hour for 8 hours a day at 0.38 per kWh, how much a month?"))
    assertEquals("204.6", r("I tip 10% on a 186 bill, what's the total?"))
    assertEquals("4.5", r("How many litres of paint for 45 square metres if 1 litre covers 10?"))
    assertEquals("24000", r("My salary is 9500 and I send 2000 home every month, how much do I send in a year?"))
    assertEquals("2", r("A pizza is cut into 8 slices and 3 people ate 2 slices each, how many are left?"))
    assertEquals("32.03", r("My phone has 128 GB and 87 GB is used, what percent is free?"))
    assertEquals("41", r("My phone has 128 GB and 87 GB is used, how much is free?"))
    assertEquals("14", r("I read 25 pages a day, the book has 340 pages, how many days?"))
    assertEquals("7410", r("I earn 45 an hour and work 38 hours a week, how much a month?"))
    assertEquals("2650", r("كم الباقي إذا راتبي 7000 وصرفت 4350؟"))
    assertEquals("3010", r("My electricity is 350 a month in summer for 5 months and 180 for the other 7, how much a year?"))
    assertEquals("7:24 pm", r("If I leave Dubai at 6 pm and drive 140 km at 100 km/h, when do I arrive?"))
    assertEquals("12:15", r("الرحلة 2 ساعة و 45 دقيقة، طلعت الساعة 9:30، متى أوصل؟"))
    assertEquals("43200", r("كم أدفع في الشهر إذا القسط 1200 لمدة 36 شهر والمبلغ الكلي؟"))
    assertEquals("625", r("A recipe needs 250 g flour for 12 cookies, how much flour for 30 cookies?"))
    assertEquals("37.5", r("I pay 15 for parking 2 hours, how much for 5 hours at the same rate?"))
    assertEquals("68250", r("If my rent goes up 5% from 65000, what is the new rent?"))
    assertEquals("84% (42 of 50)", r("I got 42 out of 50 on the test, what is my percentage?"))
    assertEquals("600 and 400 (1000 in the ratio 3:2)", r("Divide 1000 between Ali and Sara in the ratio 3 to 2"))
    assertEquals("76% (38 of 50)", r("عندي 50 سؤال وجاوبت 38 صح كم النسبة؟"))
    assertEquals("1624", r("A flight costs 1450 and there is a 12% booking fee, total?"))
    assertEquals("1014", r("Bread costs 6.5 and I buy 3 loaves a week, how much a year?"))
    assertEquals("260", r("كم يكلف 4 تذاكر إذا التذكرة 65 درهم؟"))
    assertEquals("1100", r("A 65 inch TV is 3299, the 55 inch is 2199, how much more is the bigger one?"))
    assertEquals("24", r("I weigh 92 kg and want to get to 80, if I lose 0.5 kg a week how many weeks?"))
    assertEquals("24", r("وزني 92 كيلو وأبي أوصل 80، إذا نزلت نص كيلو بالأسبوع كم أسبوع أحتاج؟"))
    assertEquals("133.33", r("My visa costs 3200 every 2 years, how much is that per month?"))
    assertEquals("162.5", r("Laundry is 25 per bag, I do 3 bags every 2 weeks, how much a month?"))
    assertEquals("2.5", r("A cake recipe serves 8 and I need it for 20 people, how many times the recipe?"))
    assertEquals("736.67", r("Gas cylinder costs 85 and lasts 6 weeks, how much a year?"))
    assertEquals("959", r("Monthly DEWA 420, internet 389, phone 150, how much in total a month?"))
    assertEquals("92.31", r("I paid 1200 for a 3 month gym, how much per week?"))
    assertEquals("720", r("My kid gets 20 pocket money a week, how much in a school year of 36 weeks?"))
    assertEquals("32.5", r("I have a 45 minute commute each way, 5 days a week, how many hours a month?"))
    assertEquals("1200", r("How much do I save if I switch from a 299 plan to a 199 plan for a year?"))
    assertEquals("4", r("My car service is every 10000 km and I drive 2500 km a month, how often?"))
    assertEquals("11:15 pm the day before", r("I need to be at the airport 3 hours before a 2:15 am flight, when should I arrive?"))
    assertEquals("0.75", r("A box of 24 water bottles costs 18, how much is one bottle?"))
    assertEquals("16500", r("My bonus is 1.5 months of salary, my salary is 11000, how much is the bonus?"))
    assertEquals("315", r("عندي 3 أولاد كل واحد مصروفه 15 درهم باليوم، كم في الأسبوع؟"))
    assertEquals("7140", r("I make 85 per delivery and do 14 deliveries a day, 6 days a week, how much a week?"))
    assertEquals("19.8", r("Fuel went from 2.58 to 2.91 a litre, how much more for a 60 litre tank?"))
    assertEquals("147000", r("My EMI is 2450 for 60 months, how much will I pay in total?"))
    assertEquals("16", r("A course has 48 lessons, I do 3 a week, how many weeks?"))
    assertEquals("15515 (14500 + 7% = 1015 more)", r("I got a 7% raise on 14500, what is my new salary?"))
    assertEquals("3600", r("The rent is 72000 and the agency fee is 5%, how much is the fee?"))
    assertEquals("80", r("I have 320 for groceries for 4 weeks, how much per week?"))
    assertEquals("9", r("كم سعر الكيلو إذا 3 كيلو بـ 27 درهم؟"))
    assertEquals("176", r("لو اشتغلت 8 ساعات يوميا 22 يوم في الشهر، كم ساعة في الشهر؟"))
    assertEquals("40", r("أشتغل من 9 إلى 6 مع ساعة غدا 5 أيام في الأسبوع كم ساعة في الأسبوع؟"))
    assertNull(WorkedOut.find("A pack of 6 eggs is 7.5 and a pack of 30 is 32, which is cheaper per egg?"))
    assertTrue(r("I have 3 meetings of 1 hour 15 minutes each, how long in total?")!!.startsWith("3 hours 45 minutes"))
    assertTrue(r("Split 760 AED between 4 people with a 10% tip, how much each?")!!.startsWith("209 each"))
    assertTrue(r("كم خسرت بالنسبة إذا اشتريت اللابتوب بـ 3200 وبعته بـ 2400؟")!!.startsWith("down 25%"))
    assertEquals("1.5", r("علبة الماء 12 حبة بـ 18 درهم، كم سعر الحبة؟"))
    assertTrue(r("I need 8 hours of sleep and must wake at 5:30 am, when should I sleep?")!!.startsWith("9:30 pm"))
    assertEquals("230.77", r("I want 6000 in 6 months, how much should I save every week?"))
    assertTrue(r("I drive 60 km a day and my car uses 8 litres per 100 km, petrol is 2.85, how much a week?").contains("costing 95.76"))
    assertTrue(r("فاتورة الكهرباء كانت 420 الشهر الماضي و510 هذا الشهر، كم زادت؟").startsWith("up 21.43%"))
    assertEquals("3200", r("التذكرة 1450 زائد 150 للشنطة لشخصين، كم المجموع؟"))
    assertEquals("770", r("أصرف 35 درهم على الغداء كل يوم عمل، كم في الشهر؟"))
    assertEquals("528", r("سالك 4 درهم للبوابة، أمر من 3 بوابات مرتين في اليوم لمدة 22 يوم، كم المجموع؟"))
    assertEquals("230.77", r("أبغى 6000 بعد 6 شهور، كم أوفر كل أسبوع؟"))
    assertTrue(r("أسوق 60 كم في اليوم وسيارتي تصرف 8 لتر لكل 100 كم والبنزين 2.85، كم في الأسبوع؟").contains("costing 95.76"))
    // Ratio splits, pace, height, monthly or yearly and sharing out, asked in Arabic.
    assertEquals("900 and 1500 (2400 in the ratio 3:5)", r("قسم 2400 بنسبة 3:5"))
    assertEquals("600 and 300 (900 in the ratio 2:1)", r("وزع 900 بين علي وسارة بنسبة 2 إلى 1"))
    assertEquals("5:12 per km (11.54 km/h)", r("ركضت 10 كم في 52 دقيقة، كم سرعتي لكل كيلو؟"))
    assertEquals("5 ft 10.9 in (180 cm)", r("طولي 180 سم، كم بالقدم والإنش؟"))
    assertEquals("paying yearly is cheaper by 500 a year (250 a month is 3000 a year, against 2500)", r("النادي 250 درهم في الشهر أو 2500 في السنة، أيهما أرخص؟"))
    assertEquals("2 each, 2 left over (12 slices between 5)", r("بيتزا 12 قطعة بين 5 أشخاص، كم لكل واحد وكم يبقى؟"))
    // A fuel price still makes it a trip cost, not litres.
    assertTrue(WorkedOut.find("I get 12 km per litre and petrol is 2.85, how much for 300 km?")!!.expression.startsWith("fuel cost"))
  }

  @Test
  fun sizesPeopleAreasServiceYearlyRentCommutesFuelRangeAndSleep() {
    fun r(q: String) = WorkedOut.find(q)!!.result
    assertEquals("201.45", r("I bought 3 shirts at 79 each and got 15% off, what do I pay?"))
    assertEquals("1.67", r("A 1.5 litre bottle costs 2.5 AED, how much per litre?"))
    assertEquals("5", r("If 8 people eat 2 kg of rice, how much for 20 people?"))
    assertEquals("72", r("I need 3 tiles per square metre, how many for 24 sqm?"))
    assertEquals("154", r("The bill is 420 AED with 10% service, how much each for 3 people?"))
    assertEquals("5416.67", r("My rent is 65000 a year, how much a month?"))
    assertEquals("450", r("If I drive 45 km each way to work 5 days a week, how many km a week?"))
    assertEquals("500", r("How many km can I drive with 40 litres at 8 litres per 100 km?"))
    assertTrue(r("I sleep from 11:30 pm to 6 am, how many hours of sleep?").startsWith("6 hours 30 minutes"))
    // The same in Arabic.
    assertEquals("201.45", r("اشتريت 3 قمصان بسعر 79 درهم للواحد مع خصم 15%، كم أدفع؟"))
    assertEquals("1.67", r("زجاجة 1.5 لتر بسعر 2.5 درهم، كم سعر اللتر؟"))
    assertEquals("5416.67", r("إيجاري 65000 في السنة، كم في الشهر؟"))
    assertEquals("154", r("الفاتورة 420 درهم مع 10% خدمة، كم على كل شخص من 3 أشخاص؟"))
    assertTrue(r("أنام من 11:30 مساء إلى 6 صباحا، كم ساعة أنام؟").startsWith("6 hours 30 minutes"))
    assertEquals("500", r("كم كيلومتر أقدر أقطع بـ 40 لتر إذا السيارة تستهلك 8 لتر لكل 100 كم؟"))
  }

  @Test fun coffeesADayForAMonth() {
    assertEquals("3 * 15 * 30", WorkedOut.find("I drink 3 coffees a day at 15 AED each, how much do I spend in a month?")?.expression)
  }
  @Test fun fuelPer100ForATrip() {
    assertEquals("fuel cost for 450 km at 8 l/100km and 2.9 per litre", WorkedOut.find("My car uses 8 liters per 100 km and petrol is 2.9 AED a liter, how much for 450 km?")?.expression)
  }
  @Test fun monthsToPayOff() {
    assertEquals("ceil(3600 / 300)", WorkedOut.find("A phone costs 3600 AED, I pay 300 a month, how many months?")?.expression)
  }
  @Test fun savingPercentIsWhatIsLeft() {
    assertEquals("2500 as a percent of 9000", WorkedOut.find("I earn 9000 a month and spend 6500, what percent do I save?")?.expression)
  }
  @Test fun arabicMonthlyRentForAYear() {
    assertEquals("54000", result("كم أدفع في السنة إذا كان الإيجار 4500 درهم شهريا؟"))
  }

  @Test fun taxiStartFeeWrittenAfterTheAmount() {
    assertEquals("12 + 2.5 * 18", WorkedOut.find("A taxi charges 12 AED start plus 2.5 per km, how much for 18 km?")?.expression)
  }
  @Test fun courseWithStudentDiscount() {
    assertEquals("15% off 4500", WorkedOut.find("A course costs 4500 and I get a 15% student discount, what do I pay?")?.expression)
  }
  @Test fun videosAtFasterSpeed() {
    assertEquals("107 minutes + 0 minutes", WorkedOut.find("I have 2 hours 40 minutes of videos to watch at 1.5x speed, how long will it take?")?.expression)
  }

  @Test fun salaryLessSpendingForAYear() {
    assertEquals("(12000 - 9000) * 12", WorkedOut.find("My salary is 12000 and I spend 9000, how much do I save a year?")?.expression)
  }
  @Test fun pizzaSplitWithTip() {
    assertEquals("split 48 between 5 with 10% tip", WorkedOut.find("A pizza costs 48 and we are 5 people, how much each with 10% tip?")?.expression)
  }
  @Test fun priceBeforeVatWithRateWritten() {
    assertEquals("1575 including VAT", WorkedOut.find("I paid 1575 including 5% VAT, what was the price before VAT?")?.expression)
  }

  @Test fun arabicPricePerTin() {
    assertEquals("50", result("كم أدفع إذا اشتريت 4 علب بسعر 12.5 درهم للعلبة؟"))
  }

  @Test fun weeksToLoseWeight() {
    assertEquals("ceil(6 / 0.5)", WorkedOut.find("I want to lose 6 kg and I lose 0.5 kg a week, how many weeks?")?.expression)
  }
  @Test fun savedShareOfAGoal() {
    assertEquals("3200 as a percent of 5000", WorkedOut.find("I saved 3200 out of a 5000 goal, what percent is done?")?.expression)
  }
  @Test fun kmADayForAMonth() {
    assertEquals("60 * 22", WorkedOut.find("If I drive 60 km a day, 22 days a month, how many km a month?")?.expression)
  }
  @Test fun arabicMonthlySalaryForAYear() {
    assertEquals("102000", result("راتبي 8500 شهريا، كم في السنة؟"))
  }

  @Test fun rentGoesUpByPercent() {
    assertEquals("increase 6000 by 5%", WorkedOut.find("My rent is 6000 a month and goes up 5% next year, what will it be?")?.expression)
  }
  @Test fun membershipPerWeek() {
    assertEquals("round(2100 / (12 * 52 / 12), 2)", WorkedOut.find("A 12 month gym membership is 2100, how much per week?")?.expression)
  }
  @Test fun hoursToReadABook() {
    assertEquals("round(450 / 30, 2)", WorkedOut.find("I read 30 pages an hour, how long for a 450 page book?")?.expression)
  }
  @Test fun villaEachPerNight() {
    assertEquals("round(3300 / 2 / 6, 2)", WorkedOut.find("We are 6 friends and the villa costs 3300 for 2 nights, how much each per night?")?.expression)
  }
  @Test fun threeItemPrices() {
    assertEquals("total of 45, 72.5 and 19.99", WorkedOut.find("I bought 3 items at 45, 72.5 and 19.99, how much did I spend?")?.expression)
  }

  @Test fun eatingOutTwiceAWeekForAMonth() {
    assertEquals("round(220 * 2 * 52 / 12, 2)", WorkedOut.find("A family of 4 eats out twice a week and spends 220 each time, how much a month?")?.expression)
  }
  @Test fun chargingThreeTimesAWeekForAYear() {
    assertEquals("45 * 3 * 52", WorkedOut.find("I charge my car 3 times a week at 45 AED, how much a year?")?.expression)
  }
  @Test fun billSplitSixtyForty() {
    assertEquals("split 1450 in the ratio 60:40", WorkedOut.find("We split a 1450 bill 60/40, how much does each pay?")?.expression)
  }

  @Test fun tipPercentOnABill() {
    assertEquals("10% tip on 340", WorkedOut.find("I tip 10% on a 340 bill, how much is the tip?")?.expression)
  }
  @Test fun cashOrInstalments() {
    assertEquals("12 * 349 - 3999", WorkedOut.find("A 65 inch TV is 3999 or 12 payments of 349, how much more do I pay in installments?")?.expression)
  }
  @Test fun leaveDaysInHours() {
    assertEquals("5 * 8", WorkedOut.find("I have 5 days of annual leave left and 8 hours a day, how many hours?")?.expression)
  }

  @Test fun percentHigherThanLastYear() {
    assertEquals("increase 9600 by 2%", WorkedOut.find("My electricity bill is 2% higher than last year's 9600, what is it now?")?.expression)
  }
  @Test fun percentOfMySalary() {
    assertEquals("15% of 11000", WorkedOut.find("I want 15% of my 11000 salary for savings, how much is that?")?.expression)
  }
  @Test fun carWashEveryTenDays() {
    assertEquals("round(30 * 365 / 10, 2)", WorkedOut.find("Car wash is 30 AED, I go every 10 days, how much a year?")?.expression)
  }
  @Test fun hoursUntilMidnight() {
    assertEquals("how long from 7:20 pm to 12:00 am", WorkedOut.find("How many hours until midnight if it's 7:20 pm?")?.expression)
  }
  @Test fun shiftsAWeekForAMonth() {
    assertEquals("round(4 * 10 * 52 / 12, 2)", WorkedOut.find("I work 4 shifts of 10 hours a week, how many hours a month?")?.expression)
  }
  @Test fun ricePricePerKg() {
    assertEquals("round(39 / 6, 2)", WorkedOut.find("I bought 6 kg of rice for 39 AED, what is the price per kg?")?.expression)
  }

  @Test fun ticketAndPopcornForThree() {
    assertEquals("(45 + 25) * 3", WorkedOut.find("A movie ticket is 45 and popcorn is 25, how much for 3 people?")?.expression)
  }
  @Test fun discountWrittenWithThenVat() {
    assertEquals("round(299 * (1 - 20 / 100) * (1 + 5 / 100), 2)", WorkedOut.find("Shoes cost 299 with 20% off and then 5% VAT, what do I pay?")?.expression)
  }
  @Test fun everyFewHoursInADay() {
    assertEquals("round(2 * 24 / 3, 2)", WorkedOut.find("My kid needs 2 diapers every 3 hours, how many a day?")?.expression)
  }
  @Test fun bottleLastsDaysForAMonth() {
    assertEquals("round(1.5 * 30 / 2, 2)", WorkedOut.find("A 1.5 liter bottle lasts me 2 days, how many liters a month?")?.expression)
  }

  @Test fun monthlyIncomeOverMonths() {
    assertEquals("4500 * 6", WorkedOut.find("I make 4500 a month from a side job, how much in 6 months?")?.expression)
  }
  @Test fun riceBagPerWeek() {
    assertEquals("round(20 / 5, 2)", WorkedOut.find("A 20 kg bag of rice lasts us 5 weeks, how much rice a week?")?.expression)
  }
  @Test fun hotelNightsWithTwoRooms() {
    assertEquals("3 * 420 * 2", WorkedOut.find("How much is 3 nights at 420 a night with 2 rooms?")?.expression)
  }
  @Test fun carValueLostPercent() {
    assertEquals("percent change from 72000 to 51000", WorkedOut.find("I bought a car for 72000 and it's worth 51000 now, how much value did it lose in percent?")?.expression)
  }
  @Test fun billWithVoucherThenVat() {
    assertEquals("round((680 - 100) * (1 + 5 / 100), 2)", WorkedOut.find("The bill is 680 and I have a 100 AED voucher, what do I pay with 5% VAT?")?.expression)
  }
  @Test fun typingTime() {
    assertEquals("27 minutes + 0 minutes", WorkedOut.find("I can type 45 words a minute, how long for a 1200 word essay?")?.expression)
  }
  @Test fun arabicWeeklySavingForAYear() {
    assertEquals("10400", result("كم أوفر إذا وفرت 200 درهم كل أسبوع لمدة سنة؟"))
  }

  @Test fun weeklyParkingForAMonth() {
    assertEquals("round(85 * 52 / 12, 2)", WorkedOut.find("I pay 85 for parking every week, how much a month?")?.expression)
  }
  @Test fun applesScaled() {
    assertEquals("round(6 / 4 * 10, 2)", WorkedOut.find("If 4 apples cost 6 AED, how much for 10 apples?")?.expression)
  }
  @Test fun dinnerForFourPlusService() {
    assertEquals("split 520 between 4 with 10% tip", WorkedOut.find("Our dinner was 520 for 4 people plus 10% service, how much each?")?.expression)
  }
  @Test fun cashbackOnSpending() {
    assertEquals("2.5% of 3800", WorkedOut.find("I get 2.5% cashback on 3800 spending, how much cashback?")?.expression)
  }
  @Test fun amountSixTimesADay() {
    assertEquals("150 * 6", WorkedOut.find("My baby drinks 150 ml 6 times a day, how many ml a day?")?.expression)
  }

  @Test fun aDayDaysAWeekForAMonth() {
    assertEquals("round(40 * 6 * 52 / 12, 2)", WorkedOut.find("I pay 40 AED a day for a nanny 6 days a week, how much a month?")?.expression)
  }

  @Test fun paintPerRoomTimesRooms() {
    assertEquals("5 * 4 * 35", WorkedOut.find("5 litres of paint for one room, how much for 4 rooms at 35 per litre?")?.expression)
  }

  @Test fun averageOfMonths() {
    assertEquals("average of 450, 620 and 380", WorkedOut.find("I saved 450 in January, 620 in February and 380 in March, what's my average?")?.expression)
  }

  @Test fun yearlyRentDifferencePerMonth() {
    assertEquals("round(25000 / 12, 2)", WorkedOut.find("A 2 bedroom flat is 95000 a year and a 1 bedroom is 70000, what's the difference per month?")?.expression)
  }

  @Test fun kmADayDaysAWeekForAMonth() {
    assertEquals("round(60 * 5 * 52 / 12, 2)", WorkedOut.find("I drive 60 km a day 5 days a week, how many km a month?")?.expression)
  }
}
