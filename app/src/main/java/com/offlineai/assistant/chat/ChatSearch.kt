package com.offlineai.assistant.chat

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * A chat found by a search, with a short piece of the message that matched and that message's id,
 * so opening the result can show the message itself.
 */
data class ChatMatch(val summary: ChatSummary, val snippet: String?, val messageId: String? = null)

/** Searching saved chats and sorting them under date headings in the history list. */
object ChatSearch {
  /** The chat as a search result if its title or one of its messages contains [query]. */
  fun match(chat: Chat, query: String): ChatMatch? {
    val q = flatten(query)
    if (q.isEmpty()) return null
    val inTitle = flatten(chat.title).contains(q, ignoreCase = true)
    val hit =
      chat.messages.firstOrNull { !it.isError && flatten(it.text).contains(q, ignoreCase = true) }
    if (!inTitle && hit == null) return null
    return ChatMatch(
      ChatSummary(chat.id, chat.title, chat.updatedAt),
      hit?.let { snippet(it.text, q) },
      hit?.id,
    )
  }

  /** About [width] characters around the first place [query] appears, on one line. */
  fun snippet(text: String, query: String, width: Int = 90): String {
    val flat = flatten(text)
    if (flat.length <= width) return flat
    val at = flat.indexOf(query, ignoreCase = true)
    if (at < 0) return flat.take(width).trimEnd() + "…"
    val start = (at - width / 3).coerceAtLeast(0)
    val end = (start + width).coerceAtMost(flat.length)
    val prefix = if (start > 0) "…" else ""
    val suffix = if (end < flat.length) "…" else ""
    return prefix + flat.substring(start, end).trim() + suffix
  }

  /** The text as the person sees it: without bold and code marks, on one line. */
  private fun flatten(text: String): String =
    text.replace("**", "").replace("`", "").replace(WHITESPACE, " ").trim()

  private val WHITESPACE = Regex("\\s+")

  const val PINNED = "Pinned"

  /**
   * The history list's sections in order: pinned chats first under "Pinned", then the rest under
   * headings from [group]. Each section keeps the newest chat first.
   */
  fun sections(
    summaries: List<ChatSummary>,
    now: Long = System.currentTimeMillis(),
    zone: ZoneId = ZoneId.systemDefault(),
  ): List<Pair<String, List<ChatSummary>>> {
    val newestFirst = summaries.sortedByDescending { it.updatedAt }
    val (pinned, rest) = newestFirst.partition { it.pinned }
    val byDay = rest.groupBy { group(it.updatedAt, now, zone) }.toList()
    return if (pinned.isEmpty()) byDay else listOf(PINNED to pinned) + byDay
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
