package com.offlineai.assistant.chat

/**
 * Fix grammar with "List the changes" gives an answer with a "Changes:" list followed by
 * "Corrected text:" and the whole corrected text. [of] picks out just that text, so the answer
 * can offer a button that copies it alone, ready to paste back where it came from.
 */
object CorrectedText {
  private val HEADING =
    Regex("""^[\s*#_]*(corrected text|corrected version|النص المصحح|النص المصحَّح|النص بعد التصحيح)[\s*_]*[:：]?[\s*_]*(.*)$""", RegexOption.IGNORE_CASE)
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
}
