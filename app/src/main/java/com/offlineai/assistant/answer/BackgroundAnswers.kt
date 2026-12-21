package com.offlineai.assistant.answer

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.offlineai.assistant.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Lets an answer carry on when the person switches to another app part-way through.
 *
 * While an answer is being written, [AnswerService] runs as a foreground service with a quiet
 * notification, so Android keeps the app and its AI model running. When the answer is finished
 * and the app is not on screen, a notification says that it is ready.
 */
class BackgroundAnswers(
  private val context: Context,
  /** True while the app is on screen. */
  private val onScreen: () -> Boolean,
  /** True when answers should not be shown outside the app (app lock or hidden screens). */
  private val keepPrivate: () -> Boolean,
) {
  private val _running = MutableStateFlow(0)

  /** How many answers are being written right now. */
  val running: StateFlow<Int> = _running

  private val _answeringChat = MutableStateFlow<String?>(null)

  /** The chat whose answer is being written, so a screen opened again can show it. */
  val answeringChat: StateFlow<String?> = _answeringChat

  private val _finishedChats = MutableSharedFlow<String>(extraBufferCapacity = 8)

  /** The chat of each answer as it ends and is saved, so a screen opened since can show it. */
  val finishedChats: SharedFlow<String> = _finishedChats

  init {
    createChannels(context)
    current = this
  }

  /** Stops the answer being written; set by the screen that started it. */
  @Volatile private var stopper: (() -> Unit)? = null

  /**
   * Call when an answer starts.
   *
   * @param chatId the chat the answer goes into.
   * @param stop stops that answer, for the Stop button on the notification.
   */
  fun started(chatId: String? = null, stop: (() -> Unit)? = null) {
    if (stop != null) stopper = stop
    _answeringChat.value = chatId
    _running.update { it + 1 }
    AnswerService.start(context)
  }

  /** Stops the answer being written, from the notification. Keeps whatever was written so far. */
  fun stopFromNotification() {
    stopper?.invoke()
  }

  /**
   * Call when an answer ends, however it ends.
   *
   * @param answer the finished answer, or null when there is none to show (stopped or failed).
   * @param chatId the chat the answer was saved in.
   */
  fun finished(answer: String?, chatId: String? = null) {
    _running.update { (it - 1).coerceAtLeast(0) }
    if (_running.value == 0) {
      stopper = null
      _answeringChat.value = null
    }
    if (chatId != null) _finishedChats.tryEmit(chatId)
    if (answer != null && !onScreen()) notifyReady(answer)
  }

  /** Takes the "answer is ready" notification away, for example when the app is opened again. */
  fun clearReady() {
    NotificationManagerCompat.from(context).cancel(READY_ID)
  }

  private fun notifyReady(answer: String) {
    if (!canNotify(context)) return
    val words = com.offlineai.assistant.Languages.wrap(context)
    val text =
      if (keepPrivate()) words.getString(R.string.n_open_to_read)
      else preview(answer)
    val notification =
      NotificationCompat.Builder(context, READY_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification_answer)
        .setContentTitle(words.getString(R.string.n_ready))
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setContentIntent(openApp(context))
        .setAutoCancel(true)
        .setCategory(NotificationCompat.CATEGORY_MESSAGE)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .build()
    runCatching { NotificationManagerCompat.from(context).notify(READY_ID, notification) }
  }

  companion object {
    const val WRITING_CHANNEL = "answers_writing"
    const val READY_CHANNEL = "answers_ready"
    const val WRITING_ID = 4101
    const val READY_ID = 4102
    private const val PREVIEW_CHARS = 160

    /** The app's one instance, for [AnswerService]. */
    @Volatile
    var current: BackgroundAnswers? = null
      private set

    /** The start of an answer, on one line, for the notification. */
    fun preview(answer: String): String {
      val plain =
        answer
          .lines()
          .joinToString(" ") { it.trim().replace(Regex("^([-*+]|\\d+[.)])\\s+"), "") }
          .replace(Regex("[*_`#>]+"), "")
          .replace(Regex("\\s+"), " ")
          .trim()
      return if (plain.length <= PREVIEW_CHARS) plain
      else plain.take(PREVIEW_CHARS).substringBeforeLast(' ').trimEnd(',', '.', ';', ':') + "…"
    }

    fun canNotify(context: Context): Boolean =
      NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 ||
          ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED)

    /** Opens the app where it was left, like tapping its icon. */
    fun openApp(context: Context): PendingIntent {
      val intent =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
          ?: Intent().setPackage(context.packageName)
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
      return PendingIntent.getActivity(
        context,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    }

    private fun createChannels(context: Context) {
      val manager = context.getSystemService(NotificationManager::class.java) ?: return
      val words = com.offlineai.assistant.Languages.wrap(context)
      manager.createNotificationChannel(
        NotificationChannel(WRITING_CHANNEL, words.getString(R.string.ch_writing), NotificationManager.IMPORTANCE_LOW)
          .apply {
            description = words.getString(R.string.ch_writing_detail)
            setShowBadge(false)
          }
      )
      manager.createNotificationChannel(
        NotificationChannel(READY_CHANNEL, words.getString(R.string.ch_ready), NotificationManager.IMPORTANCE_DEFAULT)
          .apply { description = words.getString(R.string.ch_ready_detail) }
      )
    }
  }
}
