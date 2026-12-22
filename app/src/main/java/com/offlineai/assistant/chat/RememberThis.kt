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
      // "Note: answer in Arabic" is usually about this one message, so only "note that" counts.
      "^(?:please\\s+)?(?:(?:remember|keep\\s+in\\s+mind)(?:\\s+that\\s+|\\s*:\\s*)|note\\s+that\\s+)(.+)$",
      setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
  private val arabic =
    Regex("^(?:من\\s+فضلك\\s+|رجاءً?\\s+)?(?:تذكّ?ر|تذكّ?ري)(?:\\s+أنّ?\\s+|\\s*:\\s*|\\s+)(.+)$", RegexOption.DOT_MATCHES_ALL)

  /** The fact in [message] if it asks to remember one, such as "Remember that I'm vegetarian". */
  fun fact(message: String): String? {
    val text = message.trim()
    val inEnglish = english.find(text)
    val found = inEnglish ?: arabic.find(text) ?: return null
    val fact =
      firstSentence(found.groupValues[1].replace(Regex("\\s+"), " ").trim())
        .trimEnd('.', '!', '۔')
        .let { if (inEnglish == null) arabicFirstPerson(it) else it }
    // "Remember that film we talked about?" is a question, not something to keep.
    if (fact.length < 3 || fact.endsWith("?") || fact.endsWith("؟")) return null
    if (fact.length > MAX_FACT) return null
    return fact.replaceFirstChar { it.uppercase() } + "."
  }

  /** Words that end in a full stop without ending the sentence, as in "Dr. Aisha" or "St. Regis". */
  private val abbreviations =
    setOf("mr", "mrs", "ms", "dr", "st", "jr", "sr", "no", "vs", "etc", "e.g", "i.e", "prof", "mt", "ave", "rd")

  /**
   * Only the first sentence is kept, so "Remember that I'm vegetarian. Suggest a dinner for tonight"
   * keeps the fact and not the request that follows it.
   */
  internal fun firstSentence(text: String): String {
    for (m in Regex("[.!?۔؟](\\s+)").findAll(text)) {
      val before = text.substring(0, m.range.first)
      // A question ends the sentence too, and stays a question so it isn't kept.
      if (text[m.range.first] == '?' || text[m.range.first] == '؟') return before + text[m.range.first]
      val word = before.substringAfterLast(' ').lowercase()
      // A single letter, as in "J. Smith", is an initial; a single digit ends a sentence.
      if (word.isEmpty() || (word.length == 1 && word[0].isLetter()) || word in abbreviations) continue
      return before
    }
    return text
  }

  /** "تذكر أنني نباتي" keeps "أنا نباتي", which reads as the person's own words. */
  private fun arabicFirstPerson(fact: String): String =
    fact.replaceFirst(Regex("^(?:أنني|أني|إنني|إني)\\s+"), "أنا ")

  sealed interface Result {
    data class Added(val notes: String) : Result
    data object Already : Result
    data object NoRoom : Result
  }

  /** [notes] without the line [fact], as after Undo. Other lines, and their order, stay. */
  fun remove(notes: String, fact: String): String {
    val lines = notes.lines()
    val at = lines.indexOfLast { it.trim() == fact.trim() }
    if (at < 0) return notes
    return (lines.take(at) + lines.drop(at + 1)).joinToString("\n").trim()
  }

  /** Adds [fact] to [notes] on a line of its own, unless it is already there or won't fit in [max]. */
  fun add(notes: String, fact: String, max: Int): Result {
    val bare = fact.trimEnd('.').lowercase()
    if (notes.lines().any { it.trim().trimEnd('.').lowercase() == bare }) return Result.Already
    val updated = if (notes.isBlank()) fact else notes.trimEnd() + "\n" + fact
    return if (updated.length > max) Result.NoRoom else Result.Added(updated)
  }
}
