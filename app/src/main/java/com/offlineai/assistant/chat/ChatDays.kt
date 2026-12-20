package com.offlineai.assistant.chat

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Small day headings ("Today", "Monday", "12 Dec") inside a chat that runs over more than one day. */
object ChatDays {
  /**
   * For each message that starts a new day, the heading to show above it, keyed by message id.
   * A chat that stays within one day gets no headings, so short chats look as before.
   */
  fun headings(
    messages: List<ChatMessage>,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): Map<String, String> {
    val days = messages.map { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
    if (days.distinct().size < 2) return emptyMap()
    val out = LinkedHashMap<String, String>()
    var previous: java.time.LocalDate? = null
    for ((i, message) in messages.withIndex()) {
      val day = days[i]
      if (day != previous) out[message.id] = label(message.time, now, zone)
      previous = day
    }
    return out
  }

  /** "Today", "Yesterday", a weekday within the last week, then "12 Dec", or "12 Dec 2025" for another year. */
  fun label(
    time: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): String {
    val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val ago = ChronoUnit.DAYS.between(day, today)
    return when {
      ago <= 0 -> "Today"
      ago == 1L -> "Yesterday"
      ago < 7 -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
      day.year == today.year -> day.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
      else -> day.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
    }
  }
}
