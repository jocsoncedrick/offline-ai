package com.offlineai.assistant.chat

/**
 * Fix grammar with "List the changes" gives an answer with a "Changes:" list followed by
 * "Corrected text:" and the whole corrected text. [of] picks out just that text, so the answer
 * can offer a button that copies it alone, ready to paste back where it came from.
 */
object CorrectedText {
  private val HEADING =
    Regex("""^[\s*#_]*(corrected text|corrected version|النص المصحح|النص المصحَّح|النص بعد التصحيح)[\s*_]*[:：][\s*_]*(.*)$""", RegexOption.IGNORE_CASE)
  private val CHANGES = Regex("""^[\s*#_]*(changes|التغييرات|التعديلات)[\s*_]*[:：]""", RegexOption.IGNORE_CASE)

  /** The corrected text in [answer], or null when the answer has no list of changes before it. */
  fun of(answer: String): String? {
    val lines = answer.lines()
    val at = lines.indexOfFirst { HEADING.matches(it) }
    if (at <= 0) return null
    if (lines.take(at).none { CHANGES.containsMatchIn(it) }) return null
    val sameLine = HEADING.find(lines[at])!!.groupValues[2]
    val text = (listOf(sameLine) + lines.drop(at + 1)).joinToString("\n").trim()
    val unquoted = text.removeSurrounding("\"").removeSurrounding("“", "”").trim()
    return unquoted.ifEmpty { null }
  }

  /** "old → new" in a list of changes, with any bullet, number or quotes around either side. */
  private val CHANGE = Regex("""^\s*(?:[-*•]|\d+[.)])?\s*(.+?)\s*(?:→|->|=>)\s*(.+?)\s*(?:\(.*\))?\s*$""")

  /**
   * [answer] with any listed change that changes nothing ("أنا → أنا") left out, since the AI
   * sometimes lists a word it left as it was. Answers without a list of changes come back as they are.
   */
  fun dropUnchanged(answer: String): String {
    if (of(answer) == null) return answer
    val lines = answer.lines()
    val at = lines.indexOfFirst { HEADING.matches(it) }
    val kept =
      lines.filterIndexed { i, line ->
        if (i >= at) return@filterIndexed true
        val m = CHANGE.matchEntire(line) ?: return@filterIndexed true
        bare(m.groupValues[1]) != bare(m.groupValues[2])
      }
    return kept.joinToString("\n")
  }

  private fun bare(s: String): String = s.trim().trim('"', '“', '”', '\'', '*', '`').trim()
}
