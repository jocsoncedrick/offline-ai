package com.offlineai.assistant

import android.graphics.Bitmap
import android.os.Build
import android.os.Debug
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.offlineai.assistant.chat.ChatMessage
import com.offlineai.assistant.download.DownloadState
import com.offlineai.assistant.download.Downloads
import com.offlineai.assistant.llm.LlmEngine
import com.offlineai.assistant.model.Device
import com.offlineai.assistant.model.Models
import com.offlineai.assistant.ui.MESSAGE_BOX_TAG
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app with the real AI model on a virtual phone (see .github/workflows/real-ai-test.yml). It
 * downloads Gemma 4 E2B the way a person would, starts it and asks questions whose figures are
 * known. Skipped unless asked for with "-e realAi true", because the model is 2.6 GB.
 *
 * The model is wrong now and then, so a wrong figure is reported and not failed on. The test fails
 * when the app can't download the model, start it, answer a plain question or stop.
 */
@RunWith(AndroidJUnit4::class)
class RealAiTest {
  @get:Rule(order = 0) val permissions: org.junit.rules.TestRule = allowNotifications()

  @get:Rule(order = 1) val compose = createEmptyComposeRule()

  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val app: OfflineAiApp
    get() = instrumentation.targetContext.applicationContext as OfflineAiApp

  private val results by lazy { File(app.getExternalFilesDir(null), "real-ai").apply { mkdirs() } }
  private var scenario: ActivityScenario<MainActivity>? = null

  @Before
  fun onlyWhenAskedFor() {
    assumeTrue(InstrumentationRegistry.getArguments().getString("realAi") == "true")
  }

  @Test
  fun downloadsStartsAnswersAndStops() {
    report(
      "Android ${Build.VERSION.RELEASE}, ${Device.totalRamBytes(app) / 1_000_000} MB of memory, " +
        "room for ${app.engine.contextTokens} tokens"
    )
    open(think = false)
    download()
    start("first start")
    picture("1-ready")

    val questions = JSONArray(shell("cat /data/local/tmp/questions.json"))
    val unanswered = mutableListOf<String>()
    for (think in listOf(false, true)) {
      for (i in 0 until questions.length()) {
        val question = questions.getJSONObject(i)
        // Copying a long list needs the room that the reasoning would take.
        if (think && question.getString("id") == "invoices") continue
        if (!ask(question, think) && !think) unanswered += question.getString("id")
      }
    }
    report("memory in use after the answers: ${memoryMb()} MB")

    stop("once it is writing", afterMs = 45_000)
    stop("straight after sending", afterMs = 0)

    val made = speedUpFiles()
    runBlocking { app.engine.unload() }
    app.loadModel()
    start("second start")
    // They are about 1 GB, so making them again at every start would be slow and wear the storage.
    assertEquals("The engine's speed-up files were made again", made, speedUpFiles())
    report("the ${made.size} speed-up files were used again")
    open(think = false)
    send(AFTER_RESTART)
    report("after starting again: ${oneLine(answerTo(AFTER_RESTART).text)}")
    assertTrue("No answer to: $unanswered", unanswered.isEmpty())
  }

  /** Gets the model as the setup screen does, unless an earlier run of this test already has. */
  private fun download() {
    if (app.modelStore.isInstalled(Models.E2B)) return
    val began = System.currentTimeMillis()
    Downloads.start(app, Models.E2B, allowMobileData = true)
    waitFor("the download", minutes = 40) {
      val state = runBlocking { Downloads.observe(app, app.modelStore, Models.E2B).first() }
      if (state is DownloadState.Failed) throw AssertionError("The download failed: ${state.error}")
      app.modelStore.isInstalled(Models.E2B)
    }
    report("downloaded and its fingerprint checked in ${since(began)} s")
  }

  private fun start(which: String) {
    val began = System.currentTimeMillis()
    waitFor("the model to start", minutes = 20) {
      app.engine.state.value.let { it is LlmEngine.State.Ready || it is LlmEngine.State.Failed }
    }
    val state = app.engine.state.value
    report(
      "$which: $state, full precision on the graphics chip: ${app.engine.fullPrecisionInUse}, " +
        "${since(began)} s, memory ${memoryMb()} MB"
    )
    assertTrue("The model did not start: $state", state is LlmEngine.State.Ready)
  }

  /** The files the engine made next to the model or for full precision, and when it wrote them. */
  private fun speedUpFiles(): Map<String, Long> =
    app.modelStore.dir.walkTopDown()
      .filter { it.isFile && it != app.modelStore.file(Models.E2B) }
      .associate { it.relativeTo(app.modelStore.dir).path to it.lastModified() }

