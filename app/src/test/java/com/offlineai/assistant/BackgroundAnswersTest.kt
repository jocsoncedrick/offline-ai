package com.offlineai.assistant

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.offlineai.assistant.answer.AnswerService
import com.offlineai.assistant.answer.BackgroundAnswers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** An answer keeps going, and says when it is ready, after the app is switched away from. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackgroundAnswersTest {
  private val context: Application = ApplicationProvider.getApplicationContext()
  private val notifications = context.getSystemService(NotificationManager::class.java)
  private var onScreen = true
  private var private = false
  private lateinit var answers: BackgroundAnswers

  @Before fun setUp() {
    shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    answers = BackgroundAnswers(context, { onScreen }, { private })
  }

  private fun shown() = shadowOf(notifications).allNotifications

  @Test fun startingAnAnswerStartsTheKeepGoingService() {
    answers.started()
    assertEquals(1, answers.running.value)
    val started = shadowOf(context).nextStartedService
    assertNotNull(started)
    assertEquals(AnswerService::class.java.name, started.component?.className)
  }

  @Test fun finishedInTheBackgroundSaysTheAnswerIsReady() {
    answers.started()
    onScreen = false
    answers.finished("**Dubai** is about 1,400 km from Muscat by road.")
    assertEquals(0, answers.running.value)
    val ready = shown().single()
    assertEquals("Your answer is ready", ready.extras.getString("android.title"))
    assertEquals("Dubai is about 1,400 km from Muscat by road.", ready.extras.getString("android.text"))
    answers.clearReady()
    assertTrue(shown().isEmpty())
  }

  @Test fun finishedOnScreenShowsNoNotification() {
    answers.started()
    answers.finished("Hello")
    assertTrue(shown().isEmpty())
  }

  @Test fun stoppedOrFailedAnswersShowNoNotification() {
    answers.started()
    onScreen = false
    answers.finished(null)
    assertTrue(shown().isEmpty())
  }

  @Test fun withTheAppLockTheNotificationHidesTheAnswer() {
    private = true
    onScreen = false
    answers.started()
    answers.finished("Your salary review is on Thursday.")
    assertEquals("Open Off-Grid AI to read it.", shown().single().extras.getString("android.text"))
  }

  @Test fun previewIsShortAndPlain() {
    val long = "word ".repeat(100)
    val preview = BackgroundAnswers.preview(long)
    assertTrue(preview.length <= 161)
    assertTrue(preview.endsWith("…"))
    assertEquals("A list: one two", BackgroundAnswers.preview("## A list:\n- one\n- two"))
  }

  @Test fun serviceShowsAQuietNotificationAndStopsWhenTheAnswerEnds() {
    answers.started()
    val controller = Robolectric.buildService(AnswerService::class.java).create().startCommand(0, 1)
    val service = controller.get()
    val notification = shadowOf(service).lastForegroundNotification
    assertNotNull(notification)
    assertEquals("Writing your answer", notification!!.extras.getString("android.title"))
    assertTrue(!shadowOf(service).isStoppedBySelf)

    answers.finished(null)
    ShadowLooper.idleMainLooper()
    assertTrue(shadowOf(service).isStoppedBySelf)
    controller.destroy()
  }

  @Test fun countNeverGoesBelowZero() {
    answers.finished(null)
    assertEquals(0, answers.running.value)
    assertNull(shown().firstOrNull())
  }

  @Test fun notificationStopButtonStopsTheAnswer() {
    var stops = 0
    answers.started(stop = { stops++ })
    answers.stopFromNotification()
    assertEquals(1, stops)
    answers.finished(null)
    // Once nothing is being written, the button does nothing.
    answers.stopFromNotification()
    assertEquals(1, stops)
  }

  @Test fun stopIntentGoesToTheService() {
    val intent = shadowOf(AnswerService.stopIntent(context)).savedIntent
    assertEquals(AnswerService.ACTION_STOP, intent.action)
    assertEquals(AnswerService::class.java.name, intent.component?.className)
  }

  @Test fun remembersWhichChatIsBeingAnsweredAndSaysWhenItEnds() = kotlinx.coroutines.runBlocking {
    val ended = mutableListOf<String>()
    val listening = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
      answers.finishedChats.collect { ended.add(it) }
    }
    answers.started("chat-1")
    assertEquals("chat-1", answers.answeringChat.value)
    answers.finished("Done", "chat-1")
    kotlinx.coroutines.yield()
    assertNull(answers.answeringChat.value)
    assertEquals(listOf("chat-1"), ended)
    listening.cancel()
  }
}
