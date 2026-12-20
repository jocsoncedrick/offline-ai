package com.offlineai.assistant.chat

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A chat found by a search, with a short piece of the message that matched. */
data class ChatMatch(val summary: ChatSummary, val snippet: String?)

/** Searching saved chats and sorting them under date headings in the history list. */
object ChatSearch {
  /** The chat as a search result if its title or one of its messages contains [query]. */
  fun match(chat: Chat, query: String): ChatMatch? {
    val q = query.trim()
    if (q.isEmpty()) return null
    val inTitle = chat.title.contains(q, ignoreCase = true)
    val hit = chat.messages.firstOrNull { !it.isError && it.text.contains(q, ignoreCase = true) }
    if (!inTitle && hit == null) return null
    return ChatMatch(
      ChatSummary(chat.id, chat.title, chat.updatedAt),
      hit?.let { snippet(it.text, q) },
    )
  }

  /** About [width] characters around the first place [query] appears, on one line. */
  fun snippet(text: String, query: String, width: Int = 90): String {
    val flat = text.replace("**", "").replace("`", "").replace(Regex("\\s+"), " ").trim()
    if (flat.length <= width) return flat
    val at = flat.indexOf(query, ignoreCase = true)
    if (at < 0) return flat.take(width).trimEnd() + "…"
    val start = (at - width / 3).coerceAtLeast(0)
    val end = (start + width).coerceAtMost(flat.length)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < flat.length) "…" else ""
    return prefix + flat.substring(start, end).trim() + suffix
  }

  /** The heading a chat goes under in the history list, from when it was last used. */
  fun group(
    updatedAt: Long,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): String {
    val day = Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, today)
    return when {
      days <= 0 -> "Today"
      days == 1L -> "Yesterday"
      days < 7 -> "Previous 7 days"
      days < 30 -> "Previous 30 days"
      else -> "Older"
    }
  }
}
