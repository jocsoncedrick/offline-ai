package com.offlineai.assistant

import android.content.ComponentCallbacks2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickReturnTest {
  @Test fun theModelStaysLoadedForAMinuteInTheBackground() {
    assertEquals(60_000L, AppConfig.UNLOAD_DELAY_MS)
  }

  @Test fun aMemoryWarningInTheBackgroundUnloadsTheModel() {
    assertTrue(OfflineAiApp.shouldUnloadOnTrim(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND, false, 0, 0))
  }

  @Test fun butNotOnScreenWhileAnsweringOrWhileAPickerIsOpen() {
    val level = ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
    assertFalse(OfflineAiApp.shouldUnloadOnTrim(level, true, 0, 0))
    assertFalse(OfflineAiApp.shouldUnloadOnTrim(level, false, 1, 0))
    assertFalse(OfflineAiApp.shouldUnloadOnTrim(level, false, 0, 30_000))
    assertFalse(OfflineAiApp.shouldUnloadOnTrim(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN, false, 0, 0))
  }
}
