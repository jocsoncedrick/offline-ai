package com.offlineai.assistant

import android.os.PowerManager
import com.offlineai.assistant.model.Heat
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HeatTest {
  @Test fun onlySevereHeatShowsTheNotice() {
    assertFalse(Heat.isHot(PowerManager.THERMAL_STATUS_NONE))
    assertFalse(Heat.isHot(PowerManager.THERMAL_STATUS_LIGHT))
    assertFalse(Heat.isHot(PowerManager.THERMAL_STATUS_MODERATE))
    assertTrue(Heat.isHot(PowerManager.THERMAL_STATUS_SEVERE))
    assertTrue(Heat.isHot(PowerManager.THERMAL_STATUS_SHUTDOWN))
  }

  @Test fun criticalStartsAtCritical() {
    assertFalse(Heat.isCritical(PowerManager.THERMAL_STATUS_SEVERE))
    assertTrue(Heat.isCritical(PowerManager.THERMAL_STATUS_CRITICAL))
    assertTrue(Heat.isCritical(PowerManager.THERMAL_STATUS_EMERGENCY))
  }
}
