package com.offlineai.assistant.chat

import org.json.JSONObject

/**
 * Remembering the start of a long chat. The model is only shown the last few questions and
 * answers, so once a chat grows past that, the older ones are folded into a short summary that
 * the model is given instead. The summary is kept beside the chat on the phone and brought up to
 * date only when another question and answer drop out of view.
 */
object EarlierChat {
  /** The longest summary the model may write. */
  const val SUMMARY_TOKENS = 300

  /** Room kept in the model's memory for the summary when it is used. */
  const val RESERVE_TOKENS = 450

  /** The model's instructions while it writes the summary. */
  const val SYSTEM = "You write short, accurate summaries of conversations."

  /** A saved summary longer than this is cut, so a runaway answer can't crowd out the chat. */
  const val MAX_CHARS = 1500

  /** How much of one earlier message goes into the summary request. */
  const val MAX_MESSAGE_CHARS = 1200

  /** How much earlier text one summary request may hold, newest kept first. */
  const val MAX_NEW_CHARS = 6000

  /** One earlier question and its answer. */
  data class Pair(val replyId: String, val asked: String, val answered: String)

  /** A summary of the chat up to and including the answer [coversId]. */
  data class Saved(val coversId: String, val text: String) {
    fun toJson(): JSONObject = JSONObject().put("covers", coversId).put("text", text)
  }

  fun fromJson(o: JSONObject): Saved? {
    val covers = o.optString("covers")
    val text = o.optString("text")
    return if (covers.isBlank() || text.isBlank()) null else Saved(covers, clean(text))
  }

  /**
   * What still has to be folded into the summary: the dropped pairs after the one [saved]
   * already covers. Nothing, when [saved] reaches into the pairs still shown ([kept]): a shorter
   * question let more of the chat fit, and the summary still holds, just with some overlap.
   * Everything is redone when the saved summary covers an answer that is in neither list (the
   * chat was edited).
   */
  fun toAdd(saved: Saved?, dropped: List<Pair>, kept: List<String> = emptyList()): List<Pair> {
    if (dropped.isEmpty()) return emptyList()
    if (saved != null && saved.coversId in kept) return emptyList()
    val at = saved?.let { s -> dropped.indexOfFirst { it.replyId == s.coversId } } ?: -1
    return if (at < 0) dropped else dropped.drop(at + 1)
  }

  /** Whether [saved] can be built on, rather than started again. */
  fun buildsOn(saved: Saved?, dropped: List<Pair>, kept: List<String> = emptyList()): Boolean =
    saved != null && (dropped.any { it.replyId == saved.coversId } || saved.coversId in kept)

  /** The request that asks the model to write or update the summary. */
  fun prompt(previous: String?, add: List<Pair>): String {
    val lines = ArrayDeque<String>()
    var used = 0
    for (p in add.asReversed()) {
      val block =
        "Person: ${p.asked.take(MAX_MESSAGE_CHARS)}\nAssistant: ${p.answered.take(MAX_MESSAGE_CHARS)}"
      if (lines.isNotEmpty() && used + block.length > MAX_NEW_CHARS) break
      lines.addFirst(block)
      used += block.length
    }
    return buildString {
      append(
        "Below is the earlier part of a conversation between a person and you, their assistant. " +
          "Write a short summary of it, at most 120 words, so you can carry on the conversation " +
          "without seeing it. Keep names, numbers, dates, places, decisions and anything the " +
          "person asked you to remember. Use the language the person wrote in. Write only the " +
          "summary.\n\n"
      )
      if (!previous.isNullOrBlank()) append("Summary of what came before:\n").append(previous).append("\n\n")
      append(lines.joinToString("\n\n"))
    }
  }

  /** Tidies what the model wrote: no heading, no extra space, not too long. */
  fun clean(text: String): String {
    var t = text.trim()
    t = t.replace(Regex("^\\**\\s*(summary|ملخص)\\s*\\**\\s*[:：]\\s*\\**\\s*", RegexOption.IGNORE_CASE), "")
    t = t.replace(Regex("\n{3,}"), "\n\n").trim()
    return if (t.length <= MAX_CHARS) t else t.take(MAX_CHARS).substringBeforeLast(' ').trimEnd() + "…"
  }

  /** What is added to the model's instructions so it knows how the chat began. */
  fun systemLine(summary: String): String =
    "\n\nThe start of this conversation is no longer shown to you. Here is a summary of it; use " +
      "it when the person refers back to something said earlier:\n$summary"
}
