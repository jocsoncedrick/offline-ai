package com.offlineai.assistant.answer

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.offlineai.assistant.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the app running while an answer is written, so switching to another app does not pause
 * or end it. It shows a quiet notification and stops by itself when no answer is left.
 */
class AnswerService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var watcher: Job? = null
  private var wakeLock: PowerManager.WakeLock? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      // The Stop button on the notification. The service ends by itself once the answer stops.
      BackgroundAnswers.current?.stopFromNotification()
      // Started only to pass on Stop (the answer had already ended): nothing to keep running for.
      if (watcher?.isActive != true) stopSelf()
      return START_NOT_STICKY
    }
    val type =
      if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
    val started = runCatching {
      ServiceCompat.startForeground(this, BackgroundAnswers.WRITING_ID, notification(), type)
    }
    if (started.isFailure) {
      stopSelf()
      return START_NOT_STICKY
    }
    holdCpu()
    if (watcher?.isActive != true) {
      val running = BackgroundAnswers.current?.running
      watcher =
        scope.launch {
          running?.first { it == 0 }
          ServiceCompat.stopForeground(this@AnswerService, ServiceCompat.STOP_FOREGROUND_REMOVE)
          stopSelf()
        }
    }
    return START_NOT_STICKY
  }

  /** Keeps the processor awake if the screen turns off part-way through an answer. */
  private fun holdCpu() {
    if (wakeLock?.isHeld == true) return
    val power = getSystemService(PowerManager::class.java) ?: return
    wakeLock =
      power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "OfflineAI:answer").apply {
        setReferenceCounted(false)
        acquire(MAX_ANSWER_MS)
      }
  }

  private fun notification(): android.app.Notification {
    val words = com.offlineai.assistant.Languages.wrap(this)
    return NotificationCompat.Builder(this, BackgroundAnswers.WRITING_CHANNEL)
      .setSmallIcon(R.drawable.ic_notification_answer)
      .setContentTitle(words.getString(R.string.n_writing))
      .setContentText(words.getString(R.string.n_writing_text))
      .setContentIntent(BackgroundAnswers.openApp(this))
      .addAction(0, words.getString(R.string.n_stop), stopIntent(this))
      .setOngoing(true)
      .setSilent(true)
      .setProgress(0, 0, true)
      .setCategory(NotificationCompat.CATEGORY_PROGRESS)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
  }

  override fun onDestroy() {
    runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
    scope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_STOP = "com.offlineai.assistant.STOP_ANSWER"

    /** The notification's Stop button: tells the running service to stop the answer. */
    fun stopIntent(context: Context): android.app.PendingIntent =
      android.app.PendingIntent.getService(
        context,
        1,
        Intent(context, AnswerService::class.java).setAction(ACTION_STOP),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
      )

    /** The longest the processor is kept awake for one answer. */
    private const val MAX_ANSWER_MS = 20 * 60 * 1000L

    fun start(context: Context) {
      // Android may refuse when the app is already in the background; the answer still goes on,
      // it is just less protected.
      runCatching { ContextCompat.startForegroundService(context, Intent(context, AnswerService::class.java)) }
    }
  }
}
