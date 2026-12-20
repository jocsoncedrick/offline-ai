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
  /**
   * The chat as a search result if its title or one of its messages contains [query]. The exact
   * words in order are looked for first; failing that, a title or message that has every word of
   * the query, in any order, also counts ("dubai rent" finds "rent in Dubai"). Accents and
   * Arabic vowel marks are ignored, so "cafe" finds "café". The names of attached files count as
   * part of their message, so "budget" finds the chat where "Budget 2027.xlsx" was sent.
   */
  fun match(chat: Chat, query: String): ChatMatch? {
    val q = fold(flatten(query)).text
    if (q.isEmpty()) return null
    val words = q.split(' ').filter { it.isNotEmpty() }.distinct()
    val messages = chat.messages.filter { !it.isError }
    val exactInTitle = fold(flatten(chat.title)).text.contains(q)
    val exact = messages.firstOrNull { fold(flatten(searchable(it))).text.contains(q) }
    val loose =
      if (exact == null && words.size > 1) messages.firstOrNull { hasAll(searchable(it), words) }
      else null
    val hit = exact ?: loose
    val inTitle = exactInTitle || (words.size > 1 && hasAll(chat.title, words))
    if (!inTitle && hit == null) return null
    return ChatMatch(
      ChatSummary(chat.id, chat.title, chat.updatedAt),
      hit?.let { snippet(searchable(it), if (exact != null) q else words.first()) },
      hit?.id,
    )
  }

  /** A message's words, then the names of its attached files. */
  private fun searchable(m: ChatMessage): String =
    if (m.attachments.isEmpty()) m.text
    else
      (listOf(m.text) + m.attachments.map { "Attached: ${it.name}" })
        .filter { it.isNotBlank() }
        .joinToString(" · ")

  private fun hasAll(text: String, words: List<String>): Boolean {
    val folded = fold(flatten(text)).text
    return words.all { folded.contains(it) }
  }

  /** About [width] characters around the first place [query] appears, on one line. */
  fun snippet(text: String, query: String, width: Int = 90): String {
    val flat = flatten(text)
    if (flat.length <= width) return flat
    val folded = fold(flat)
    val found = folded.text.indexOf(fold(query).text)
    val at = if (found < 0) -1 else folded.from[found]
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

  /** Text made easy to compare, with where each of its characters came from in the original. */
  private class Folded(val text: String, val from: IntArray)

  /**
   * Arabic letters people write either way: ة as ه, ى as ي, and Arabic-Indic digits as 0 to 9.
   * (أ, إ and آ already become ا when their marks are dropped.)
   */
  private fun arabicLetter(c: Char): Char =
    when (c) {
      '\u0629' -> '\u0647'
      '\u0649' -> '\u064A'
      in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
      in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
      else -> c
    }

  /** Lower case, without accents, Arabic vowel marks or the stretching line (ـ). */
  private fun fold(text: String): Folded {
    val out = StringBuilder()
    val from = ArrayList<Int>(text.length)
    for ((i, c) in text.withIndex()) {
      for (d in java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD)) {
        if (Character.getType(d) == Character.NON_SPACING_MARK.toInt() || d == '\u0640') continue
        for (l in arabicLetter(d).lowercase()) {
          out.append(l)
          from.add(i)
        }
      }
    }
    return Folded(out.toString(), from.toIntArray())
  }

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
