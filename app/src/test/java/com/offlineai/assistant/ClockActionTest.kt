package com.offlineai.assistant

import android.app.Application
import android.provider.AlarmClock
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.chat.ClockAction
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
class ClockActionTest {
  @Test fun readsATimer() {
    val t = ClockAction.parse("timer", "Eggs", seconds = 600)!!
    assertTrue(t.isTimer)
    assertEquals("10:00", t.timeText())
    assertEquals("1:30:00", ClockAction.parse("timer", seconds = 5400)!!.timeText())
    assertEquals("0:45", ClockAction.parse("Timer", seconds = 45)!!.timeText())
  }

  @Test fun readsAnAlarm() {
    val a = ClockAction.parse("alarm", "Gym", time = "6:30")!!
    assertFalse(a.isTimer)
    assertEquals(6, a.hour)
    assertEquals(30, a.minute)
    assertEquals("06:30", a.timeText())
    assertEquals("21:05", ClockAction.parse("alarm", time = "21.05")!!.timeText())
  }

  @Test fun refusesWhatMakesNoSense() {
    assertNull(ClockAction.parse("timer", seconds = 0))
    assertNull(ClockAction.parse("timer", seconds = 25 * 3600))
    assertNull(ClockAction.parse("alarm", time = "25:00"))
    assertNull(ClockAction.parse("alarm", time = "tomorrow"))
    assertNull(ClockAction.parse("stopwatch", seconds = 60))
  }

  @Test fun timerIntentFillsTheClockApp() {
    val i = ClockAction.parse("timer", "Eggs", seconds = 600)!!.intent()
    assertEquals(AlarmClock.ACTION_SET_TIMER, i.action)
    assertEquals(600, i.getIntExtra(AlarmClock.EXTRA_LENGTH, 0))
    assertEquals("Eggs", i.getStringExtra(AlarmClock.EXTRA_MESSAGE))
    assertFalse(i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, true))
  }

  @Test fun alarmIntentFillsTheClockApp() {
    val i = ClockAction.parse("alarm", time = "06:30")!!.intent()
    assertEquals(AlarmClock.ACTION_SET_ALARM, i.action)
    assertEquals(6, i.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
    assertEquals(30, i.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
    assertFalse(i.hasExtra(AlarmClock.EXTRA_MESSAGE))
    assertFalse(i.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, true))
  }

  @Test fun theToolKeepsTheTimerAndSaysItIsNotStartedYet() {
    val got = mutableListOf<ClockAction>()
    val keep: (ClockAction) -> Boolean = { got.add(it) }
    val ok = JSONObject(ClockAction.handle("""{"kind":"timer","minutes":0.5,"label":"Tea"}""", keep))
    assertTrue(ok.getString("result").contains("not set yet"))
    assertEquals(30, got.single().seconds)
    val bad = JSONObject(ClockAction.handle("""{"kind":"alarm","time":"soon"}""", keep))
    assertTrue(bad.has("error"))
    assertEquals(1, got.size)
    assertEquals(ClockAction.NAME, JSONObject(ClockAction.DESCRIPTION).getString("name"))
  }

  @Test fun noticesTimerAndAlarmQuestions() {
    assertTrue(ClockAction.wanted("Set a timer for 10 minutes"))
    assertTrue(ClockAction.wanted("wake me at 6"))
    assertTrue(ClockAction.wanted("Alarm at 5:30 please"))
    assertTrue(ClockAction.wanted("اضبط المنبه على الساعة 6"))
    assertTrue(ClockAction.wanted("مؤقت لمدة 5 دقائق"))
    assertFalse(ClockAction.wanted("What is the capital of France?"))
  }

  @Test fun isKeptWithTheChat() {
    val m =
      ChatMessage(
        "a",
        false,
        "Done",
        1L,
        clocks = listOfNotNull(ClockAction.parse("timer", "Eggs", 600), ClockAction.parse("alarm", time = "06:30")),
      )
    val back = ChatMessage.fromJson(m.toJson())
    assertEquals(m.clocks, back.clocks)
  }
}
