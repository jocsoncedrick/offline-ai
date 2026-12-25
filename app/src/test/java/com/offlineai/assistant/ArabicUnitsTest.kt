package com.offlineai.assistant

import com.offlineai.assistant.llm.WorkedOut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit questions in Arabic are worked out by the app, since the small model said it couldn't. */
class ArabicUnitsTest {
  private fun result(question: String) = WorkedOut.find(question)?.result

  @Test
  fun milesAndKilometres() {
    for (q in listOf(
      "كم كيلومتر في 5 أميال؟",
      "حول 5 أميال إلى كيلومتر",
      "حوّل 5 أميال إلى كيلومترات",
      "كم 5 أميال بالكيلومتر؟",
      "٥ أميال كم كيلومتر",
      "كم يساوي 5 ميل بالكيلومتر",
      "كم كيلو في 5 أميال؟",
    )) assertEquals(q, "8.0467 km", result(q))
    assertEquals("62.1371 miles", result("100 كم كم ميل؟"))
    assertEquals("74.5645 mph", result("سرعة 120 كيلومتر في الساعة كم ميل في الساعة؟"))
  }

  @Test
  fun weightsHeatRoomsAndDrinks() {
    assertEquals("154.3236 pounds", result("حول 70 كيلو إلى رطل"))
    assertEquals("45.3592 kg", result("كم كيلو 100 رطل؟"))
    assertEquals("86 F", result("كم 30 درجة مئوية بالفهرنهايت؟"))
    assertEquals("37.8 C", result("حول 100 فهرنهايت إلى مئوية"))
    assertEquals("116.1288 sqm", result("شقة 1,250 قدم مربع كم متر مربع؟"))
    assertEquals("18.9271 litres", result("كم لتر في 5 جالون؟"))
    assertEquals("236.5882 ml", result("كم مل في كوب؟"))
    assertEquals("1000 m", result("كم متر في الكيلومتر؟"))
  }

  @Test
  fun heightsKeepFeetAndInches() {
    assertEquals("5 ft 10.9 in (180 cm)", result("180 سم كم بالقدم والإنش"))
    assertEquals("5 ft 10.9 in (180 cm)", result("طولي 180 سم كم بالقدم؟"))
  }

  @Test
  fun vatInArabic() {
    assertEquals("17.50 (5% VAT on 350)", result("كم ضريبة القيمة المضافة على 350 درهم؟"))
  }

  @Test
  fun otherQuestionsAreNotTakenForConversions() {
    assertNull(result("كم سعر 5 كيلو رز؟"))
    assertNull(result("كم سعرة في 100 غرام أرز؟"))
    assertNull(result("كم متر أمشي في 10 دقائق؟"))
    assertNull(result("كم كيلو نقصت في رمضان؟"))
    // Money and time keep their own answers.
    assertEquals("180 minutes", result("كم دقيقة في 3 ساعات؟"))
    assertEquals("10 km/h (5 km in 30 minutes)", result("ركضت 5 كيلو في 30 دقيقة كم السرعة؟"))
  }
}
