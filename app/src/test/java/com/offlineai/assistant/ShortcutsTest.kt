package com.offlineai.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** The shortcuts shown when the app icon is pressed and held. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ShortcutsTest {
  private val context: Application = ApplicationProvider.getApplicationContext()

  @Test
  fun everyShortcutOnTheIconIsOneTheAppHandles() {
    val parser = context.resources.getXml(R.xml.shortcuts)
    val actions = mutableListOf<String>()
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
      if (parser.eventType == XmlPullParser.START_TAG && parser.name == "intent") {
        actions += parser.getAttributeValue("http://schemas.android.com/apk/res/android", "action")
      }
    }
    assertEquals(3, actions.size)
    assertTrue(actions.contains(OfflineAiApp.SHORTCUT_RECORD))
    assertEquals(OfflineAiApp.SHORTCUTS, actions.toSet())
  }
}
