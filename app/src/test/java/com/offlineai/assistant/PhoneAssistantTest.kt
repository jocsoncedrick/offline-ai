package com.offlineai.assistant

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.ui.PhoneAssistant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PhoneAssistantTest {
  private val app: Application = ApplicationProvider.getApplicationContext()

  @Test
  fun notTheAssistantByDefault() {
    assertFalse(PhoneAssistant.isHeld(app))
  }

  @Test
  fun opensDefaultAppsScreenFirst() {
    PhoneAssistant.openSettings(app)
    val started: Intent? = shadowOf(app).nextStartedActivity
    assertEquals(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, started?.action)
  }
}
