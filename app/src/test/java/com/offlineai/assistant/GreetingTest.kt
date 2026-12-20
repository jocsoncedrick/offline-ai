package com.offlineai.assistant

import com.offlineai.assistant.ui.Greeting
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
  @Test
  fun greetsByFirstNameForTheTimeOfDay() {
    assertEquals("Good morning, Mark", Greeting.text(8, "Mark"))
    assertEquals("Good afternoon, Mark", Greeting.text(12, "  Mark Santos "))
    assertEquals("Good evening, Mark", Greeting.text(22, "Mark"))
    assertEquals("Hello, Mark", Greeting.text(2, "Mark"))
  }

  @Test
  fun asksHowToHelpWithoutAName() {
    assertEquals("How can I help you today?", Greeting.text(9, ""))
    assertEquals("How can I help you today?", Greeting.text(9, "   "))
  }
}
