package com.offlineai.assistant.chat

/**
 * "Remember that …" in a chat. The fact goes into "Anything else the AI should know" in Settings,
 * which every chat's instructions include, so the person only has to say it once. They can read,
 * change or delete it there.
 */
object RememberThis {
  /** The longest single fact kept from one message. */
  const val MAX_FACT = 200

  private val english =
    Regex(
      "^(?:please\\s+)?(?:remember|keep\\s+in\\s+mind|note)(?:\\s+that\\s+|\\s*:\\s*)(.+)$",
      setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
  private val arabic =
    Regex("^(?:من\\s+فضلك\\s+|رجاءً?\\s+)?(?:تذكّ?ر|تذكّ?ري)(?:\\s+أنّ?\\s+|\\s*:\\s*|\\s+)(.+)$", RegexOption.DOT_MATCHES_ALL)

  /** The fact in [message] if it asks to remember one, such as "Remember that I'm vegetarian". */
  fun fact(message: String): String? {
    val text = message.trim()
    val found = english.find(text) ?: arabic.find(text) ?: return null
    val fact = found.groupValues[1].replace(Regex("\\s+"), " ").trim().trimEnd('.', '!', '۔')
    // "Remember that film we talked about?" is a question, not something to keep.
    if (fact.length < 3 || fact.endsWith("?") || fact.endsWith("؟")) return null
    if (fact.length > MAX_FACT) return null
    return fact.replaceFirstChar { it.uppercase() } + "."
  }

  sealed interface Result {
    data class Added(val notes: String) : Result
    data object Already : Result
    data object NoRoom : Result
  }

  /** Adds [fact] to [notes] on a line of its own, unless it is already there or won't fit in [max]. */
  fun add(notes: String, fact: String, max: Int): Result {
    val bare = fact.trimEnd('.').lowercase()
    if (notes.lines().any { it.trim().trimEnd('.').lowercase() == bare }) return Result.Already
    val updated = if (notes.isBlank()) fact else notes.trimEnd() + "\n" + fact
    return if (updated.length > max) Result.NoRoom else Result.Added(updated)
  }
}
