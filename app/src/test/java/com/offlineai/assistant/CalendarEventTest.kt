package com.offlineai.assistant

import android.app.Application
import android.content.Intent
import android.provider.CalendarContract
import com.offlineai.assistant.chat.CalendarEvent
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.CalendarRequests
import java.time.ZoneId
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CalendarEventTest {
  private val dubai = ZoneId.of("Asia/Dubai")

  @Test
  fun readsWhatTheAiAsksFor() {
    val e = CalendarEvent.parse(" Dentist ", "2026-12-22 9:30", 45, "Jumeirah clinic")!!
    assertEquals("Dentist", e.title)
    assertEquals("2026-12-22T09:30", e.start)
    assertFalse(e.allDay)
    assertEquals(45, e.minutes)
    val day = CalendarEvent.parse("Pay the rent", "2027-01-01")!!
    assertTrue(day.allDay)
  }

  @Test
  fun turnsDownWhatIsNotARealDate() {
    assertNull(CalendarEvent.parse("", "2026-12-22"))
    assertNull(CalendarEvent.parse("Call", "tomorrow"))
    assertNull(CalendarEvent.parse("Call", "2026-02-30"))
    assertNull(CalendarEvent.parse("Call", "2026-12-22 25:00"))
  }

  @Test
  fun opensTheCalendarWithTheDetailsFilledIn() {
    val e = CalendarEvent.parse("Dentist", "2026-12-22T10:00", 30, "Clinic", "Bring the card")!!
    val i = e.insertIntent(dubai)
    assertEquals(Intent.ACTION_INSERT, i.action)
    assertEquals(CalendarContract.Events.CONTENT_URI, i.data)
    assertEquals("Dentist", i.getStringExtra(CalendarContract.Events.TITLE))
    assertEquals("Clinic", i.getStringExtra(CalendarContract.Events.EVENT_LOCATION))
    assertEquals("Bring the card", i.getStringExtra(CalendarContract.Events.DESCRIPTION))
    // 10:00 in Dubai is 06:00 UTC.
    assertEquals(1_797_919_200_000L, i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
    assertEquals(30 * 60_000L, i.getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME, 0) - i.getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, 0))
    assertFalse(i.hasExtra(CalendarContract.EXTRA_EVENT_ALL_DAY))
    val day = CalendarEvent.parse("Rent", "2027-01-01")!!.insertIntent(dubai)
    assertTrue(day.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
  }

  @Test
  fun showsTheDayInWesternDigitsInArabicToo() {
    val e = CalendarEvent.parse("Dentist", "2026-12-22 10:00")!!
    assertEquals("Tue 22 Dec 2026, 10:00", e.whenText(Locale.ENGLISH))
    val ar = e.whenText(Locale.forLanguageTag("ar"))
    assertTrue(ar, ar.contains("22") && ar.contains("2026") && ar.contains("10:00"))
  }

  @Test
  fun isOfferedOnlyWhenTheMessageIsAboutTheCalendar() {
    assertTrue(CalendarEvent.wanted("Remind me to call mum on Friday at 6"))
    assertTrue(CalendarEvent.wanted("Put the dentist appointment in my calendar"))
    assertTrue(CalendarEvent.wanted("ذكرني بموعد الطبيب يوم الأحد"))
    assertFalse(CalendarEvent.wanted("What is the capital of France?"))
  }

  @Test
  fun theToolKeepsTheEventAndSaysItIsNotSavedYet() {
    val got = mutableListOf<CalendarEvent>()
    val keep: (CalendarEvent) -> Boolean = { got.add(it) }
    val ok = JSONObject(CalendarRequests.handle("""{"title":"Dentist","start":"2026-12-22 10:00"}""", keep))
    assertTrue(ok.getString("result").contains("not in the calendar yet"))
    assertEquals(1, got.size)
    val bad = JSONObject(CalendarRequests.handle("""{"title":"Dentist","start":"next week"}""", keep))
    assertTrue(bad.has("error"))
    assertEquals(1, got.size)
    assertEquals(CalendarRequests.NAME, JSONObject(CalendarRequests.DESCRIPTION).getString("name"))
  }

  @Test
  fun eventsAreSavedWithTheChat() {
    val m = ChatMessage("a", false, "Done", 1L, events = listOf(CalendarEvent.parse("Dentist", "2026-12-22 10:00", place = "Clinic")!!))
    assertEquals(m, ChatMessage.fromJson(m.toJson()))
    assertEquals(emptyList<CalendarEvent>(), ChatMessage.fromJson(ChatMessage("b", false, "x", 1L).toJson()).events)
  }
}
