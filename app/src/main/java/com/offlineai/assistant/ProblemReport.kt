package com.offlineai.assistant

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Notices when the app was closed by a crash, by freezing, or by the phone running out of memory
 * while it was on screen or writing an answer, and offers the details once on the next new-chat
 * screen so they can be shared. Android keeps these records itself (ApplicationExitInfo), so this
 * also catches crashes inside the AI library's own code, which Kotlin can't see.
 *
 * The details hold no chat text: only the kind of problem, the phone, the Android version, memory
 * figures and, for a Kotlin crash, the names of the code it happened in (error messages are left
 * out because they can quote what was typed).
 */
object ProblemReport {
  enum class Cause { MEMORY, CRASH, FROZE }

  data class Report(val cause: Cause, val at: Long, val details: String)

  private const val PREFS = "problem_report"
  private const val SEEN_AT = "seen_at"
  private const val TRACE = "last_crash.txt"
  private const val MAX_FRAMES = 40

  /** Saves where a Kotlin crash happened, then lets Android handle it as before. */
  fun install(context: Context) {
    val file = File(context.filesDir, TRACE)
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
      runCatching { file.writeText(trace(error)) }
      previous?.uncaughtException(thread, error)
    }
  }

  /** Where [error] happened: class names and code lines, without its message. */
  fun trace(error: Throwable): String {
    val out = StringBuilder()
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 5) {
      out.append(if (depth == 0) "" else "Caused by: ").append(current.javaClass.name).append('\n')
      for (frame in current.stackTrace.take(MAX_FRAMES)) out.append("    at ").append(frame).append('\n')
      current = current.cause?.takeIf { it !== current }
      depth++
    }
    return out.toString()
  }

  /**
   * The kind of problem for an exit [reason], or null when it isn't one worth telling about. Being
   * closed for memory only counts when the app was in use ([importance] at most a foreground
   * service, as while writing an answer); Android closes apps in the background all the time.
   */
  fun cause(reason: Int, importance: Int): Cause? =
    when (reason) {
      ApplicationExitInfo.REASON_CRASH,
      ApplicationExitInfo.REASON_CRASH_NATIVE -> Cause.CRASH
      ApplicationExitInfo.REASON_ANR -> Cause.FROZE
      ApplicationExitInfo.REASON_LOW_MEMORY ->
        if (importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) Cause.MEMORY else null
      else -> null
    }

  /** The newest problem not yet shown, or null. The first time, older problems are skipped. */
  fun latest(context: Context): Report? {
    val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (!prefs.contains(SEEN_AT)) {
      prefs.edit().putLong(SEEN_AT, System.currentTimeMillis()).apply()
      return null
    }
    val seenAt = prefs.getLong(SEEN_AT, 0L)
    val manager = context.getSystemService(ActivityManager::class.java) ?: return null
    val exits =
      runCatching { manager.getHistoricalProcessExitReasons(context.packageName, 0, 5) }.getOrNull()
        ?: return null
    for (exit in exits) {
      if (exit.timestamp <= seenAt) continue
      val cause = cause(exit.reason, exit.importance) ?: continue
      val trace = File(context.filesDir, TRACE).takeIf { cause == Cause.CRASH && it.exists() }?.let {
        runCatching { it.readText() }.getOrNull()
      }
      val details =
        details(
          cause = cause,
          at = exit.timestamp,
          appVersion = appVersion(context),
          reason = reasonName(exit.reason),
          description = exit.description,
          memoryMb = memoryMb(context),
          pssMb = exit.pss / 1024,
          rssMb = exit.rss / 1024,
          trace = trace,
        )
      return Report(cause, exit.timestamp, details)
    }
    return null
  }

  /** When Android last closed the app for memory while it was in use, or 0. */
  fun lastClosedForMemory(context: Context): Long {
    val manager = context.getSystemService(ActivityManager::class.java) ?: return 0
    val exits = runCatching { manager.getHistoricalProcessExitReasons(context.packageName, 0, 5) }.getOrNull()
    return exits.orEmpty().filter { cause(it.reason, it.importance) == Cause.MEMORY }.maxOfOrNull { it.timestamp } ?: 0
  }

  /** Puts the problem away so it isn't offered again. */
  fun dismiss(context: Context, report: Report) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(SEEN_AT, report.at).apply()
    File(context.filesDir, TRACE).delete()
  }

  fun details(
    cause: Cause,
    at: Long,
    appVersion: String,
    reason: String,
    description: String?,
    memoryMb: Long,
    pssMb: Long,
    rssMb: Long,
    trace: String?,
  ): String =
    buildString {
      append("Off-Grid AI problem report\n")
      append("What happened: ").append(
        when (cause) {
          Cause.MEMORY -> "closed because the phone ran low on memory"
          Cause.CRASH -> "closed unexpectedly (crash)"
          Cause.FROZE -> "stopped responding"
        }
      ).append('\n')
      append("When: ").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(at))).append('\n')
      append("App version: ").append(appVersion).append('\n')
      append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
      append("Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
      append("Phone memory: ").append(memoryMb).append(" MB\n")
      append("App memory when closed: ").append(pssMb).append(" MB (PSS), ").append(rssMb).append(" MB (RSS)\n")
      append("Android's reason: ").append(reason)
      if (!description.isNullOrBlank()) append(" (").append(description.take(200)).append(')')
      append('\n')
      if (!trace.isNullOrBlank()) append("\nWhere it happened:\n").append(trace.take(8000))
    }

  private fun reasonName(reason: Int): String =
    when (reason) {
      ApplicationExitInfo.REASON_CRASH -> "CRASH"
      ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
      ApplicationExitInfo.REASON_ANR -> "ANR"
      ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
      else -> reason.toString()
    }

  private fun appVersion(context: Context): String =
    runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${info.longVersionCode})"
      }
      .getOrDefault("unknown")

  private fun memoryMb(context: Context): Long {
    val info = ActivityManager.MemoryInfo()
    context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info)
    return info.totalMem / (1024 * 1024)
  }
}
