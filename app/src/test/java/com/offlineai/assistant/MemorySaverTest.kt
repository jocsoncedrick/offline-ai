package com.offlineai.assistant

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.llm.MemorySaver
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MemorySaverTest {
  private val prefs =
    ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("memory_test", Context.MODE_PRIVATE)

  private fun app(version: Int = 7) = MemorySaver(prefs, version)

  @Test fun startsSavingOnlyAfterThisVersionWasClosedForMemory() {
    // Closed by an older version, before this one was installed.
    assertFalse(app().shouldSave(lastClosed = 1_000))
    assertFalse(app().shouldSave(lastClosed = 1_000))
    // Closed again since: from now on, also after more starts.
    assertTrue(app().shouldSave(lastClosed = 2_000))
    assertTrue(app().shouldSave(lastClosed = 2_000))
    assertTrue(app().shouldSave(lastClosed = 0))
  }

  @Test fun aNewVersionStartsAfresh() {
    app().shouldSave(0)
    assertTrue(app().shouldSave(5_000))
    assertFalse(app(8).shouldSave(5_000))
    assertTrue(app(8).shouldSave(6_000))
  }
}
