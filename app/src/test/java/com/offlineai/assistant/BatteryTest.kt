package com.offlineai.assistant

import com.offlineai.assistant.model.Battery
import com.offlineai.assistant.model.Battery.Notice
import com.offlineai.assistant.model.Battery.Power
import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryTest {
  @Test fun lowBatteryShowsOnlyWhenNotCharging() {
    assertEquals(Notice.LOW, Battery.notice(Power(15, charging = false, saver = false)))
    assertEquals(Notice.LOW, Battery.notice(Power(3, charging = false, saver = true)))
    assertEquals(Notice.NONE, Battery.notice(Power(10, charging = true, saver = false)))
    assertEquals(Notice.NONE, Battery.notice(Power(16, charging = false, saver = false)))
  }

  @Test fun batterySaverShowsWhenNotLowAndNotCharging() {
    assertEquals(Notice.SAVER, Battery.notice(Power(60, charging = false, saver = true)))
    assertEquals(Notice.NONE, Battery.notice(Power(60, charging = true, saver = true)))
  }

  @Test fun anUnknownLevelIsNotLow() {
    assertEquals(Notice.NONE, Battery.notice(Power(-1, charging = false, saver = false)))
  }
}
