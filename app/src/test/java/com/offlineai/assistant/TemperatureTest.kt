package com.offlineai.assistant

import com.offlineai.assistant.chat.QuickAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemperatureTest {
  @Test
  fun jobsThatKeepToTheTextAreSteadier() {
    for (a in listOf(QuickAction.GRAMMAR, QuickAction.TRANSLATE, QuickAction.TODO, QuickAction.MEETING, QuickAction.SUMMARISE, QuickAction.MATH)) {
      assertEquals(a.name, AppConfig.STEADY_TEMPERATURE, a.temperature, 0.0)
    }
    for (a in listOf(QuickAction.EMAIL, QuickAction.REPLY, QuickAction.REWRITE, QuickAction.EXPLAIN)) {
      assertEquals(a.name, AppConfig.TEMPERATURE, a.temperature, 0.0)
    }
    assertTrue(AppConfig.STEADY_TEMPERATURE < AppConfig.TEMPERATURE)
  }
}
