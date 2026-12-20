package com.offlineai.assistant.ui

import com.offlineai.assistant.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePickerTest {
  @Test fun quickSwitchGoesToTheOtherColours() {
    assertEquals(ThemeMode.LIGHT, ThemeMode.DARK.toggled(darkNow = true))
    assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.toggled(darkNow = false))
    // Following the phone: the switch picks the opposite of what is on screen now.
    assertEquals(ThemeMode.LIGHT, ThemeMode.SYSTEM.toggled(darkNow = true))
    assertEquals(ThemeMode.DARK, ThemeMode.SYSTEM.toggled(darkNow = false))
  }

  @Test fun choicesAreLightDarkSystem() {
    assertEquals(listOf("Light", "Dark", "System"), THEME_ORDER.map { it.label })
  }
}
