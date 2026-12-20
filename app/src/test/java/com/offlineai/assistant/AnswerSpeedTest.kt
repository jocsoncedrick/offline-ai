package com.offlineai.assistant

import com.offlineai.assistant.chat.AnswerSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AnswerSpeedTest {
  private val second = 1_000_000_000L

  @Test
  fun measuresWholeAnswerFirstWordsAndWords() {
    val speed = AnswerSpeed.measure(0, 2 * second, 6 * second, "The Burj Khalifa is 828 metres tall.")!!
    assertEquals(6.0, speed.seconds, 0.001)
    assertEquals(2.0, speed.firstWordsSeconds, 0.001)
    assertEquals(7, speed.words)
    assertEquals(1.75, speed.wordsPerSecond, 0.001)
  }

  @Test
  fun noFirstWordsMeansTheWholeWait() {
    val speed = AnswerSpeed.measure(0, 0L - 1, 3 * second, "")!!
    assertEquals(3.0, speed.firstWordsSeconds, 0.001)
    assertEquals(0.0, speed.wordsPerSecond, 0.001)
  }

  @Test
  fun countsArabicWordsAndSkipsMarks() {
    val speed = AnswerSpeed.measure(0, second, 3 * second, "مرحبا بك في دبي - **أهلا**")!!
    assertEquals(5, speed.words)
  }

  @Test
  fun survivesSavingAndLoading() {
    val speed = AnswerSpeed(4.5, 1.2, 40)
    assertEquals(speed, AnswerSpeed.fromJson(speed.toJson()))
    assertNull(AnswerSpeed.fromJson(null))
    assertNull(AnswerSpeed.measure(5, 5, 5, "x"))
    assertEquals("4.5", AnswerSpeed.number(4.5))
  }
}
