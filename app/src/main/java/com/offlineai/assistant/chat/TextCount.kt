package com.offlineai.assistant.chat

import java.text.NumberFormat
import java.util.Locale

/**
 * Counts words, characters, sentences and paragraphs for "how many words is this?", because a
 * language model can't count reliably. The counts are worked out on the phone and given to the
 * model, which only has to pass them on. The text counted is an attached file, the text pasted
 * under (or above) the question, or the last answer when the question points back to it.
 */
object TextCount {
  private val WANTED =
    Regex(
      "(?i)\\b(how many|count|number of|total)\\b.{0,25}?\\b(words?|characters?|letters?|chars|sentences?|paragraphs?)\\b" +
        "|\\b(word|character|letter) count\\b|\\breading time\\b|\\bhow long (does|would|will) it take to read\\b" +
        "|كم كلمة|كم حرف|عدد (الكلمات|الحروف|الأحرف|الجمل)"
    )
  private val POINTS_BACK =
    Regex("(?i)\\b(that|this|it|your (answer|reply|email|text|message|summary|post)|the above|above)\\b|(هذا|هذه|ردك|إجابتك)")
  private val QUOTED = Regex("[\"“”«](.{2,}?)[\"“”»]", RegexOption.DOT_MATCHES_ALL)
  private val SENTENCE_END = Regex("[.!?؟。]+(?=\\s|$)")
  private val PARAGRAPH_BREAK = Regex("\\n\\s*\\n")
  private const val WORDS_PER_MINUTE = 200

  data class Counts(
    val words: Int,
    val characters: Int,
    val withoutSpaces: Int,
    val sentences: Int,
    val paragraphs: Int,
  ) {
    /** Minutes to read at an ordinary pace, at least 1. */
    val minutesToRead: Int get() = maxOf(1, (words + WORDS_PER_MINUTE / 2) / WORDS_PER_MINUTE)
  }

  /** Whether a message asks how long a text is. */
  fun wanted(question: String): Boolean = WANTED.containsMatchIn(question)

  fun count(text: String): Counts {
    val t = text.trim()
    if (t.isEmpty()) return Counts(0, 0, 0, 0, 0)
    val words = t.split(Regex("\\s+")).count { w -> w.any { it.isLetterOrDigit() } }
    val chars = t.codePointCount(0, t.length)
    val noSpaces = t.filterNot { it.isWhitespace() }.let { it.codePointCount(0, it.length) }
    val ends = SENTENCE_END.findAll(t).count()
    val sentences = if (t.trimEnd().last().let { it == '.' || it == '!' || it == '?' || it == '؟' }) ends else ends + 1
    val paragraphs = t.split(PARAGRAPH_BREAK).count { it.isNotBlank() }
    return Counts(words, chars, noSpaces, sentences, paragraphs)
  }

  /**
   * A note for the model with the counts, or null when the message doesn't ask for them or there
   * is nothing to count.
   *
   * @param files attached text files, as name and contents.
   * @param lastAnswer the previous answer in the chat, counted when the question points back to it.
   */
  fun note(question: String, files: List<Pair<String, String>>, lastAnswer: String?): String? {
    if (!wanted(question)) return null
    val targets: List<Pair<String, String>> =
      when {
        files.isNotEmpty() -> files.map { (name, text) -> "the file \"$name\"" to text }
        pasted(question) != null -> listOf("the text in the message" to pasted(question)!!)
        lastAnswer != null && POINTS_BACK.containsMatchIn(question) -> listOf("your last answer" to lastAnswer)
        else -> return null
      }
    val lines = targets.map { (what, text) -> "$what: ${describe(count(text))}" }
    // In Arabic the model tends to recount, so it is handed the sentence to give.
    val arabic =
      if (question.any { it in '\u0600'..'\u06FF' }) {
        " Answer in Arabic, starting with: \"عدد الكلمات: ${count(targets.first().second).words}\"."
      } else {
        ""
      }
    return " The app counted the text for you. " + lines.joinToString(" ") +
      " Give these numbers exactly as written and never count yourself." + arabic
  }

  /** The text pasted with the question: in quotes, after a colon, or on the other lines. */
  fun pasted(question: String): String? {
    val q = question.trim()
    val lines = q.lines()
    if (lines.count { it.isNotBlank() } >= 2) {
      val first = lines.first()
      val last = lines.last()
      return when {
        wanted(first) -> lines.drop(1).joinToString("\n").trim()
        wanted(last) -> lines.dropLast(1).joinToString("\n").trim()
        else -> q
      }.takeIf { it.isNotBlank() }
    }
    QUOTED.find(q)?.let { return it.groupValues[1].trim() }
    val colon = q.indexOf(':')
    if (colon in 1 until q.length - 1 && wanted(q.substring(0, colon))) {
      return q.substring(colon + 1).trim().takeIf { it.isNotBlank() }
    }
    return null
  }

  private fun describe(c: Counts): String {
    val n = NumberFormat.getIntegerInstance(Locale.US)
    return "${n.format(c.words)} ${if (c.words == 1) "word" else "words"}, " +
      "${n.format(c.characters)} characters (${n.format(c.withoutSpaces)} without spaces), " +
      "${c.sentences} ${if (c.sentences == 1) "sentence" else "sentences"} and " +
      "${c.paragraphs} ${if (c.paragraphs == 1) "paragraph" else "paragraphs"}, " +
      "about ${c.minutesToRead} ${if (c.minutesToRead == 1) "minute" else "minutes"} to read."
  }
}
