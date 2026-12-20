package com.offlineai.assistant

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class WhatsNewTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun freshInstallNeverSeesIt() {
    assertFalse(WhatsNew.shouldShow(context))
    assertFalse(WhatsNew.shouldShow(context))
  }

  @Test
  fun olderSeenVersionShowsUntilDismissed() {
    context.getSharedPreferences("whats_new", Context.MODE_PRIVATE).edit().putInt("seen", WhatsNew.VERSION - 1).commit()
    assertTrue(WhatsNew.shouldShow(context))
    WhatsNew.markSeen(context)
    assertFalse(WhatsNew.shouldShow(context))
  }

  @Test
  fun hasItems() {
    assertTrue(WhatsNew.ITEMS.size in 3..10)
  }
}
