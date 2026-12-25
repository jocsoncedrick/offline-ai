package com.offlineai.assistant

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.llm.FullPrecision
import com.offlineai.assistant.model.ModelStore
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FullPrecisionTest {
  private val prefs =
    ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("engine_test", Context.MODE_PRIVATE)

  /** The app as it is after a restart, at version [version]. */
  private fun app(version: Int = 5) = FullPrecision(prefs, version)

  @Test fun fullPrecisionComesFirstWithHalfAsTheWayBack() {
    assertEquals(listOf(true, false), FullPrecision.attempts(true))
    assertEquals(listOf(false), FullPrecision.attempts(false))
    assertTrue(app().shouldTry("e4b"))
  }

  @Test fun aPhoneThatCantDoItIsLeftAloneUntilTheNextUpdate() {
    app().failed("e4b")
    assertFalse(app().shouldTry("e4b"))
    assertTrue("another model may still manage it", app().shouldTry("e2b"))
    assertTrue("a new version may bring a new engine", app(6).shouldTry("e4b"))
  }

  @Test fun closingSuddenlyTwiceInARowCountsAsNotWorking() {
    app().trying("e4b")
    assertTrue(app().shouldTry("e4b"))
    app().trying("e4b")
    assertFalse(app().shouldTry("e4b"))
  }

  @Test fun anAnswerInBetweenClearsTheSlate() {
    app().trying("e4b")
    assertTrue(app().shouldTry("e4b"))
    app().worked("e4b")
    assertTrue(app().works("e4b"))
    app().trying("e4b")
    assertTrue(app().shouldTry("e4b"))
  }

  @Test fun startingWithoutTroubleNeverCountsAgainstIt() {
    repeat(5) {
      assertTrue(app().shouldTry("e4b"))
      app().trying("e4b")
      app().survived("e4b")
    }
    assertFalse("nothing was written yet", app().works("e4b"))
  }

  @Test fun shortOfMemoryIsForgivenOnce() {
    app().ranOutOfMemory("e4b")
    assertTrue(app().shouldTry("e4b"))
    app().ranOutOfMemory("e4b")
    assertFalse(app().shouldTry("e4b"))
  }

  @Test fun tryingTheFastModeAgainForgetsWhatHappened() {
    prefs.edit().putBoolean("faster_answers", true).commit()
    app().failed("e4b")
    app().forget()
    assertTrue(app().shouldTry("e4b"))
    assertTrue("other settings stay", prefs.getBoolean("faster_answers", false))
  }

  @Test fun onlyTheEnginesOwnFilesAreCleared() {
    val dir = Files.createTempDirectory("models").toFile()
    val model = File(dir, "gemma-4-E4B-it.litertlm")
    val keep = listOf(model, File(dir, "gemma-4-E4B-it.litertlm.part"), File(dir, "gemma-4-E2B-it.litertlm"), File(dir, "gemma-4-E2B-it.litertlm_7.bin"))
    val made = listOf(File(dir, "gemma-4-E4B-it.litertlm_7.mldrift_program_cache.bin"), File(dir, "gemma-4-E4B-it.litertlm.xnnpack_cache"))
    val full = File(ModelStore.fullPrecisionFolder(model).apply { mkdirs() }, made[0].name)
    (keep + made + full).forEach { it.writeText("x") }
    ModelStore.clearSpeedUpFiles(model, dir)
    assertTrue(keep.all { it.exists() })
    assertTrue(made.none { it.exists() })
    assertTrue("full precision keeps its own", full.exists())
    ModelStore.clearSpeedUpFiles(model, ModelStore.fullPrecisionFolder(model))
    assertFalse(full.exists())
    ModelStore.clearSpeedUpFiles(model, File(dir, "missing"))
  }

  /** A phone whose graphics chip can't run the model would otherwise make about 1 GB again at every start. */
  @Test fun theProcessorsFilesStayWhenRoomIsMadeForFullPrecision() {
    val dir = Files.createTempDirectory("models").toFile()
    val model = File(dir, "gemma-4-E2B-it.litertlm")
    val processors = listOf("_7.xnnpack_cache", "_7.vision_encoder.xnnpack_cache").map { File(dir, model.name + it) }
    val graphics = File(dir, model.name + "_7.mldrift_program_cache.bin")
    (processors + model + graphics).forEach { it.writeText("x") }
    ModelStore.clearSpeedUpFiles(model, dir, keepProcessors = true)
    assertTrue(model.exists() && processors.all { it.exists() })
    assertFalse(graphics.exists())
  }
}
