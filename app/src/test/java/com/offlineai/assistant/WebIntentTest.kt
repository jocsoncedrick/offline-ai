package com.offlineai.assistant

import com.offlineai.assistant.web.CurrencyQuestion
import com.offlineai.assistant.web.WebIntent
import com.offlineai.assistant.web.WebNeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebIntentTest {
  private fun need(text: String) = WebIntent.classify(text)

  @Test fun questionsThatChangeNeedTheWeb() {
    assertEquals(WebNeed.GENERAL, need("What is the latest iPhone?"))
    assertEquals(WebNeed.GENERAL, need("Who won the match last night?"))
    assertEquals(WebNeed.GENERAL, need("What is the price of gold today"))
    assertEquals(WebNeed.GENERAL, need("Who is the current president of France?"))
    assertEquals(WebNeed.GENERAL, need("Any events in Dubai this weekend?"))
    assertEquals(WebNeed.GENERAL, need("What happened in 2026?"))
    assertEquals(WebNeed.GENERAL, need("Is the Burj Khalifa open now?"))
  }

  @Test fun officialRulesAndFeesNeedTheWeb() {
    assertEquals(WebNeed.GENERAL, need("How many days do I have to leave the UAE after my visa is cancelled?"))
    assertEquals(WebNeed.GENERAL, need("What is the fine for using my phone while driving?"))
    assertEquals(WebNeed.GENERAL, need("How much is a Salik toll gate charge?"))
    assertEquals(WebNeed.GENERAL, need("كم غرامة استخدام الهاتف أثناء القيادة؟"))
    // Writing about a fine is a job on the person's own words.
    assertEquals(WebNeed.NONE, need("Write an email to appeal my parking fine"))
  }

  @Test fun newsQuestionsAreRecognised() {
    assertEquals(WebNeed.NEWS, need("What's the news today?"))
    assertEquals(WebNeed.NEWS, need("Any breaking news?"))
    assertEquals(WebNeed.NEWS, need("What is happening in the world right now"))
    assertEquals(WebNeed.NEWS, need("What is the latest news about the economy?"))
    assertEquals(WebNeed.NEWS, need("latest news in Dubai"))
  }

  @Test fun newsTopicIsWhatTheNewsIsAbout() {
    assertNull(WebIntent.newsTopic("What's the news today?"))
    assertNull(WebIntent.newsTopic("any breaking news?"))
    assertEquals("economy", WebIntent.newsTopic("What is the latest news about the economy?"))
    assertEquals("dubai", WebIntent.newsTopic("latest news in Dubai"))
  }

  @Test fun everydayQuestionsStayOffline() {
    assertEquals(WebNeed.NONE, need("Explain how photosynthesis works"))
    assertEquals(WebNeed.NONE, need("Write a short email to my landlord about the leak"))
    assertEquals(WebNeed.NONE, need("What is 15% of 240?"))
    assertEquals(WebNeed.NONE, need("Translate good morning into Arabic"))
    assertEquals(WebNeed.NONE, need("What is the capital of France?"))
    assertEquals(WebNeed.NONE, need("What is the date today?"))
    assertEquals(WebNeed.NONE, need("What's the time"))
    assertEquals(WebNeed.NONE, need("How heavy is 10 pounds in kilograms?"))
  }

  @Test fun writingJobsAndStoriesAboutMyselfAreNeverLookedUp() {
    // Words like "tomorrow", "results" or "weather" in my own text must not send it to the web.
    assertEquals(
      WebNeed.NONE,
      need("Help me write a message to my doctor about my test results tomorrow"),
    )
    assertEquals(WebNeed.NONE, need("Write an email saying the weather in Dubai is bad"))
    assertEquals(WebNeed.NONE, need("Can you rewrite this: the latest price list is attached"))
    assertEquals(WebNeed.NONE, need("Translate: what is the price of this?"))
    assertEquals(WebNeed.NONE, need("What should I cook tonight?"))
    assertEquals(WebNeed.NONE, need("I have an exam tomorrow"))
    assertEquals(WebNeed.NONE, need("My flight is tomorrow"))
    assertEquals(WebNeed.NONE, need("Explain the news article I pasted earlier"))
  }

  @Test fun longPastedTextIsNotALookup() {
    val pasted = "Please summarise this news article for me: " + "The latest figures show. ".repeat(40)
    assertEquals(WebNeed.NONE, need(pasted))
  }

  @Test fun weatherQuestionsAreRecognised() {
    assertEquals(WebNeed.WEATHER, need("What's the weather in Dubai?"))
    assertEquals(WebNeed.WEATHER, need("Will it rain tomorrow in London"))
    assertEquals(WebNeed.WEATHER, need("temperature in Abu Dhabi now"))
    assertEquals(WebNeed.WEATHER, need("how hot is it in Manila"))
    assertEquals(WebNeed.NONE, need("What is the boiling temperature of water?"))
  }

  @Test fun currencyQuestionsAreRecognised() {
    assertEquals(WebNeed.CURRENCY, need("How many dirhams is 100 dollars?"))
    assertEquals(WebNeed.CURRENCY, need("convert 50 EUR to PHP"))
    assertEquals(WebNeed.CURRENCY, need("what is the exchange rate of the euro"))
    assertEquals(WebNeed.CURRENCY, need("100 usd in aed"))
    assertEquals(WebNeed.NONE, need("Why is the dollar sign used for money?"))
  }

  @Test fun poundsAreOnlyMoneyWhenTheyLookLikeMoney() {
    assertEquals(WebNeed.NONE, need("I need to lose 5 pounds before the wedding"))
    assertEquals(WebNeed.CURRENCY, need("how much is 20 pounds in dollars"))
    assertEquals(WebNeed.CURRENCY, need("pound exchange rate"))
  }

  @Test fun placeIsReadFromAWeatherQuestion() {
    assertEquals("dubai", WebIntent.weatherPlace("What's the weather in Dubai today?"))
    assertEquals("abu dhabi", WebIntent.weatherPlace("will it rain tomorrow in Abu Dhabi"))
    assertEquals("new york", WebIntent.weatherPlace("weather forecast for New York this week"))
    assertEquals("london", WebIntent.weatherPlace("should I take an umbrella to work in London tomorrow"))
    assertEquals("new york", WebIntent.weatherPlace("what's the weather in new york in december"))
    assertEquals("dubai", WebIntent.weatherPlace("Dubai weather"))
    assertNull(WebIntent.weatherPlace("What's the weather like today?"))
    assertNull(WebIntent.weatherPlace("do I need an umbrella"))
  }

  @Test fun cityIsGuessedFromTheTimeZone() {
    assertEquals("Dubai", WebIntent.homeCity("Asia/Dubai"))
    assertEquals("Buenos Aires", WebIntent.homeCity("America/Argentina/Buenos_Aires"))
    assertEquals("Manila", WebIntent.homeCity("Asia/Manila"))
    assertNull(WebIntent.homeCity("UTC"))
    assertNull(WebIntent.homeCity("Etc/GMT+3"))
  }

  @Test fun shortRepliesFollowOnFromTheLastQuestion() {
    assertTrue(WebIntent.isShortFollowUp("and tomorrow?"))
    assertTrue(WebIntent.isShortFollowUp("what about Abu Dhabi"))
    assertTrue(WebIntent.isShortFollowUp("in Abu Dhabi?"))
    assertTrue(WebIntent.isShortFollowUp("tomorrow?"))
    assertFalse(WebIntent.isShortFollowUp("Please write me a long letter to the council"))
    assertFalse(WebIntent.isShortFollowUp("   "))
  }

  @Test fun thanksAndOtherChatterAreNotFollowUps() {
    assertFalse(WebIntent.isShortFollowUp("thanks!"))
    assertFalse(WebIntent.isShortFollowUp("ok"))
    assertFalse(WebIntent.isShortFollowUp("why?"))
    assertFalse(WebIntent.isShortFollowUp("in short"))
    assertFalse(WebIntent.isShortFollowUp("explain that simpler"))
  }

  @Test fun currencyQuestionIsRead() {
    assertEquals(CurrencyQuestion(100.0, "USD", "AED"), WebIntent.currency("How many dirhams is 100 dollars?", "PHP"))
    assertEquals(CurrencyQuestion(50.0, "EUR", "PHP"), WebIntent.currency("convert 50 EUR to PHP", "AED"))
    assertEquals(CurrencyQuestion(1.0, "EUR", "AED"), WebIntent.currency("what is the euro worth", "AED"))
    assertEquals(CurrencyQuestion(1500.0, "USD", "AED"), WebIntent.currency("1,500 usd in aed", "AED"))
    assertEquals(CurrencyQuestion(2000.0, "PHP", "AED"), WebIntent.currency("2k pesos to dirhams", "USD"))
  }

  @Test fun sharedCurrencyNamesFollowThePhonesCountry() {
    assertEquals(
      CurrencyQuestion(100.0, "BHD", "USD"),
      WebIntent.currency("how much is 100 dinars in dollars", "BHD"),
    )
    assertEquals(
      CurrencyQuestion(100.0, "KWD", "USD"),
      WebIntent.currency("how much is 100 dinars in dollars", "AED"),
    )
    assertEquals(
      CurrencyQuestion(5.0, "PKR", "USD"),
      WebIntent.currency("5 rupees in dollars", "PKR"),
    )
    assertEquals(
      CurrencyQuestion(5.0, "INR", "USD"),
      WebIntent.currency("5 rupees in dollars", "AED"),
    )
  }

  @Test fun theCurrencyAtHomeIsNeverConvertedToItself() {
    val q = WebIntent.currency("what is the dirham worth", "AED")!!
    assertEquals("AED", q.from)
    assertEquals("USD", q.to)
    assertNull(WebIntent.currency("tell me a joke", "AED"))
  }

  @Test fun arabicQuestionsAreRecognised() {
    assertEquals(WebNeed.WEATHER, need("كيف الجو في دبي غداً؟"))
    assertEquals(WebNeed.WEATHER, need("طقس أبوظبي"))
    assertEquals(WebNeed.WEATHER, need("ما هي درجة الحرارة في الشارقة اليوم"))
    assertEquals(WebNeed.NEWS, need("ما آخر الأخبار؟"))
    assertEquals(WebNeed.GENERAL, need("كم سعر الذهب اليوم؟"))
    assertEquals(WebNeed.GENERAL, need("مواقيت الصلاة في العين"))
    assertEquals(WebNeed.CURRENCY, need("كم يساوي ١٠٠ دولار بالدرهم؟"))
    assertEquals(WebNeed.CURRENCY, need("سعر اليورو"))
  }

  @Test fun arabicWritingJobsAndChatStayOffline() {
    assertEquals(WebNeed.NONE, need("اكتب رسالة عن الطقس الجميل"))
    assertEquals(WebNeed.NONE, need("ترجم: أخبار اليوم سعيدة"))
    assertEquals(WebNeed.NONE, need("لخّص هذا النص عن الأمطار"))
    assertEquals(WebNeed.NONE, need("كيف حالك؟"))
    assertEquals(WebNeed.NONE, need("ما عاصمة فرنسا؟"))
  }

  @Test fun arabicPlacesAndMoneyAreRead() {
    assertEquals("Dubai", WebIntent.weatherPlace("كيف الجو في دبي غداً؟"))
    assertEquals("Abu Dhabi", WebIntent.weatherPlace("طقس أبوظبي"))
    assertEquals("Abu Dhabi", WebIntent.weatherPlace("درجة الحرارة في ابو ظبي الآن"))
    assertEquals("Sharjah", WebIntent.weatherPlace("ما هي درجة الحرارة في الشارقة اليوم"))
    assertEquals("Dubai", WebIntent.weatherPlace("هل ستمطر بدبي؟"))
    assertNull(WebIntent.weatherPlace("كيف الطقس اليوم؟"))
    assertEquals(
      CurrencyQuestion(100.0, "USD", "AED"),
      WebIntent.currency("كم يساوي ١٠٠ دولار بالدرهم؟", "PHP"),
    )
    assertEquals(CurrencyQuestion(1.0, "EUR", "AED"), WebIntent.currency("سعر اليورو", "AED"))
    assertEquals(
      CurrencyQuestion(50.0, "OMR", "AED"),
      WebIntent.currency("50 ريال عماني كم درهم", "AED"),
    )
  }

  @Test fun arabicFollowUpsCarryOn() {
    assertTrue(WebIntent.isShortFollowUp("وبكرة؟"))
    assertTrue(WebIntent.isShortFollowUp("وماذا عن أبوظبي"))
    assertTrue(WebIntent.isShortFollowUp("في الشارقة؟"))
    assertTrue(WebIntent.isShortFollowUp("والجمعة؟"))
    assertFalse(WebIntent.isShortFollowUp("وشكراً"))
    assertFalse(WebIntent.isShortFollowUp("شكرا"))
    assertFalse(WebIntent.isShortFollowUp("اكتب لي رسالة"))
    assertEquals("Abu Dhabi", WebIntent.weatherPlace("وأبوظبي؟"))
    assertEquals("Abu Dhabi", WebIntent.weatherPlace("وماذا عن أبوظبي"))
    assertNull(WebIntent.weatherPlace("وبكرة؟"))
  }

  @Test fun summariseTheNewsIsStillNews() {
    assertEquals(WebNeed.NEWS, need("summarise the latest news"))
    assertEquals(WebNeed.NEWS, need("Summarize today's news headlines"))
    assertEquals(WebNeed.NEWS, need("Tell me the news"))
    assertEquals(WebNeed.NEWS, need("what happened today?"))
    assertEquals(WebNeed.NEWS, need("what's going on in the world"))
    assertEquals(WebNeed.NONE, need("summarise this news article for me"))
    assertEquals(WebNeed.NONE, need("Explain the news article I pasted earlier"))
  }

  @Test fun aDateInACurrencyQuestionIsNotTheAmount() {
    assertEquals(CurrencyQuestion(1.0, "USD", "AED"), WebIntent.currency("dollar to dirham on 20 December 2026", "PHP"))
    assertEquals(CurrencyQuestion(1.0, "USD", "AED"), WebIntent.currency("usd to aed on december 20th", "PHP"))
    assertEquals(CurrencyQuestion(1.0, "EUR", "USD"), WebIntent.currency("euro to dollar rate in 2026", "PHP"))
    assertEquals(CurrencyQuestion(1.0, "EUR", "USD"), WebIntent.currency("euro to dollar 2026-12-20", "PHP"))
    assertEquals(CurrencyQuestion(100.0, "USD", "AED"), WebIntent.currency("100 usd to aed on 20 december", "PHP"))
    assertEquals(CurrencyQuestion(2000.0, "USD", "AED"), WebIntent.currency("2000 dollars in dirhams", "PHP"))
  }
}
