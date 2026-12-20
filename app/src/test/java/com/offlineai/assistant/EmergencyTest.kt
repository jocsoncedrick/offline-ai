package com.offlineai.assistant

import com.offlineai.assistant.chat.Emergency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class EmergencyTest {
  @Test
  fun urgentQuestions() {
    for (q in listOf(
      "my father is having a heart attack what do I do",
      "Call an ambulance",
      "There's a fire in my kitchen",
      "car accident on Sheikh Zayed Road, someone is bleeding badly",
      "what is the police number in dubai",
      "my child is choking",
      "emergency!",
      "أحتاج إسعاف بسرعة",
      "يوجد حريق في الشقة",
      "ما رقم الشرطة في دبي",
    )) assertTrue(q, Emergency.urgent(q))
  }

  @Test
  fun everydayQuestionsAreNotUrgent() {
    for (q in listOf(
      "how much should I keep in an emergency fund",
      "where is the emergency exit sign rule for offices",
      "write a poem about fire and ice",
      "summarise this article about stroke rates in tennis",
      "how do I get a police clearance certificate",
      "fire my employee politely",
      "ما هي أفضل مطاعم دبي",
    )) assertFalse(q, Emergency.urgent(q))
  }

  @Test
  fun uaeNumbersOnlyInTheUae() {
    assertEquals(listOf("999", "998", "997", "996"), Emergency.lines("ae").map { it.number })
    assertTrue(Emergency.lines("US").isEmpty())
    assertTrue(Emergency.lines(null).isEmpty())
  }

  @Test
  fun dialNeverCalls() {
    assertEquals("android.intent.action.DIAL", Emergency.dial("999").action)
  }
}