  /** Asks one question in a new chat and reports how many of its figures came back right. */
  private fun ask(question: JSONObject, think: Boolean): Boolean {
    val name = "${question.getString("id")}, think harder ${if (think) "on" else "off"}"
    open(think)
    val began = System.currentTimeMillis()
    send(question.getString("question"))
    val answer = answerTo(question.getString("question"))
    val figures = question.getJSONArray("want")
    val right =
      (0 until figures.length()).count { n ->
        val ways = figures.getJSONArray(n)
        (0 until ways.length()).any { holds(answer.text, ways.getString(it)) }
      }
    report(
      "$name: $right of ${figures.length()} figures right${if (answer.isError) ", NOT ANSWERED" else ""}, " +
        "${since(began)} s, ${answer.speed}, reasoning ${answer.thought.length} characters, " +
        "calculator ${answer.calculations}, answer: ${oneLine(answer.text)}"
    )
    picture("2-${question.getString("id")}-${if (think) "think" else "plain"}")
    return !answer.isError
  }

  /** Presses Stop part-way through a long answer and reports how soon it stopped. */
  private fun stop(whenPressed: String, afterMs: Long) {
    open(think = false)
    send(STORY)
    val button = hasContentDescription("Stop answering")
    waitFor("the Stop button", minutes = 3) { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
    Thread.sleep(afterMs)
    val pressed = System.currentTimeMillis()
    compose.onNode(button).performClick()
    val answer = answerTo(STORY)
    report("Stop pressed $whenPressed: stopped in ${since(pressed)} s, answer: ${oneLine(answer.text).take(200)}")
    assertTrue("Stop was not noted on the answer", answer.stopped)
  }

  /** Opens the app on a new chat. The model stays loaded, since the app is only gone for a moment. */
  private fun open(think: Boolean) {
    scenario?.close()
    app.getSharedPreferences("chat_options", 0).edit().putBoolean("think_harder", think).putBoolean("web_search", false).commit()
    app.webSettings.setAuto(false)
    scenario = ActivityScenario.launch(MainActivity::class.java)
    compose.waitForIdle()
  }

  private fun send(text: String) {
    val box = hasTestTag(MESSAGE_BOX_TAG)
    waitFor("the message box", minutes = 3) { compose.onAllNodes(box).fetchSemanticsNodes().isNotEmpty() }
    compose.onNode(box).performTextInput(text)
    val button = hasContentDescription("Send") and isEnabled()
    waitFor("the Send button", minutes = 3) { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
    compose.onNode(button).performClick()
  }

  /** Waits for the finished answer to [question] and reads it from the saved chat. */
  private fun answerTo(question: String): ChatMessage {
    var found: ChatMessage? = null
    waitFor("an answer to \"${question.take(40)}\"", minutes = 25) {
      val chat =
        runBlocking {
          app.chats.loadSummaries()
          app.chats.summaries.value.maxByOrNull { it.updatedAt }?.let { app.chats.load(it.id) }
        }
      val messages = chat?.messages.orEmpty()
      found =
        messages.lastOrNull()?.takeIf {
          !it.fromUser && messages.size >= 2 && messages[messages.size - 2].text.trim() == question.trim()
        }
      found != null && app.answers.running.value == 0
    }
    return found!!
  }

  /** True when [answer] holds [figure] on its own, and not as part of a longer number. */
  private fun holds(answer: String, figure: String): Boolean {
    val plain = StringBuilder()
    for (c in answer) {
      plain.append(
        when (c) {
          in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
          '\u066B' -> '.'
          '\u066C' -> ','
          else -> c
        }
      )
    }
    val whole = figure.substringBefore('.')
    val part = figure.substringAfter('.', "").trimEnd('0')
    val end = if (part.isEmpty()) "(?:\\.0+)?" else "\\." + part + "0*"
    val joined = plain.toString().replace(Regex("(?<=\\d),(?=\\d{3}(?!\\d))"), "")
    return Regex("(?<![\\d.])$whole$end(?!\\.?\\d)").containsMatchIn(joined)
  }

  private fun waitFor(what: String, minutes: Int, check: () -> Boolean) {
    val end = System.currentTimeMillis() + minutes * 60_000L
    while (System.currentTimeMillis() < end) {
      // The test drives the screen's clock, so the screen only moves on when it is asked to. While
      // the model uses the whole processor the screen may be too slow to settle, which is no failure.
      runCatching { compose.waitForIdle() }
      if (check()) return
      Thread.sleep(500)
    }
    picture("waited-too-long")
    throw AssertionError("Waited $minutes minutes for $what; the engine was ${app.engine.state.value}")
  }

  private fun since(start: Long) = (System.currentTimeMillis() - start) / 1000

  private fun memoryMb() = Debug.getPss() / 1024

  private fun oneLine(text: String) = text.replace("\n", " / ").take(900)

  private fun shell(command: String): String =
    ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use {
      it.readBytes().decodeToString()
    }

  private fun report(line: String) {
    Log.i("RealAi", line)
    File(results, "report.txt").appendText(line + "\n")
  }

  private fun picture(name: String) {
    runCatching { compose.waitForIdle() }
    val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
    File(results, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  private companion object {
    const val STORY = "Write a long story about a camel who finds a lighthouse."
    const val AFTER_RESTART = "What is 12 times 12?"
  }
}
