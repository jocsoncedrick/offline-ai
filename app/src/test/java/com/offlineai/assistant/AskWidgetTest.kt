package com.offlineai.assistant

import android.app.Activity
import android.app.Application
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi", application = Application::class)
class AskWidgetTest {
  private val app: Application = ApplicationProvider.getApplicationContext()

  @Test fun eachButtonOpensTheAppOnItsShortcut() {
    assertEquals(
      listOf(OfflineAiApp.SHORTCUT_NEW_CHAT, OfflineAiApp.SHORTCUT_VOICE, OfflineAiApp.SHORTCUT_RECORD),
      AskWidget.BUTTONS.map { it.second },
    )
    val i = AskWidget.intentFor(app, OfflineAiApp.SHORTCUT_VOICE)
    assertEquals(MainActivity::class.java.name, i.component!!.className)
    assertEquals(OfflineAiApp.SHORTCUT_VOICE, i.action)
  }

  @Test fun tappingTheWidgetOpensTheApp() {
    val root = AskWidget.views(app).apply(app, FrameLayout(app))
    for ((id, action) in AskWidget.BUTTONS) {
      val button = root.findViewById<View>(id)
      assertNotNull(button)
      button.performClick()
      val started = shadowOf(app).nextStartedActivity
      assertEquals(action, started.action)
    }
  }

  @Test fun picture() {
    val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    val density = activity.resources.displayMetrics.density
    val frame = LinearLayout(activity).apply {
      orientation = LinearLayout.VERTICAL
      gravity = Gravity.CENTER
      setBackgroundColor(Color.rgb(46, 107, 79))
      setPadding((16 * density).toInt(), 0, (16 * density).toInt(), 0)
    }
    val widget = AskWidget.views(activity).apply(activity, frame)
    frame.addView(widget, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (72 * density).toInt()))
    activity.setContentView(frame, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (200 * density).toInt()))
    shadowOf(android.os.Looper.getMainLooper()).idle()
    frame.captureRoboImage("build/outputs/roborazzi/38-home-screen-widget.png")
  }
}
