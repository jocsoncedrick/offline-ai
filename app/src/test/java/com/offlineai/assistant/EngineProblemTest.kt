package com.offlineai.assistant

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.offlineai.assistant.download.DownloadEta
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.ui.engineProblemRes
import com.offlineai.assistant.ui.etaText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class EngineProblemTest {
  private val res get() = ApplicationProvider.getApplicationContext<Application>().resources

  private fun problem(state: LlmEngine.State.Failed) = res.getString(engineProblemRes(state))

  @Test fun recognisesABrokenModelFile() {
    assertTrue(LlmEngine.looksLikeDamagedFile("Failed to create engine: INVALID_ARGUMENT: Invalid magic number or failed to read: x"))
    assertTrue(LlmEngine.looksLikeDamagedFile("Unexpected end of file while reading"))
    assertFalse(LlmEngine.looksLikeDamagedFile("Failed to create engine: INTERNAL: GPU delegate"))
    assertFalse(LlmEngine.looksLikeDamagedFile(null))
  }

  @Test fun explainsEachProblemPlainly() {
    val damaged = problem(LlmEngine.State.Failed(false, "Invalid magic number", damaged = true))
    assertTrue(damaged.contains("Download it again"))
    val missing = problem(LlmEngine.State.Failed(false, "The model file is missing.", damaged = true))
    assertTrue(missing.contains("Download it again"))
    val other = problem(LlmEngine.State.Failed(false, "Failed to create engine: INTERNAL"))
    assertFalse(other.contains("INTERNAL"))
    assertTrue(problem(LlmEngine.State.Failed(true, "oom")).contains("free memory"))
  }

  @Test
  @Config(qualifiers = "ar")
  fun explainsInArabic() {
    assertTrue(problem(LlmEngine.State.Failed(false, "Invalid magic number", damaged = true)).contains("تالفًا"))
  }

  @Test fun minutesLeftForTheDownload() {
    assertNull(DownloadEta.minutesLeft(1000, null))
    assertEquals(0L, DownloadEta.minutesLeft(1000, 100.0))
    assertEquals(2L, DownloadEta.minutesLeft(6100, 100.0))
  }

  @Test
  @Config(qualifiers = "ar")
  fun arabicPluralsForMinutes() {
    assertEquals("دقيقتان", res.getQuantityString(R.plurals.eta_minutes, 2, "2"))
    assertEquals("5 دقائق", res.getQuantityString(R.plurals.eta_minutes, 5, "5"))
    assertEquals("12 دقيقة", res.getQuantityString(R.plurals.eta_minutes, 12, "12"))
  }

  @Test fun timeLeftInEnglish() {
    assertEquals("Less than a minute left", etaText(res, 0))
    assertEquals("About 1 minute left", etaText(res, 1))
    assertEquals("About 2 hours 5 minutes left", etaText(res, 125))
    assertEquals("More than a day left", etaText(res, 2000))
  }

  @Test
  @Config(qualifiers = "ar")
  fun timeLeftInArabic() {
    assertEquals("الوقت المتبقي ساعتان و5 دقائق تقريبًا", etaText(res, 125))
  }
}
