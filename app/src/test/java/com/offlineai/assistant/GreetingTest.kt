package com.offlineai.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.offlineai.assistant.ui.Greeting
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class GreetingTest {
  private val res get() = ApplicationProvider.getApplicationContext<Application>().resources

  @Test
  fun greetsByFirstNameForTheTimeOfDay() {
    assertEquals("Good morning, Mark", Greeting.text(res, 8, "Mark"))
    assertEquals("Good afternoon, Mark", Greeting.text(res, 12, "  Mark Santos "))
    assertEquals("Good evening, Mark", Greeting.text(res, 22, "Mark"))
    assertEquals("Hello, Mark", Greeting.text(res, 2, "Mark"))
  }

  @Test
  fun asksHowToHelpWithoutAName() {
    assertEquals("How can I help you today?", Greeting.text(res, 9, ""))
    assertEquals("How can I help you today?", Greeting.text(res, 9, "   "))
  }

  @Test
  @Config(qualifiers = "ar")
  fun greetsInArabic() {
    assertEquals("صباح الخير يا Mark", Greeting.text(res, 8, "Mark"))
    assertEquals("كيف يمكنني مساعدتك اليوم؟", Greeting.text(res, 9, ""))
  }
}
