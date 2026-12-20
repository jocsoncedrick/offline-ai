package com.offlineai.assistant.download

import kotlin.math.ceil

/** How long a download has left, worked out from how fast it has been going. */
object DownloadEta {
  /**
   * The download speed in bytes a second, smoothed so one slow or fast moment doesn't make the
   * estimate jump. Returns [previous] unchanged when the two readings are too close together.
   */
  fun speed(previous: Double?, doneBefore: Long, timeBefore: Long, doneNow: Long, timeNow: Long): Double? {
    val ms = timeNow - timeBefore
    if (ms < 500 || doneNow < doneBefore) return previous
    val now = (doneNow - doneBefore) * 1000.0 / ms
    return if (previous == null) now else previous * 0.7 + now * 0.3
  }

  /** "About 12 minutes left" and so on, or null while the speed isn't known yet. */
  /** Whole minutes left, rounded up, 0 for under a minute, or null before the speed is known. */
  fun minutesLeft(remaining: Long, bytesPerSecond: Double?): Long? {
    if (bytesPerSecond == null || bytesPerSecond < 1.0) return null
    if (remaining <= 0) return null
    val seconds = remaining / bytesPerSecond
    if (seconds < 60) return 0
    return ceil(seconds / 60).toLong()
  }

  fun text(remaining: Long, bytesPerSecond: Double?): String? {
    if (bytesPerSecond == null || bytesPerSecond < 1.0) return null
    if (remaining <= 0) return null
    val seconds = remaining / bytesPerSecond
    if (seconds < 60) return "Less than a minute left"
    val minutes = ceil(seconds / 60).toLong()
    if (minutes < 60) return if (minutes == 1L) "About 1 minute left" else "About $minutes minutes left"
    if (minutes >= 24 * 60) return "More than a day left"
    val hours = minutes / 60
    val rest = minutes % 60
    val h = if (hours == 1L) "1 hour" else "$hours hours"
    return when (rest) {
      0L -> "About $h left"
      1L -> "About $h 1 minute left"
      else -> "About $h $rest minutes left"
    }
  }
}
