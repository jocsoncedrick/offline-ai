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
    words: Words = Words.ENGLISH,
  ): Map<String, String> {
    val days = messages.map { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }
    if (days.distinct().size < 2) return emptyMap()
    val out = LinkedHashMap<String, String>()
    var previous: java.time.LocalDate? = null
    for ((i, message) in messages.withIndex()) {
      val day = days[i]
      if (day != previous) out[message.id] = label(message.time, now, zone, words)
      previous = day
    }
    return out
  }

  /** "Today", "Yesterday", a weekday within the last week, then "12 Dec", or "12 Dec 2025" for another year. */
  fun label(
    time: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
    words: Words = Words.ENGLISH,
  ): String {
    val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val ago = ChronoUnit.DAYS.between(day, today)
    return when {
      ago <= 0 -> words.today
      ago == 1L -> words.yesterday
      ago < 7 -> day.dayOfWeek.getDisplayName(TextStyle.FULL, words.locale)
      // Western digits in every language, as elsewhere in the app.
      day.year == today.year -> day.format(DateTimeFormatter.ofPattern("d MMM", words.locale))
      else -> day.format(DateTimeFormatter.ofPattern("d MMM yyyy", words.locale))
    }
  }

  /** The words for "Today" and "Yesterday", and the language for weekday and month names. */
  data class Words(val today: String, val yesterday: String, val locale: Locale) {
    companion object {
      val ENGLISH = Words("Today", "Yesterday", Locale.ENGLISH)
    }
  }
}
